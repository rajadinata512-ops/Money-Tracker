package com.example.moneytracker.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.moneytracker.MoneyTrackerApplication
import com.example.moneytracker.data.local.SessionPreferences
import com.example.moneytracker.data.repository.AuthRepository
import com.example.moneytracker.data.repository.GoogleSignInResult
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.repository.GuestTransferManager
import com.example.moneytracker.data.repository.GuestTransferCleanupResult
import com.example.moneytracker.data.repository.GuestTransferPrepareResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import com.example.moneytracker.domain.SessionStartAction
import com.example.moneytracker.domain.SessionStartPolicy
import com.example.moneytracker.utils.FirebaseErrorMapper
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel autentikasi — padanan `AuthProvider` (Flutter).
 *
 * Tiga keluaran untuk UI:
 * - [authState]: layar mana yang tampil (Loading / Login / Dashboard).
 * - [uiState]: spinner tombol, dialog reset password, dialog peringatan tamu.
 * - [messages]: pesan Snackbar sekali-tampil (hijau / merah / netral).
 *
 * Perbaikan bug Flutter di sini:
 * - B02: login tamu otomatis hanya pada pemakaian pertama ([SessionStartPolicy]).
 * - B03: status tetap Loading sampai login tamu otomatis selesai, jadi
 *   halaman Login tidak "berkedip" di awal.
 * - B09: pesan "Email atau password salah." ([FirebaseErrorMapper]).
 * - B10: kegagalan "Lanjutkan sebagai Tamu" selalu ditampilkan.
 * - B05 (Tahap 8): tamu yang masuk ke akun yang SUDAH terdaftar bisa
 *   menyalin transaksi tamunya ke akun itu ([confirmGuestSwitch]). Final
 *   fix: salinan disimpan terenkripsi sebelum pindah akun, jadi bisa
 *   dilanjutkan walau aplikasi tertutup ([GuestTransferManager]).
 */
