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
}
