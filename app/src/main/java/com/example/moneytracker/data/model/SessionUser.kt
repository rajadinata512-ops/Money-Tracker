package com.example.moneytracker.data.model

/**
 * Data pengguna yang sedang login, versi sederhana dari `FirebaseUser`.
 *
 * Dipisah dari kelas Firebase supaya ViewModel dan UI tidak bergantung
 * langsung pada SDK Firebase (lebih mudah diuji dan diganti).
 *
 * @property uid ID unik Firebase Authentication. Dipakai sebagai nama
 *   dokumen di `users/{uid}/transactions`.
 * @property email Email akun; `null` untuk akun tamu (anonymous).
 * @property isAnonymous `true` jika akun tamu.
 * @property displayName Nama dari akun Google; `null` untuk email/tamu.
 * @property providerIds Metode login yang terhubung ke akun ini, misalnya
 *   `password` (email & password) dan/atau `google.com`. Kosong untuk tamu.
 *   Ditambahkan di Tahap 3 untuk menampilkan "Metode login" di profil.
 */
data class SessionUser(
    val uid: String,
    val email: String?,
    val isAnonymous: Boolean,
    val displayName: String? = null,
    val providerIds: Set<String> = emptySet(),
) {
    companion object {
        /** Nilai `providerId` Firebase untuk login email & password. */
        const val PROVIDER_PASSWORD = "password"

        /** Nilai `providerId` Firebase untuk login Google. */
        const val PROVIDER_GOOGLE = "google.com"
    }
}
