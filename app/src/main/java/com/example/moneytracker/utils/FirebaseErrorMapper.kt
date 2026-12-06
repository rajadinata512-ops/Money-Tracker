package com.example.moneytracker.utils

import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException

/**
 * Menerjemahkan error Firebase menjadi pesan Bahasa Indonesia yang aman
 * ditampilkan ke pengguna (tanpa detail teknis / data pribadi).
 *
 * Dibagi dua lapis supaya bisa diuji tanpa Firebase:
 * 1. [fromAuthErrorCode] & [fromFirestoreCode] — fungsi murni berbasis teks
 *    kode error. Diuji di `FirebaseErrorMapperTest`.
 * 2. [fromThrowable] — memeriksa jenis exception Firebase, lalu memanggil
 *    fungsi murni di atas.
 *
 * Asal-usul pesan Auth: `_mapAuthError` di `auth_provider.dart` (Flutter),
 * dengan perbaikan bug B09: `ERROR_INVALID_CREDENTIAL` berarti email ATAU
 * password salah (Email Enumeration Protection), bukan hanya password.
 */
object FirebaseErrorMapper {

    const val MSG_NETWORK = "Tidak ada koneksi internet. Periksa jaringan Anda."
    const val MSG_TOO_MANY_REQUESTS = "Terlalu banyak percobaan. Coba lagi beberapa saat lagi."
    const val MSG_AUTH_NOT_CONFIGURED =
        "Firebase Authentication belum diaktifkan di Firebase Console (menu Authentication → Get started)."
    const val MSG_UNKNOWN = "Terjadi kesalahan. Coba lagi."

    /** Kode dari `FirebaseAuthException.errorCode`, mis. `ERROR_INVALID_EMAIL`. */
    fun fromAuthErrorCode(code: String?): String = when (code) {
        "ERROR_INVALID_EMAIL" -> "Format email tidak valid."
        "ERROR_USER_NOT_FOUND" -> "Akun tidak ditemukan."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "Email atau password salah."
        "ERROR_EMAIL_ALREADY_IN_USE" -> "Email sudah terdaftar."
        "ERROR_CREDENTIAL_ALREADY_IN_USE" -> "Email ini sudah terhubung ke akun lain."
        "ERROR_WEAK_PASSWORD" -> "Password terlalu lemah (minimal 6 karakter)."
        "ERROR_USER_DISABLED" -> "Akun ini dinonaktifkan. Hubungi pengelola aplikasi."
        "ERROR_TOO_MANY_REQUESTS" -> MSG_TOO_MANY_REQUESTS
        "ERROR_REQUIRES_RECENT_LOGIN" -> "Demi keamanan, silakan login ulang lalu coba lagi."
        "ERROR_PROVIDER_ALREADY_LINKED" -> "Akun ini sudah terhubung dengan email."
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Metode login ini belum diaktifkan di Firebase Console (Authentication → Sign-in method)."
        "ERROR_NETWORK_REQUEST_FAILED" -> MSG_NETWORK
        else -> "Terjadi kesalahan autentikasi. Coba lagi."
    }

    /** Nama enum `FirebaseFirestoreException.Code`, mis. `PERMISSION_DENIED`. */
    fun fromFirestoreCode(codeName: String?): String = when (codeName) {
        "PERMISSION_DENIED" ->
            "Akses ditolak oleh Firestore Security Rules. Pastikan rules sudah sesuai dan Anda sudah login."
        "UNAUTHENTICATED" -> "Sesi login tidak valid. Silakan login ulang."
        "UNAVAILABLE" -> "Server Firestore tidak dapat dihubungi. Periksa koneksi internet Anda."
        "DEADLINE_EXCEEDED" -> "Server Firestore terlalu lama merespons. Coba lagi."
        "NOT_FOUND" ->
            "Database Firestore tidak ditemukan. Pastikan Cloud Firestore sudah dibuat di Firebase Console."
        "FAILED_PRECONDITION" ->
            "Firestore menolak permintaan karena konfigurasi belum lengkap (mis. index atau database)."
        "RESOURCE_EXHAUSTED" -> "Kuota Firestore habis untuk sementara. Coba lagi nanti."
        "INVALID_ARGUMENT" -> "Data yang dikirim ke Firestore tidak valid."
        "CANCELLED" -> "Permintaan dibatalkan."
        else -> "Terjadi kesalahan pada database. Coba lagi."
    }

    /** Pintu masuk utama: terima exception apa pun, kembalikan pesan Indonesia. */
    fun fromThrowable(error: Throwable): String = when (error) {
        // Urutan penting: kelas turunan diperiksa sebelum FirebaseException.
        is FirebaseNetworkException -> MSG_NETWORK
        is FirebaseTooManyRequestsException -> MSG_TOO_MANY_REQUESTS
        is FirebaseAuthException -> fromAuthErrorCode(error.errorCode)
        is FirebaseFirestoreException -> fromFirestoreCode(error.code.name)
        is FirebaseException -> fromGenericFirebaseMessage(error.message)
        else -> MSG_UNKNOWN
    }

    /**
     * Beberapa error konfigurasi hanya terlihat dari teks pesannya. Contoh:
     * Authentication belum di-"Get started" di Console menghasilkan pesan
     * yang memuat `CONFIGURATION_NOT_FOUND`.
     */
    fun fromGenericFirebaseMessage(message: String?): String {
        val text = message.orEmpty()
        return when {
            text.contains("CONFIGURATION_NOT_FOUND") -> MSG_AUTH_NOT_CONFIGURED
            text.contains("API key not valid", ignoreCase = true) ->
                "API key Firebase tidak valid. Unduh ulang google-services.json dari Firebase Console."
            else -> MSG_UNKNOWN
        }
    }
}
