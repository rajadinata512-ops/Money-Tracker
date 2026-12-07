package com.example.moneytracker.data.repository

import android.content.Context
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.remote.GoogleCredentialDataSource
import com.example.moneytracker.domain.SessionNumbering
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** Hasil pendaftaran akun email. */
data class RegisterResult(
    val user: SessionUser,
    /** `true` jika akun tamu di-upgrade (UID dan data tamu tetap). */
    val linkedGuest: Boolean,
)

/** Hasil tombol "Lanjutkan dengan Google". */
sealed interface GoogleSignInResult {
    /** Pengguna menutup lembar pilih akun. */
    data object Cancelled : GoogleSignInResult

    data class SignedIn(
        val user: SessionUser,
        /** `true` jika akun tamu dihubungkan ke Google (UID tetap). */
        val linkedGuest: Boolean,
    ) : GoogleSignInResult

    /**
     * Pengguna tamu memilih akun Google yang SUDAH terdaftar di Firebase.
     * Akun tamu tidak bisa digabung otomatis, jadi pengguna harus diberi
     * peringatan dulu. [credential] dipakai untuk masuk jika ia setuju.
     */
    data class NeedsGuestSwitch(
        val credential: AuthCredential,
        val email: String?,
        /** UID akun tamu saat peringatan dibuat; dipakai untuk cek sesi belum berubah. */
        val guestUid: String,
    ) : GoogleSignInResult
}

/**
 * Satu-satunya pintu ke Firebase Authentication.
 *
 * Padanan Flutter: bagian Auth di `firestore_service.dart` + logika di
 * `auth_provider.dart`, dengan perbaikan:
 * - B04: tamu yang daftar memakai account linking (`linkWithCredential`),
 *   bukan membuat akun baru, sehingga UID dan transaksi tamu tetap.
 * - Tamu yang masuk ke akun lain yang sudah ada TIDAK diproses diam-diam;
 *   ViewModel memberi peringatan dulu (B05 tahap awal; pemindahan data
 *   tamu ke akun tujuan menyusul di Tahap 8).
 * - Jika linking gagal, fungsi ini tidak pernah memanggil signOut, jadi sesi
 *   tamu tetap aktif (Firebase juga tidak mengubah currentUser saat gagal).
 *
 * Status sesi disimpan di [session] (StateFlow). Nilainya diperbarui oleh:
 * 1. `AuthStateListener` Firebase — saat login, logout, atau aplikasi dibuka
 *    dengan sesi tersimpan (sesi disimpan otomatis oleh Firebase).
 * 2. [publishCurrentUser] — setelah setiap operasi. Ini penting untuk
 *    account linking: UID tidak berubah, jadi `AuthStateListener` tidak
 *    selalu terpanggil, padahal `isAnonymous` dan `email` sudah berubah.
 *
 * Repository ini dibuat SATU KALI per aplikasi (di AppContainer), jadi
 * listener tidak perlu dilepas.
 *
 * Tahap 4: mengimplementasikan [SessionSource] (hanya menandai `session`
 * sebagai `override`; perilaku autentikasi tidak berubah).
 */
