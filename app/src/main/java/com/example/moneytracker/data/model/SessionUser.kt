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
 * @property sessionId Nomor SESI login (Tahap 4, audit akhir). Diberikan
 *   oleh `AuthRepository`: bertambah setiap kali pengguna masuk dari keadaan
 *   keluar atau berganti UID, dan TETAP sama saat akun tamu ditautkan ke
 *   email/Google (UID sama). Jadi "keluar lalu masuk lagi ke akun A" =
 *   sesi baru, walaupun UID-nya sama. Nilai 0 = bukan sesi aktif (mis.
 *   hasil langsung fungsi login).
 */
data class SessionUser(
    val uid: String,
    val email: String?,
    val isAnonymous: Boolean,
    val displayName: String? = null,
    val providerIds: Set<String> = emptySet(),
    val sessionId: Long = 0,
) {
    /** Identitas sesi: UID + nomor sesi. */
    val sessionKey: SessionKey get() = SessionKey(uid, sessionId)

    companion object {
        /** Nilai `providerId` Firebase untuk login email & password. */
        const val PROVIDER_PASSWORD = "password"

        /** Nilai `providerId` Firebase untuk login Google. */
        const val PROVIDER_GOOGLE = "google.com"
    }
}

/**
 * Identitas satu sesi login. Dua sesi dengan UID sama (keluar lalu masuk
 * lagi) dianggap BERBEDA, sehingga pesan, tombol, dan operasi dari sesi lama
 * tidak bisa memengaruhi sesi baru. Account linking (UID sama, tanpa keluar)
 * tetap sesi yang sama.
 */
data class SessionKey(val uid: String, val sessionId: Long)
