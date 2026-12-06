package com.example.moneytracker.viewmodel

import com.example.moneytracker.data.model.SessionUser
import com.google.firebase.auth.AuthCredential

/**
 * Status autentikasi aplikasi — penentu layar mana yang tampil
 * (padanan `_AuthGate` di `main.dart` Flutter).
 */
sealed interface AuthState {
    /** Memeriksa sesi / login tamu otomatis sedang berjalan. */
    data object Loading : AuthState

    /** Tidak ada sesi -> halaman Login. */
    data object LoggedOut : AuthState

    /** Ada sesi (tamu atau akun) -> dashboard. */
    data class LoggedIn(val user: SessionUser) : AuthState
}

/** Aksi yang sedang berjalan; dipakai untuk spinner & menonaktifkan tombol. */
enum class BusyAction { EMAIL, GOOGLE, GUEST, RESET_PASSWORD, LOGOUT }

/**
 * Permintaan pindah dari akun tamu ke akun lain yang SUDAH terdaftar.
 * Disimpan sementara sampai pengguna menjawab dialog peringatan.
 */
sealed interface GuestSwitchRequest {
    /** Teks tujuan untuk dialog, mis. email akun. */
    val targetLabel: String

    /** UID akun tamu saat permintaan dibuat. */
    val guestUid: String

    /**
     * Permintaan hanya sah selama sesi masih akun tamu yang SAMA. Jika sesi
     * berubah (logout, akun berganti, tamu sudah di-upgrade), permintaan
     * harus dibuang beserta password/credential di dalamnya.
     */
    fun isStillValidFor(user: SessionUser?): Boolean =
        user != null && user.isAnonymous && user.uid == guestUid

    /**
     * Password hanya hidup di memori ViewModel sampai dialog dijawab
     * (tidak masuk SavedStateHandle, Bundle, SharedPreferences, atau log).
     */
    class Email(
        val email: String,
        val password: String,
        override val guestUid: String,
    ) : GuestSwitchRequest {
        override val targetLabel: String get() = email

        // Sengaja tidak menampilkan password jika objek ini tercetak.
        override fun toString(): String = "GuestSwitchRequest.Email(email=$email, password=***)"
    }

    class Google(
        val credential: AuthCredential,
        val email: String?,
        override val guestUid: String,
    ) : GuestSwitchRequest {
        override val targetLabel: String get() = email ?: "akun Google tersebut"

        override fun toString(): String = "GuestSwitchRequest.Google(email=$email)"
    }
}

/** State tambahan layar autentikasi selain [AuthState]. */
data class AuthUiState(
    val busy: BusyAction? = null,
    /** Bukan `null` = dialog reset password tampil, berisi email awal. */
    val forgotPasswordEmail: String? = null,
    /** Bukan `null` = dialog peringatan akun tamu tampil. */
    val pendingGuestSwitch: GuestSwitchRequest? = null,
)

enum class MessageKind { INFO, SUCCESS, ERROR }

/** Pesan sekali-tampil untuk Snackbar. */
data class UiMessage(val text: String, val kind: MessageKind)
