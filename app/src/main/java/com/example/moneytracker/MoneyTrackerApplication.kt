package com.example.moneytracker

import android.app.Application

/**
 * Kelas Application kustom — dibuat Android satu kali, sebelum Activity apa
 * pun. Didaftarkan di AndroidManifest.xml lewat
 * `android:name=".MoneyTrackerApplication"`.
 *
 * Tugasnya hanya menyimpan [AppContainer] agar semua ViewModel memakai
 * instance repository yang sama. Pada Tahap 7, inisialisasi Firebase
 * App Check juga akan ditempatkan di sini.
 */
class MoneyTrackerApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Tahap 3: `this` = context Application (hidup selama aplikasi berjalan).
        container = AppContainer(this)
    }
}
