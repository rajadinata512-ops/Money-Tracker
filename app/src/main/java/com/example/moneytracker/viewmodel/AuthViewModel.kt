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
import com.example.moneytracker.domain.SessionStartAction
import com.example.moneytracker.domain.SessionStartPolicy
import com.example.moneytracker.utils.FirebaseErrorMapper
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
 */
class AuthViewModel(
    private val authRepository: AuthRepository,
    private val sessionPreferences: SessionPreferences,
) : ViewModel() {

    /** `true` selama keputusan awal (termasuk login tamu otomatis) berjalan. */
    private val isStarting = MutableStateFlow(true)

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
                if (user != null) sessionPreferences.markHadSession()
                val pending = _uiState.value.pendingGuestSwitch
                if (pending != null && !pending.isStillValidFor(user)) {
                    _uiState.update { it.copy(pendingGuestSwitch = null) }
                }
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

    fun confirmGuestSwitch() {
        val request = _uiState.value.pendingGuestSwitch ?: return
        // Credential/password langsung dibuang dari state, apa pun hasilnya.
        _uiState.update { it.copy(pendingGuestSwitch = null) }
        if (!request.isStillValidFor(authRepository.currentUser)) {
            showError("Sesi sudah berubah. Silakan ulangi langkah masuk.")
            return
        }
        val action = if (request is GuestSwitchRequest.Google) BusyAction.GOOGLE else BusyAction.EMAIL
        runAction(action) {
            when (request) {
                is GuestSwitchRequest.Email -> authRepository.signInWithEmail(request.email, request.password)
                is GuestSwitchRequest.Google -> authRepository.signInWithCredential(request.credential)
            }
            showSuccess("Berhasil masuk ke ${request.targetLabel}.")
        }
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
            showInfo("Anda telah keluar.")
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
            }
        }
    }

    private fun showSuccess(text: String) = _messages.trySend(UiMessage(text, MessageKind.SUCCESS))
    private fun showError(text: String) = _messages.trySend(UiMessage(text, MessageKind.ERROR))
    private fun showInfo(text: String) = _messages.trySend(UiMessage(text, MessageKind.INFO))

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MoneyTrackerApplication
                AuthViewModel(
                    authRepository = app.container.authRepository,
                    sessionPreferences = app.container.sessionPreferences,
                )
            }
        }
    }
}
