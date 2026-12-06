package com.example.moneytracker.domain

/** Tindakan saat aplikasi baru dibuka. */
enum class SessionStartAction {
    /** Sudah ada sesi tersimpan -> langsung ke dashboard. */
    RESTORE_SESSION,

    /** Pemakaian pertama di HP ini -> otomatis masuk sebagai tamu. */
    AUTO_GUEST,

    /** Pernah punya sesi lalu logout -> tampilkan halaman login. */
    SHOW_LOGIN,
}

/**
 * Aturan pembukaan aplikasi (perbaikan bug B02 Flutter).
 *
 * | Ada sesi aktif? | Pernah punya sesi? | Hasil           |
 * |-----------------|--------------------|-----------------|
 * | ya              | (apa saja)         | RESTORE_SESSION |
 * | tidak           | tidak              | AUTO_GUEST      |
 * | tidak           | ya                 | SHOW_LOGIN      |
 *
 * Flutter lama selalu memilih AUTO_GUEST setiap kali tidak ada sesi,
 * termasuk setelah logout. Prompt proyek melarang itu: "Jangan otomatis
 * membuat akun anonymous baru setelah logout tanpa tindakan pengguna."
 */
object SessionStartPolicy {
    fun decide(hasActiveSession: Boolean, hasHadSessionBefore: Boolean): SessionStartAction = when {
        hasActiveSession -> SessionStartAction.RESTORE_SESSION
        !hasHadSessionBefore -> SessionStartAction.AUTO_GUEST
        else -> SessionStartAction.SHOW_LOGIN
    }
}