class AuthRepository(
    private val auth: FirebaseAuth,
    private val googleCredentialDataSource: GoogleCredentialDataSource,
) : SessionSource {

    /** Penghitung nomor sesi; lihat [SessionUser.sessionId]. */
    private var lastSessionId = 0L

    private val _session = MutableStateFlow<SessionUser?>(null)

    /** Pengguna yang sedang login, atau `null` jika belum/tidak login. */
    override val session: StateFlow<SessionUser?> = _session.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        publishSession(firebaseAuth.currentUser)
    }

    init {
        publishSession(auth.currentUser)
        auth.addAuthStateListener(authStateListener)
    }

    /** Dibaca langsung dari Firebase (bukan dari StateFlow). */
    val currentUser: SessionUser?
        get() = auth.currentUser?.toSessionUser()

    suspend fun signInAnonymously(): SessionUser {
        val result = auth.signInAnonymously().await()
        publishCurrentUser()
        return result.user?.toSessionUser() ?: error("Login tamu berhasil tetapi data pengguna kosong")
    }

    suspend fun signInWithEmail(email: String, password: String): SessionUser {
        val result = auth.signInWithEmailAndPassword(email, password).await()
        publishCurrentUser()
        return result.user?.toSessionUser() ?: error("Login berhasil tetapi data pengguna kosong")
    }

    /**
     * Daftar akun email & password.
     * - Jika sedang tamu: hubungkan email ke akun tamu (UID TETAP).
     * - Jika belum login: buat akun baru.
     */
    suspend fun registerWithEmail(email: String, password: String): RegisterResult {
        val current = auth.currentUser
        return if (current != null && current.isAnonymous) {
            val credential = EmailAuthProvider.getCredential(email, password)
            val result = current.linkWithCredential(credential).await()
            publishCurrentUser()
            RegisterResult(
                user = result.user?.toSessionUser() ?: error("Linking berhasil tetapi data pengguna kosong"),
                linkedGuest = true,
            )
        } else {
            val result = auth.createUserWithEmailAndPassword(email, password).await()
            publishCurrentUser()
            RegisterResult(
                user = result.user?.toSessionUser() ?: error("Pendaftaran berhasil tetapi data pengguna kosong"),
                linkedGuest = false,
            )
        }
    }

    /**
     * Login dengan Google.
     * - Jika sedang tamu: coba hubungkan Google ke akun tamu (UID TETAP).
     *   Jika akun Google itu ternyata sudah dipakai akun lain, kembalikan
     *   [GoogleSignInResult.NeedsGuestSwitch] supaya UI memberi peringatan.
     * - Jika belum login: masuk/daftar dengan Google.
     *
     * @throws FirebaseAuthUserCollisionException jika email akun Google
     *   sudah terdaftar dengan metode lain dan tidak bisa digabung.
     */
    suspend fun signInWithGoogle(activityContext: Context): GoogleSignInResult {
        val idToken = googleCredentialDataSource.requestIdToken(activityContext)
            ?: return GoogleSignInResult.Cancelled
        // Parameter kedua (access token) tidak dipakai Firebase untuk Google.
        val credential = GoogleAuthProvider.getCredential(idToken, null)

        val current = auth.currentUser
        if (current != null && current.isAnonymous) {
            return try {
                val result = current.linkWithCredential(credential).await()
                publishCurrentUser()
                GoogleSignInResult.SignedIn(
                    user = result.user?.toSessionUser() ?: error("Linking Google berhasil tetapi data pengguna kosong"),
                    linkedGuest = true,
                )
            } catch (e: FirebaseAuthUserCollisionException) {
                // Linking gagal -> Firebase TIDAK mengubah sesi; akun tamu tetap aktif.
                if (e.errorCode != ERROR_CREDENTIAL_ALREADY_IN_USE) {
                    // Konflik lain (mis. ERROR_EMAIL_ALREADY_IN_USE: email Google ini
                    // sudah terdaftar dengan password). Tidak boleh pindah akun;
                    // ViewModel menampilkan pesan.
                    throw e
                }
                // ERROR_CREDENTIAL_ALREADY_IN_USE: akun Google ini sudah punya akun
                // Firebase sendiri. Firebase biasanya memberi `updatedCredential`
                // (nullable). Jika null, pakai credential Google asal (ID token Google
                // masih berlaku). Keduanya HANYA dipakai setelah pengguna menyetujui
                // dialog peringatan; jika Firebase menolak, error tampil dan sesi
                // tamu tetap utuh.
                GoogleSignInResult.NeedsGuestSwitch(
                    credential = e.updatedCredential ?: credential,
                    email = e.email,
                    guestUid = current.uid,
                )
            }
        }

        val result = auth.signInWithCredential(credential).await()
        publishCurrentUser()
        return GoogleSignInResult.SignedIn(
            user = result.user?.toSessionUser() ?: error("Login Google berhasil tetapi data pengguna kosong"),
            linkedGuest = false,
        )
    }

    /** Dipakai setelah pengguna tamu menyetujui pindah ke akun Google lain. */
    suspend fun signInWithCredential(credential: AuthCredential): SessionUser {
        val result = auth.signInWithCredential(credential).await()
        publishCurrentUser()
        return result.user?.toSessionUser() ?: error("Login berhasil tetapi data pengguna kosong")
    }

    /**
     * Kirim email reset password. Catatan: dengan Email Enumeration
     * Protection (aktif default di Firebase), fungsi ini TETAP sukses walau
     * email tidak terdaftar — demi keamanan, bukan bug.
     */
    suspend fun sendPasswordResetEmail(email: String) {
        auth.sendPasswordResetEmail(email).await()
    }

    /** Keluar dari Firebase dan hapus status credential Google yang diingat. */
    suspend fun signOut() {
        auth.signOut()
        publishCurrentUser()
        googleCredentialDataSource.clearCredentialState()
    }

    private fun publishCurrentUser() {
        publishSession(auth.currentUser)
    }

    /**
     * Satu-satunya tempat [session] diperbarui (dipanggil dari listener
     * Firebase maupun setelah operasi akun), supaya nomor sesi konsisten:
     * - UID sama dengan sesi yang sedang aktif (mis. account linking,
     *   pembaruan profil) -> nomor sesi TETAP.
     * - Masuk dari keadaan keluar, atau UID berbeda -> nomor sesi BARU.
     * Karena nomor ini ikut di nilai StateFlow, "keluar lalu masuk lagi ke
     * akun yang sama" tetap terdeteksi walaupun nilai `null` di antaranya
     * terlewat oleh pengamat (StateFlow hanya menyimpan nilai terakhir).
     */
    @Synchronized
    private fun publishSession(firebaseUser: FirebaseUser?) {
        if (firebaseUser == null) {
            _session.value = null
            return
        }
        val sessionId = SessionNumbering.sessionIdFor(_session.value, firebaseUser.uid) { ++lastSessionId }
        _session.value = firebaseUser.toSessionUser().copy(sessionId = sessionId)
    }

    private fun FirebaseUser.toSessionUser(): SessionUser {
        // providerData selalu memuat entri "firebase"; itu bukan metode login.
        val linkedProviders = providerData.filter { it.providerId != FIREBASE_PROVIDER_ID }
        return SessionUser(
            uid = uid,
            // Cadangan dari data provider: setelah tamu di-link ke Google, email/nama
            // bisa saja baru tersedia di providerData.
            email = email?.takeIf { it.isNotBlank() }
                ?: linkedProviders.firstNotNullOfOrNull { it.email?.takeIf { e -> e.isNotBlank() } },
            isAnonymous = isAnonymous,
            displayName = displayName?.takeIf { it.isNotBlank() }
                ?: linkedProviders.firstNotNullOfOrNull { it.displayName?.takeIf { n -> n.isNotBlank() } },
            providerIds = linkedProviders.map { it.providerId }.toSet(),
        )
    }

    private companion object {
        const val FIREBASE_PROVIDER_ID = "firebase"
        const val ERROR_CREDENTIAL_ALREADY_IN_USE = "ERROR_CREDENTIAL_ALREADY_IN_USE"
    }
}
