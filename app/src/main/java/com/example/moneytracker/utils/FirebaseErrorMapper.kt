package com.example.moneytracker.utils

import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.moneytracker.data.remote.GoogleSignInInvalidResponseException
import com.example.moneytracker.data.remote.GoogleSignInNotConfiguredException
import com.example.moneytracker.data.repository.SessionChangedException
import com.example.moneytracker.domain.InvalidTransactionException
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
 *
 * Tahap 3 menambahkan error "Masuk dengan Google" (Credential Manager) dan
 * beberapa kode Auth baru (akun dengan metode login lain, sesi kedaluwarsa).
 * Tahap 4 menambahkan error validasi transaksi.
 */
object FirebaseErrorMapper {

    const val MSG_NETWORK = "Tidak ada koneksi internet. Periksa jaringan Anda."
    const val MSG_TOO_MANY_REQUESTS = "Terlalu banyak percobaan. Coba lagi beberapa saat lagi."
    const val MSG_AUTH_NOT_CONFIGURED =
        "Firebase Authentication belum diaktifkan di Firebase Console (menu Authentication → Get started)."
    const val MSG_UNKNOWN = "Terjadi kesalahan. Coba lagi."

    // --- Tahap 3: Masuk dengan Google ---
    const val MSG_GOOGLE_NOT_CONFIGURED =
        "Login Google belum dikonfigurasi. Daftarkan SHA-1 di Firebase Console, aktifkan provider Google, lalu unduh ulang google-services.json."
    const val MSG_GOOGLE_NO_ACCOUNT =
        "Tidak ada akun Google yang bisa dipakai di HP ini. Tambahkan akun Google di Pengaturan HP."
    const val MSG_GOOGLE_INVALID_RESPONSE =
        "Respons login Google tidak valid. Perbarui Google Play services lalu coba lagi."
    const val MSG_GOOGLE_FAILED = "Login dengan Google gagal. Coba lagi."
    // "[16] Account reauth failed". Pada pengujian Tahap 3 penyebabnya SHA-1 debug
    // belum terdaftar di app com.example.moneytracker, jadi itu disebut lebih dulu.
    const val MSG_GOOGLE_REAUTH =
        "Login Google ditolak (kode 16). Pastikan SHA-1 aplikasi sudah terdaftar di Firebase Console dan google-services.json sudah diunduh ulang. Jika sudah, masuk ulang akun Google di Pengaturan HP."
    const val MSG_GOOGLE_CANCELLED = "Login Google dibatalkan."
    const val MSG_GOOGLE_EMAIL_HAS_PASSWORD =
        "Email akun Google ini sudah terdaftar dengan password. Silakan masuk memakai email dan password."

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
        "ERROR_PROVIDER_ALREADY_LINKED" -> "Metode login ini sudah terhubung ke akun Anda."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "Email ini sudah terdaftar dengan metode login lain. Masuk memakai metode tersebut."
        "ERROR_USER_TOKEN_EXPIRED", "ERROR_INVALID_USER_TOKEN" ->
            "Sesi login sudah berakhir. Silakan login ulang."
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
        // NOT_FOUND paling sering berarti dokumen yang diubah sudah terhapus;
        // kemungkinan kedua (jarang): database Cloud Firestore belum dibuat.
        "NOT_FOUND" ->
            "Data tidak ditemukan. Transaksi mungkin sudah dihapus, atau database Cloud Firestore belum dibuat."
        "FAILED_PRECONDITION" ->
            "Firestore menolak permintaan karena konfigurasi belum lengkap (mis. index atau database)."
        "RESOURCE_EXHAUSTED" -> "Kuota Firestore habis untuk sementara. Coba lagi nanti."
        "INVALID_ARGUMENT" -> "Data yang dikirim ke Firestore tidak valid."
        "CANCELLED" -> "Permintaan dibatalkan."
        else -> "Terjadi kesalahan pada database. Coba lagi."
    }

    /** Pintu masuk utama: terima exception apa pun, kembalikan pesan Indonesia. */
    fun fromThrowable(error: Throwable): String = when (error) {
        // Urutan penting: kelas turunan diperiksa sebelum kelas induknya
        // (NoCredentialException sebelum GetCredentialException, dan
        // semua turunan Firebase sebelum FirebaseException).
        // Tahap 4: pesan validasi transaksi sudah Bahasa Indonesia.
        is InvalidTransactionException -> error.message ?: MSG_UNKNOWN
        is SessionChangedException -> "Sesi login berubah sebelum perubahan disimpan. Silakan ulangi."
        is GoogleSignInNotConfiguredException -> MSG_GOOGLE_NOT_CONFIGURED
        is GoogleSignInInvalidResponseException -> MSG_GOOGLE_INVALID_RESPONSE
        is NoCredentialException -> MSG_GOOGLE_NO_ACCOUNT
        is GetCredentialException -> fromCredentialManagerMessage(error.message)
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

    /**
     * Error Credential Manager sering hanya bisa dikenali dari teksnya.
     * Kode `28444` ("Developer console is not set up correctly") muncul jika
     * SHA-1 aplikasi belum didaftarkan atau Web client ID tidak cocok.
     */
    fun fromCredentialManagerMessage(message: String?): String {
        val text = message.orEmpty()
        return when {
            isDeveloperConsoleError(text) -> MSG_GOOGLE_NOT_CONFIGURED
            text.contains("reauth", ignoreCase = true) -> MSG_GOOGLE_REAUTH
            text.contains("network", ignoreCase = true) -> MSG_NETWORK
            else -> MSG_GOOGLE_FAILED
        }
    }

    /**
     * `true` jika pesan "dibatalkan" dari Credential Manager sebenarnya
     * masalah konfigurasi atau akun, BUKAN pengguna menekan Back. Contoh yang
     * dilaporkan: "[16] Account reauth failed" dan "[28444] Developer console
     * is not set up correctly".
     */
    fun isGoogleSetupProblem(message: String?): Boolean {
        val text = message.orEmpty()
        return isDeveloperConsoleError(text) || text.contains("reauth", ignoreCase = true)
    }

    private fun isDeveloperConsoleError(text: String): Boolean =
        text.contains("28444") ||
            text.contains("Developer console is not set up correctly", ignoreCase = true)
}
