package com.example.moneytracker.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Menguji terjemahan kode error Firebase -> pesan Indonesia tanpa koneksi
 * Firebase (hanya teks kode error).
 */
class FirebaseErrorMapperTest {

    @Test
    fun invalidCredential_saysEmailOrPasswordWrong_fixBugB09() {
        // Flutter lama: "Password salah." (menyesatkan). Sekarang:
        assertEquals("Email atau password salah.", FirebaseErrorMapper.fromAuthErrorCode("ERROR_INVALID_CREDENTIAL"))
        assertEquals("Email atau password salah.", FirebaseErrorMapper.fromAuthErrorCode("ERROR_WRONG_PASSWORD"))
    }

    @Test
    fun authCodes_matchFlutterMessages() {
        assertEquals("Format email tidak valid.", FirebaseErrorMapper.fromAuthErrorCode("ERROR_INVALID_EMAIL"))
        assertEquals("Email sudah terdaftar.", FirebaseErrorMapper.fromAuthErrorCode("ERROR_EMAIL_ALREADY_IN_USE"))
        assertEquals(
            "Password terlalu lemah (minimal 6 karakter).",
            FirebaseErrorMapper.fromAuthErrorCode("ERROR_WEAK_PASSWORD"),
        )
    }

    @Test
    fun providerDisabled_pointsToConsoleSetting() {
        val message = FirebaseErrorMapper.fromAuthErrorCode("ERROR_OPERATION_NOT_ALLOWED")
        assertEquals(true, message.contains("Sign-in method"))
    }

    @Test
    fun unknownAuthCode_usesGenericMessage() {
        assertEquals(
            "Terjadi kesalahan autentikasi. Coba lagi.",
            FirebaseErrorMapper.fromAuthErrorCode("KODE_TIDAK_DIKENAL"),
        )
        assertEquals("Terjadi kesalahan autentikasi. Coba lagi.", FirebaseErrorMapper.fromAuthErrorCode(null))
    }

    @Test
    fun firestoreCodes_areTranslated() {
        assertEquals(true, FirebaseErrorMapper.fromFirestoreCode("PERMISSION_DENIED").contains("Security Rules"))
        assertEquals(true, FirebaseErrorMapper.fromFirestoreCode("UNAVAILABLE").contains("koneksi internet"))
        assertEquals(true, FirebaseErrorMapper.fromFirestoreCode("NOT_FOUND").contains("Cloud Firestore"))
        assertEquals(
            "Terjadi kesalahan pada database. Coba lagi.",
            FirebaseErrorMapper.fromFirestoreCode("DATA_LOSS"),
        )
    }

    @Test
    fun configurationNotFound_meansAuthNotStartedInConsole() {
        assertEquals(
            FirebaseErrorMapper.MSG_AUTH_NOT_CONFIGURED,
            FirebaseErrorMapper.fromGenericFirebaseMessage("An internal error has occurred. [ CONFIGURATION_NOT_FOUND ]"),
        )
        assertEquals(FirebaseErrorMapper.MSG_UNKNOWN, FirebaseErrorMapper.fromGenericFirebaseMessage(null))
    }

    @Test
    fun newAuthCodes_tahap3() {
        assertEquals(
            true,
            FirebaseErrorMapper.fromAuthErrorCode("ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL").contains("metode login lain"),
        )
        assertEquals(
            "Sesi login sudah berakhir. Silakan login ulang.",
            FirebaseErrorMapper.fromAuthErrorCode("ERROR_USER_TOKEN_EXPIRED"),
        )
    }

    @Test
    fun googleDeveloperError_pointsToSha1Setup() {
        // Pesan khas jika SHA-1 belum didaftarkan di Firebase Console.
        assertEquals(
            FirebaseErrorMapper.MSG_GOOGLE_NOT_CONFIGURED,
            FirebaseErrorMapper.fromCredentialManagerMessage("[28444] Developer console is not set up correctly."),
        )
        assertEquals(true, FirebaseErrorMapper.MSG_GOOGLE_NOT_CONFIGURED.contains("SHA-1"))
    }

    @Test
    fun googleOtherErrors_haveIndonesianMessages() {
        assertEquals(FirebaseErrorMapper.MSG_NETWORK, FirebaseErrorMapper.fromCredentialManagerMessage("Network error"))
        assertEquals(FirebaseErrorMapper.MSG_GOOGLE_FAILED, FirebaseErrorMapper.fromCredentialManagerMessage(null))
    }

    @Test
    fun cancellationWithSetupProblem_isNotTreatedAsUserCancel() {
        // Contoh nyata: "[16] Account reauth failed" dilaporkan sebagai pembatalan.
        assertEquals(true, FirebaseErrorMapper.isGoogleSetupProblem("[16] Account reauth failed"))
        assertEquals(true, FirebaseErrorMapper.isGoogleSetupProblem("[28444] Developer console is not set up correctly."))
        // Pembatalan murni oleh pengguna.
        assertEquals(false, FirebaseErrorMapper.isGoogleSetupProblem("activity is cancelled by the user."))
        assertEquals(false, FirebaseErrorMapper.isGoogleSetupProblem(null))
    }

    @Test
    fun reauthMessage_isIndonesian() {
        assertEquals(
            FirebaseErrorMapper.MSG_GOOGLE_REAUTH,
            FirebaseErrorMapper.fromCredentialManagerMessage("[16] Account reauth failed"),
        )
    }
}
