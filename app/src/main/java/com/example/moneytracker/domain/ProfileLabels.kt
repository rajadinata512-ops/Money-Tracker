package com.example.moneytracker.domain

import com.example.moneytracker.data.model.SessionUser

/** Teks profil yang murni (bisa diuji tanpa Compose). Tahap 8. */
object ProfileLabels {

    /** Judul untuk akun tamu. */
    const val GUEST_TITLE = "Pengguna Tamu"

    /**
     * Judul profil (Tahap 8 final fix): tamu -> "Pengguna Tamu"; nama Google
     * yang TIDAK kosong (spasi saja = kosong) -> nama itu; selain itu email;
     * keduanya tidak ada -> "-".
     */
    fun accountTitle(user: SessionUser): String = when {
        user.isAnonymous -> GUEST_TITLE
        !user.displayName.isNullOrBlank() -> user.displayName.trim()
        !user.email.isNullOrBlank() -> user.email.trim()
        else -> "-"
    }

    /** Email ditampilkan di baris kedua hanya jika judulnya sudah nama (bukan email). */
    fun secondaryEmail(user: SessionUser): String? =
        if (!user.isAnonymous && !user.displayName.isNullOrBlank() && !user.email.isNullOrBlank()) user.email.trim() else null

    /**
     * Huruf avatar: huruf/angka pertama nama Google, atau email; `null` untuk
     * tamu / tanpa nama (layar memakai ikon orang). Tanpa library gambar,
     * jadi foto profil Google tidak diunduh.
     */
    fun avatarInitial(user: SessionUser): String? {
        if (user.isAnonymous) return null
        val source = user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: return null
        val first = source.trim().firstOrNull { it.isLetterOrDigit() } ?: return null
        return first.uppercaseChar().toString()
    }
}
