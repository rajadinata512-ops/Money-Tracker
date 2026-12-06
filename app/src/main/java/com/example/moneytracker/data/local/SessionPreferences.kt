package com.example.moneytracker.data.local

import android.content.Context
import androidx.core.content.edit

/**
 * Penyimpanan lokal kecil (SharedPreferences) untuk SATU penanda:
 * "apakah aplikasi di HP ini sudah pernah punya sesi login?".
 *
 * Kenapa perlu: aplikasi Flutter lama membuat akun tamu baru SETIAP kali
 * aplikasi dibuka tanpa sesi, termasuk setelah pengguna sengaja logout
 * (bug B02). Akibatnya akun anonymous kosong menumpuk di Firebase (12 akun
 * yatim pada audit Tahap 2). Aturan baru: login tamu otomatis HANYA pada
 * pemakaian pertama. Setelah itu tamu hanya dibuat jika pengguna menekan
 * "Lanjutkan sebagai Tamu".
 *
 * Yang disimpan hanya nilai true/false — bukan email, password, atau token.
 * Sesi login itu sendiri disimpan otomatis oleh Firebase Authentication.
 */
class SessionPreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /** `true` jika HP ini pernah punya sesi login (tamu atau akun). */
    val hasHadSession: Boolean
        get() = prefs.getBoolean(KEY_HAS_HAD_SESSION, false)

    /** Dipanggil setiap kali ada sesi aktif. Hanya menulis sekali. */
    fun markHadSession() {
        if (!hasHadSession) {
            prefs.edit { putBoolean(KEY_HAS_HAD_SESSION, true) }
        }
    }

    private companion object {
        const val FILE_NAME = "money_tracker_session"
        const val KEY_HAS_HAD_SESSION = "has_had_session"
    }
}
