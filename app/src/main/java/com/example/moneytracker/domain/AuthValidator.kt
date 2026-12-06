package com.example.moneytracker.domain

/**
 * Validasi form login, daftar, dan reset password.
 *
 * Asal-usul aturan: `_validateEmail`, `_validatePassword`, dan `_emailRegex`
 * di `login_screen_custom.dart` (Flutter), disalin apa adanya supaya
 * perilakunya sama. Fungsi murni tanpa Android/Firebase, jadi bisa diuji
 * langsung di `AuthValidatorTest`.
 */
object AuthValidator {

    /**
     * Batas minimal password = 6 karakter. Asal: requirement prompt dan
     * batas bawaan Firebase Authentication (lebih pendek -> `ERROR_WEAK_PASSWORD`).
     */
    const val MIN_PASSWORD_LENGTH = 6

    /**
     * Regex email Flutter. Bagian-bagiannya:
     * - `[a-zA-Z0-9.!#$%&*+/=?^_`{|}~-]+` : nama sebelum `@` (minimal 1 karakter).
     * - `@[a-zA-Z0-9-]+`                  : `@` lalu nama domain.
     * - `(?:\.[a-zA-Z0-9-]+)*`            : subdomain opsional (`.mail`, dst.).
     * - `\.[a-zA-Z]{2,}`                  : WAJIB diakhiri TLD huruf minimal
     *                                       2 karakter (`.com`, `.id`), jadi
     *                                       `user@localhost` ditolak.
     */
    private val EMAIL_REGEX =
        Regex("""^[a-zA-Z0-9.!#$%&*+/=?^_`{|}~-]+@[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)*\.[a-zA-Z]{2,}$""")

    const val MSG_EMAIL_REQUIRED = "Email wajib diisi"
    const val MSG_EMAIL_INVALID = "Format email tidak valid"
    const val MSG_PASSWORD_REQUIRED = "Password wajib diisi"
    const val MSG_PASSWORD_TOO_SHORT = "Password minimal 6 karakter"

    /** @return pesan error, atau `null` jika valid. Spasi di ujung diabaikan. */
    fun validateEmail(raw: String): String? {
        val email = raw.trim()
        return when {
            email.isEmpty() -> MSG_EMAIL_REQUIRED
            !EMAIL_REGEX.matches(email) -> MSG_EMAIL_INVALID
            else -> null
        }
    }

    /** @return pesan error, atau `null` jika valid. Password TIDAK di-trim. */
    fun validatePassword(raw: String): String? = when {
        raw.isEmpty() -> MSG_PASSWORD_REQUIRED
        raw.length < MIN_PASSWORD_LENGTH -> MSG_PASSWORD_TOO_SHORT
        else -> null
    }
}