class AuthViewModel(
    private val authRepository: AuthRepository,
    private val sessionPreferences: SessionPreferences,
    private val guestTransferManager: GuestTransferManager,
) : ViewModel() {

    /** `true` selama keputusan awal (termasuk login tamu otomatis) berjalan. */
    private val isStarting = MutableStateFlow(true)

    private val recoveryGate = PendingTransferRecheckGate()
    private var currentRecoverySession: Any? = null
    private var suppressedRecoverySession: Any? = null

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // Channel (bukan StateFlow) supaya satu pesan hanya tampil satu kali,
    // dan tidak muncul lagi saat layar diputar.
    private val _messages = Channel<UiMessage>(Channel.BUFFERED)
    val messages: Flow<UiMessage> = _messages.receiveAsFlow()

    val authState: StateFlow<AuthState> =
        combine(isStarting, authRepository.session) { starting, user ->
            when {
                starting -> AuthState.Loading
                user == null -> AuthState.LoggedOut
                else -> AuthState.LoggedIn(user)
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, AuthState.Loading)

    init {
        // Setiap ada sesi aktif, catat bahwa HP ini sudah pernah punya sesi.
        // Jika sesi berubah, buang permintaan pindah akun yang sudah tidak sah
        // (termasuk password / credential sementara di dalamnya).
        viewModelScope.launch {
            authRepository.session.collect { user ->
                val session = user?.sessionKey
                if (currentRecoverySession != session) {
                    currentRecoverySession = session
                    suppressedRecoverySession = null
                    _uiState.update { it.copy(manualRecoveryChecking = false, manualRecoveryMessage = null) }
                }
                recoveryGate.onSession(user?.uid)
                if (user != null) sessionPreferences.markHadSession()
                val pending = _uiState.value.pendingGuestSwitch
                if (pending != null && !pending.isStillValidFor(user)) {
                    _uiState.update { it.copy(pendingGuestSwitch = null) }
                }
                // Tahap 8: penyalinan tertunda hanya untuk akun tujuannya.
                val shown = _uiState.value.pendingGuestTransfer
                if (shown != null && user?.uid != shown.targetUid) {
                    _uiState.update { it.copy(pendingGuestTransfer = null) }
                }
                // Ikatan UID yang belum tersimpan hanya berlaku untuk akun tujuannya.
                if (unboundTransfer != null && unboundTransfer?.targetUid != user?.uid) unboundTransfer = null
                if (user != null) offerPendingTransfer(user)
            }
        }
        startSession()
    }

    private fun startSession() {
        val action = SessionStartPolicy.decide(
            hasActiveSession = authRepository.currentUser != null,
            hasHadSessionBefore = sessionPreferences.hasHadSession,
        )
        if (action != SessionStartAction.AUTO_GUEST) {
            isStarting.value = false
            return
        }
        viewModelScope.launch {
            try {
                authRepository.signInAnonymously()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Penanda TIDAK ditulis, jadi pembukaan berikutnya mencoba lagi.
                showError("Gagal masuk otomatis sebagai tamu. ${FirebaseErrorMapper.fromThrowable(e)}")
            } finally {
                isStarting.value = false
            }
        }
    }

    // ------------------------------------------------------------------
    // Form email & password
    // ------------------------------------------------------------------

    /**
     * Dipanggil setelah form lolos [com.example.moneytracker.domain.AuthValidator].
     * @param email sudah di-trim oleh UI.
     */
    fun submitEmailForm(email: String, password: String, isRegisterMode: Boolean) {
        if (isRegisterMode) {
            runAction(BusyAction.EMAIL) {
                val result = authRepository.registerWithEmail(email, password)
                showSuccess(
                    if (result.linkedGuest) {
                        "Akun berhasil dibuat. Data tamu tetap tersimpan di akun ini."
                    } else {
                        "Akun berhasil dibuat."
                    },
                )
            }
            return
        }

        if (_uiState.value.busy != null) return
        val current = authRepository.currentUser
        if (current != null && current.isAnonymous) {
            // Tamu masuk ke akun yang sudah ada: tanya dulu (data tamu tidak ikut).
            _uiState.update {
                it.copy(pendingGuestSwitch = GuestSwitchRequest.Email(email, password, guestUid = current.uid))
            }
            return
        }
        runAction(BusyAction.EMAIL) {
            authRepository.signInWithEmail(email, password)
            showSuccess("Berhasil masuk.")
        }
    }

    // ------------------------------------------------------------------
    // Google
    // ------------------------------------------------------------------

    /** @param activityContext Context Activity untuk menampilkan pilihan akun. */
    fun signInWithGoogle(activityContext: Context) {
        runAction(BusyAction.GOOGLE) {
            try {
                when (val result = authRepository.signInWithGoogle(activityContext)) {
                    // Pesan netral supaya tombol tidak terasa "tidak merespons".
                    GoogleSignInResult.Cancelled -> showInfo(FirebaseErrorMapper.MSG_GOOGLE_CANCELLED)
                    is GoogleSignInResult.SignedIn -> showSuccess(
                        if (result.linkedGuest) {
                            "Akun Google terhubung. Data tamu tetap tersimpan di akun ini."
                        } else {
                            "Berhasil masuk dengan Google."
                        },
                    )
                    is GoogleSignInResult.NeedsGuestSwitch -> _uiState.update {
                        it.copy(
                            pendingGuestSwitch = GuestSwitchRequest.Google(
                                credential = result.credential,
                                email = result.email,
                                guestUid = result.guestUid,
                            ),
                        )
                    }
                }
            } catch (e: FirebaseAuthUserCollisionException) {
                // Konflik metode login: TIDAK pindah akun, hanya beri tahu pengguna.
                when (e.errorCode) {
                    "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                        showError(FirebaseErrorMapper.MSG_GOOGLE_EMAIL_HAS_PASSWORD)
                    else -> throw e
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Peringatan akun tamu
    // ------------------------------------------------------------------

    /**
     * "Tetap Masuk" / "Masuk & Salin" di dialog peringatan tamu.
     *
     * @param copyGuestData (Tahap 8, B05) salin transaksi tamu ke akun tujuan:
     *   1. BACA transaksi tamu selagi MASIH tamu, lalu SIMPAN terenkripsi.
     *      Gagal membaca / menyimpan -> TIDAK pindah akun (tetap tamu).
     *   2. Masuk ke akun tujuan. Gagal -> data sementara dihapus (masih tamu,
     *      transaksi tamu masih bisa diakses); tidak ada yang ditulis.
     *   3. Catat UID tujuan, TULIS dengan ID lama (anti ganda).
     *      Semua dikonfirmasi server -> data sementara dihapus, pesan berhasil.
     *      Belum pasti / gagal -> data sementara TETAP, dialog Coba Lagi.
     *   Data di akun tamu TIDAK dihapus.
     */
    fun confirmGuestSwitch(copyGuestData: Boolean = false) {
        val request = _uiState.value.pendingGuestSwitch ?: return
        // Credential/password langsung dibuang dari state, apa pun hasilnya.
        _uiState.update { it.copy(pendingGuestSwitch = null) }
        if (!request.isStillValidFor(authRepository.currentUser)) {
            showError("Sesi sudah berubah. Silakan ulangi langkah masuk.")
            return
        }
        if (copyGuestData && !request.canCopySafely) {
            // Credential Google boleh sah untuk login, tetapi TANPA email
            // kita tidak mempunyai identitas yang bisa diikat sebelum login.
            // Jangan berisiko kehilangan UID saat aplikasi tertutup.
            _uiState.update { it.copy(pendingGuestSwitch = request) }
            showError(MSG_GOOGLE_IDENTITY_UNKNOWN)
            return
        }
        val action = if (request is GuestSwitchRequest.Google) BusyAction.GOOGLE else BusyAction.EMAIL
        runAction(action) {
            // 1. Baca + simpan terenkripsi, selagi masih tamu.
            if (copyGuestData) {
                val targetEmail = when (request) {
                    is GuestSwitchRequest.Email -> request.email
                    is GuestSwitchRequest.Google -> request.email
                }
                when (val prepared = guestTransferManager.prepare(request.guestUid, request.targetLabel, targetEmail)) {
                    is GuestTransferPrepareResult.Ready -> Unit
                    is GuestTransferPrepareResult.Blocked -> {
                        showError(msgTransferBlocked(prepared.otherTargetLabel))
                        return@runAction
                    }
                    is GuestTransferPrepareResult.ReadFailed -> {
                        showError(if (prepared.permissionDenied) MSG_GUEST_READ_DENIED else MSG_GUEST_READ_FAILED)
                        return@runAction
                    }
                    is GuestTransferPrepareResult.StorageFailed -> {
                        showError(
                            if (prepared.tempCleaned) MSG_TRANSFER_STORAGE_FAILED
                            else GuestTransferUiPolicy.MSG_TEMP_NOT_CLEANED,
                        )
                        return@runAction
                    }
                    is GuestTransferPrepareResult.StoragePermanentFailure -> {
                        showError(MSG_TRANSFER_STORAGE_PERMANENT)
                        return@runAction
                    }
                    GuestTransferPrepareResult.IdentityUnverifiable -> {
                        showError(MSG_GOOGLE_IDENTITY_UNKNOWN)
                        return@runAction
                    }
                    GuestTransferPrepareResult.ExistingUnidentified -> {
                        showError(MSG_TRANSFER_ORPHAN_BLOCKED)
                        return@runAction
                    }
                    is GuestTransferPrepareResult.ExistingCorrupted -> {
                        showError(MSG_TRANSFER_STORAGE_PERMANENT)
                        return@runAction
                    }
                    is GuestTransferPrepareResult.ExistingUnreadable -> {
                        // Salinan lama TIDAK ditimpa: mungkin masih penyalinan sah yang belum selesai.
                        showError(MSG_TRANSFER_EXISTING_UNREADABLE)
                        return@runAction
                    }
                }
            }
            // 2. Masuk ke akun tujuan.
            try {
                when (request) {
                    is GuestSwitchRequest.Email -> authRepository.signInWithEmail(request.email, request.password)
                    is GuestSwitchRequest.Google -> authRepository.signInWithCredential(request.credential)
                }
            } catch (e: CancellationException) {
                // Aktivitas/ViewModel bisa berhenti saat login masih diproses.
                // Status akun tujuan belum pasti: jangan hapus snapshot.
                throw e
            } catch (e: Exception) {
                val loginFailure = FirebaseErrorMapper.fromThrowable(e)
                if (copyGuestData) {
                    // Login ditolak: bersihkan persiapan hanya bila UID masih
                    // tamu asal. Sampaikan kesalahan login DAN kegagalan hapus
                    // dalam SATU pesan agar Snackbar tidak menimpa peringatan.
                    val cleanup = withContext(NonCancellable) {
                        guestTransferManager.cancelBeforeLogin(authRepository.currentUser?.uid)
                    }
                    when (cleanup) {
                        GuestTransferCleanupResult.DeleteFailed ->
                            showError("$loginFailure ${GuestTransferUiPolicy.MSG_DISCARD_FAILED}")
                        is GuestTransferCleanupResult.Unavailable ->
                            showError("$loginFailure ${GuestTransferUiPolicy.MSG_STORAGE_UNAVAILABLE}")
                        GuestTransferCleanupResult.NoAction, GuestTransferCleanupResult.Cleared ->
                            showError(loginFailure)
                    }
                } else {
                    showError(loginFailure)
                }
                return@runAction
            }
            // 3. Catat UID tujuan, BARU salin.
            val account = authRepository.currentUser
            val targetUid = account?.uid
            if (targetUid == null || targetUid == request.guestUid || account.isAnonymous) {
                // Kesuksesan Task login saja tidak cukup untuk menebak UID:
                // tunggu sesi non-tamu yang sudah benar-benar tersedia.
                // Snapshot (bila ada) tetap di disk untuk pemulihan.
                showError("UID akun tujuan belum terverifikasi setelah login. " +
                    "Tidak ada transaksi yang dinyatakan tersalin. " +
                    "Periksa sesi akun tujuan dan buka kembali aplikasi untuk pemulihan.")
                return@runAction
            }
            if (!copyGuestData) {
                showSuccess("Berhasil masuk ke ${request.targetLabel} tanpa menyalin data tamu.")
                return@runAction
            }
            unboundTransfer = UnboundTransfer(targetUid, request.guestUid)
            bindThenResume(targetUid, request.targetLabel)
        }
    }

    /**
     * Penyalinan yang login-nya sudah berhasil tetapi UID tujuannya belum
     * tersimpan (hanya di memori). Dipakai "Coba Lagi" untuk mengikat ulang;
     * hilang jika aplikasi ditutup — lihat [GuestTransferManager.pendingFor].
     */
    private data class UnboundTransfer(val targetUid: String, val guestUid: String)

    private var unboundTransfer: UnboundTransfer? = null

    /** Simpan UID tujuan; penyalinan HANYA dijalankan jika UID benar-benar tersimpan. */
    private suspend fun bindThenResume(targetUid: String, targetLabel: String) {
        val active = authRepository.currentUser ?: return
        if (active.uid != targetUid || active.isAnonymous) return
        val session = active.sessionKey
        val unbound = unboundTransfer
        if (unbound != null && unbound.targetUid == targetUid) {
            val bindEffect = GuestTransferUiPolicy.afterBind(
                guestTransferManager.bindTarget(targetUid, unbound.guestUid, authRepository.currentUser?.email),
                targetUid,
                targetLabel,
            )
            if (bindEffect != null) {
                if (authRepository.currentUser?.sessionKey == session) applyTransferEffect(bindEffect)
                return
            }
            unboundTransfer = null
        } else {
            // Setelah process death memori unbound hilang. Jangan memanggil
            // resume() lalu menganggap NothingPending; lakukan pencarian dan
            // bind ulang hanya dengan email yang telah terverifikasi.
            val lookup = guestTransferManager.pendingFor(
                targetUid, active.email, isVerifiedRecoveryEmail(active),
            )
            if (authRepository.currentUser?.sessionKey != session) return
            if (lookup !is com.example.moneytracker.data.repository.PendingTransferLookup.Found) {
                applyTransferEffect(GuestTransferUiPolicy.afterLookup(lookup, targetUid, false))
                return
            }
        }
        val outcome = guestTransferManager.resume(targetUid)
        if (authRepository.currentUser?.sessionKey == session) {
            applyTransferEffect(GuestTransferUiPolicy.afterOutcome(outcome, targetUid, targetLabel))
        }
    }

    /** "Coba Lagi" / "Lanjutkan" di dialog penyalinan tertunda. */
    fun retryGuestTransfer() {
        val shown = _uiState.value.pendingGuestTransfer ?: return
        val uid = authRepository.currentUser?.uid
        if (uid != shown.targetUid) {
            _uiState.update { it.copy(pendingGuestTransfer = null) }
            showError("Sesi sudah berubah. Masuk ke ${shown.targetLabel} untuk melanjutkan penyalinan.")
            return
        }
        if (shown.isLocalCleanup) {
            showInfo("File lama tidak dapat dilanjutkan. Hapus hanya melalui tombol dengan peringatan terlebih dahulu.")
            return
        }
        runAction(BusyAction.GUEST_TRANSFER) {
            // FirebaseUser bisa menyimpan isEmailVerified lama. Untuk record
            // tanpa UID, refresh dulu saat tombol Coba Lagi ditekan.
            if (shown.isIdentityUnverified) {
                val firebaseUser = FirebaseAuth.getInstance().currentUser
                if (firebaseUser?.uid != uid) {
                    showError("Sesi Firebase berubah. Masuk lagi lalu periksa transfer.")
                    return@runAction
                }
                try {
                    firebaseUser.reload().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    showError("Status verifikasi email belum dapat diperiksa ke server. Coba lagi saat online.")
                    return@runAction
                }
            }
            bindThenResume(uid, shown.targetLabel)
        }
    }

    /**
     * "Nanti": dialog ditutup, tetapi salinan terenkripsi TETAP disimpan dan
     * ditawarkan lagi saat aplikasi dibuka / masuk lagi ke akun tujuan.
     */
    fun postponeGuestTransfer() {
        if (_uiState.value.busy == BusyAction.GUEST_TRANSFER) return
        val localCleanup = _uiState.value.pendingGuestTransfer?.isLocalCleanup == true
        _uiState.update { it.copy(pendingGuestTransfer = null) }
        suppressedRecoverySession = authRepository.currentUser?.sessionKey
        showInfo(if (localCleanup) {
            "Penanganan file pemulihan lokal ditunda. File tidak dihapus."
        } else {
            "Penyalinan transaksi tamu ditunda. Akan ditawarkan lagi saat aplikasi dibuka."
        })
    }

    /**
     * "Buang" SETELAH peringatan di dialog. Pesan berhasil HANYA jika file
     * benar-benar terhapus; gagal -> dialog tetap terbuka untuk dicoba lagi.
     */
    fun discardGuestTransfer() {
        val shown = _uiState.value.pendingGuestTransfer ?: return
        val uid = authRepository.currentUser?.uid ?: return
        if (uid != shown.targetUid) return
        runAction(BusyAction.GUEST_TRANSFER) {
            val result = if (shown.isLocalCleanup) {
                guestTransferManager.discardUnidentifiedLocal(uid)
            } else {
                guestTransferManager.discard(uid)
            }
            val effect = GuestTransferUiPolicy.afterDiscard(result, shown)
            if (effect.dialog == PendingDialogChange.Close) unboundTransfer = null
            applyTransferEffect(effect)
        }
    }

    /** Kecocokan email saja tidak cukup untuk pemulihan setelah process death. */
    private fun isVerifiedRecoveryEmail(user: SessionUser): Boolean {
        if (user.isAnonymous || user.email.isNullOrBlank()) return false
        val firebase = FirebaseAuth.getInstance().currentUser ?: return false
        // Firebase Auth memastikan UID pada sesi aktif. Email diverifikasi
        // lewat FirebaseUser.isEmailVerified, termasuk Google Sign-In jika
        // provider menandai email sebagai verified. Provider subject Google
        // belum tersimpan sebelum login, jadi tidak digunakan sebagai bukti.
        return firebase.uid == user.uid && !firebase.isAnonymous &&
            firebase.isEmailVerified &&
            firebase.email?.trim()?.lowercase() == user.email.trim().lowercase()
    }

    /** Dapat dipanggil dari lembar Akun tanpa restart aplikasi. */
    fun checkPendingTransfer() {
        val user = authRepository.currentUser ?: return
        if (user.isAnonymous || _uiState.value.busy != null ||
            _uiState.value.manualRecoveryChecking || _uiState.value.pendingGuestTransfer != null
        ) return
        _uiState.update { it.copy(manualRecoveryChecking = true, manualRecoveryMessage = null) }
        suppressedRecoverySession = null
        recoveryGate.request(user.uid, manual = true)
        drainPendingTransferCheck()
    }

    /** Panggilan dari session collector; jika busy, antrean tetap ada. */
    private fun offerPendingTransfer(user: SessionUser) {
        recoveryGate.request(user.uid)
        drainPendingTransferCheck()
    }

    private fun drainPendingTransferCheck() {
        val user = authRepository.currentUser ?: return
        if (_uiState.value.pendingGuestTransfer != null) return // tanpa dialog ganda
        if (suppressedRecoverySession == user.sessionKey) return
        val ticket = recoveryGate.take(user.uid, busy = _uiState.value.busy != null) ?: return
        val expectedSession = user.sessionKey
        viewModelScope.launch {
            val lookup = try {
                guestTransferManager.pendingFor(
                    user.uid, if (user.isAnonymous) null else user.email,
                    emailVerified = isVerifiedRecoveryEmail(user),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val active = authRepository.currentUser
                if (active != null && active.sessionKey == expectedSession) {
                    if (_uiState.value.busy != null) {
                        recoveryGate.defer(ticket)
                    } else if (recoveryGate.isCurrent(ticket, active.uid, false)) {
                        val text = "Pemeriksaan pemulihan gagal. Silakan coba lagi."
                        if (ticket.manual) {
                            _uiState.update { it.copy(manualRecoveryChecking = false,
                                manualRecoveryMessage = UiMessage(text, MessageKind.ERROR)) }
                        } else {
                            showError("Pemeriksaan salinan transfer gagal. Coba lagi dari menu Akun.")
                        }
                    }
                }
                return@launch
            }
            val active = authRepository.currentUser
            if (!recoveryGate.isCurrent(ticket, active?.uid, _uiState.value.busy != null) ||
                active?.sessionKey != expectedSession
            ) {
                if (active?.sessionKey == expectedSession && _uiState.value.busy != null) {
                    recoveryGate.defer(ticket) // periksa lagi setelah busy selesai
                }
                return@launch
            }
            if (_uiState.value.pendingGuestTransfer != null ||
                suppressedRecoverySession == active.sessionKey
            ) return@launch
            if (ticket.manual) {
                if (lookup == com.example.moneytracker.data.repository.PendingTransferLookup.None) {
                    _uiState.update { it.copy(manualRecoveryChecking = false,
                        manualRecoveryMessage = UiMessage(
                            "Tidak ada transaksi yang dipulihkan. Tidak ada transaksi tertunda untuk akun ini.",
                            MessageKind.INFO,
                        )) }
                } else {
                    val effect = GuestTransferUiPolicy.afterLookup(lookup, user.uid, user.isAnonymous)
                    // Pertahankan dialog pemulihan, tetapi jangan kirim hasil cek manual ke Snackbar.
                    applyTransferEffect(effect.copy(message = null))
                    _uiState.update { it.copy(manualRecoveryChecking = false,
                        manualRecoveryMessage = effect.message) }
                }
            } else {
                applyTransferEffect(GuestTransferUiPolicy.afterLookup(lookup, user.uid, user.isAnonymous))
            }
        }
    }

    private fun applyTransferEffect(effect: TransferUiEffect) {
        when (val dialog = effect.dialog) {
            PendingDialogChange.Keep -> Unit
            PendingDialogChange.Close -> _uiState.update { it.copy(pendingGuestTransfer = null) }
            is PendingDialogChange.Show -> _uiState.update { it.copy(pendingGuestTransfer = dialog.ui,
                manualRecoveryChecking = false, manualRecoveryMessage = null) }
        }
        effect.message?.let { _messages.trySend(it) }
    }

    fun dismissGuestSwitch() {
        _uiState.update { it.copy(pendingGuestSwitch = null) }
    }

    // ------------------------------------------------------------------
    // Tamu, reset password, logout
    // ------------------------------------------------------------------

    /** Tombol "Lanjutkan sebagai Tamu" (tindakan pengguna, jadi selalu boleh). */
    fun continueAsGuest() {
        runAction(BusyAction.GUEST) {
            authRepository.signInAnonymously()
            showInfo("Anda masuk sebagai Tamu.")
        }
    }

    fun openForgotPassword(prefillEmail: String) {
        _uiState.update { it.copy(forgotPasswordEmail = prefillEmail.trim()) }
    }

    fun dismissForgotPassword() {
        if (_uiState.value.busy == BusyAction.RESET_PASSWORD) return
        _uiState.update { it.copy(forgotPasswordEmail = null) }
    }

    /** @param email sudah divalidasi & di-trim oleh dialog. */
    fun sendPasswordReset(email: String) {
        runAction(BusyAction.RESET_PASSWORD) {
            try {
                authRepository.sendPasswordResetEmail(email)
                showSuccess("Link reset password dikirim ke $email (jika email terdaftar). Cek juga folder Spam.")
            } finally {
                // Sama seperti Flutter: dialog ditutup, baik berhasil maupun gagal.
                _uiState.update { it.copy(forgotPasswordEmail = null) }
            }
        }
    }

    fun signOut() {
        _uiState.update { it.copy(pendingGuestSwitch = null, forgotPasswordEmail = null) }
        runAction(BusyAction.LOGOUT) {
            authRepository.signOut()
            showSuccess("Anda berhasil keluar.")
        }
    }

    // ------------------------------------------------------------------
    // Pembantu
    // ------------------------------------------------------------------

    /**
     * Menjalankan satu aksi: tolak jika aksi lain masih berjalan (mencegah
     * tombol ditekan dua kali), pasang status busy, terjemahkan error.
     */
    private fun runAction(action: BusyAction, block: suspend () -> Unit) {
        if (_uiState.value.busy != null) return
        _uiState.update { it.copy(busy = action) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError(FirebaseErrorMapper.fromThrowable(e))
            } finally {
                _uiState.update { it.copy(busy = null) }
                drainPendingTransferCheck()
            }
        }
    }

    private fun showSuccess(text: String) = _messages.trySend(UiMessage(text, MessageKind.SUCCESS))
    private fun showError(text: String) = _messages.trySend(UiMessage(text, MessageKind.ERROR))
    private fun showInfo(text: String) = _messages.trySend(UiMessage(text, MessageKind.INFO))

    companion object {
        /** Gagal membaca transaksi tamu: pindah akun DIBATALKAN supaya data tamu tetap aman. */
        const val MSG_GUEST_READ_FAILED =
            "Transaksi Tamu belum dapat dipastikan lengkap dari server. Anda tetap di akun Tamu. " +
                "Sambungkan internet, pastikan perubahan lokal selesai sinkron, lalu coba lagi. " +
                "Cache offline tidak dipakai untuk migrasi."

        /** Izin ditolak saat membaca (bukan masalah jaringan). */
        const val MSG_GUEST_READ_DENIED =
            "Akses ke transaksi tamu ditolak server, jadi Anda tetap di akun Tamu. Keluar-masuk aplikasi lalu coba lagi."

        const val MSG_TRANSFER_STORAGE_FAILED =
            "Salinan transaksi tamu gagal disimpan aman di HP karena gangguan sementara. " +
                "Anda tetap di akun Tamu. Periksa penyimpanan lalu coba lagi."

        const val MSG_TRANSFER_STORAGE_PERMANENT =
            "Kunci lama tidak dapat digunakan atau data pemulihan rusak. Tidak ada reset kunci, " +
                "dan salinan lama tidak dihapus. Hapus secara lokal hanya setelah membaca peringatan."

        const val MSG_GOOGLE_IDENTITY_UNKNOWN =
            "Masuk & Salin tidak tersedia karena akun Google tidak memberikan email atau " +
                "identitas tujuan yang bisa diverifikasi secara permanen sebelum login. " +
                "Anda boleh memilih Tetap Masuk tanpa menyalin setelah memahami bahwa " +
                "transaksi Tamu mungkin tidak bisa diakses kembali."

        const val MSG_TRANSFER_ORPHAN_BLOCKED =
            "Ada file transfer lama tanpa identitas akun tujuan yang dapat dipastikan. " +
                "Masuk & Salin tidak bisa dimulai sebelum file itu ditangani. " +
                "Hapus salinan lokal hanya melalui peringatan eksplisit di dialog pemulihan."

        const val MSG_TRANSFER_EXISTING_UNREADABLE =
            "Ada salinan penyalinan transaksi tamu sebelumnya yang belum bisa dibaca saat ini, jadi tidak ditimpa " +
                "dan Anda tetap di akun Tamu. Coba lagi beberapa saat lagi, atau pilih Tetap Masuk tanpa menyalin."

        fun msgTransferBlocked(otherTarget: String) =
            "Masih ada penyalinan transaksi tamu yang belum selesai ke $otherTarget. " +
                "Masuk ke akun itu untuk melanjutkan atau membuangnya, atau pilih Tetap Masuk tanpa menyalin."

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MoneyTrackerApplication
                AuthViewModel(
                    authRepository = app.container.authRepository,
                    sessionPreferences = app.container.sessionPreferences,
                    guestTransferManager = app.container.guestTransferManager,
                )
            }
        }
    }
}
