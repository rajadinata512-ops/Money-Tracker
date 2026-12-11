package com.example.moneytracker

import android.app.Application

/**
 * Kelas Application kustom — dibuat Android satu kali, sebelum Activity apa
 * pun. Didaftarkan di AndroidManifest.xml lewat
 * `android:name=".MoneyTrackerApplication"`.
 *
 * Tugasnya menyimpan [AppContainer] agar semua ViewModel memakai instance
 * repository yang sama, dan (Tahap 7) memasang Firebase App Check SEBELUM
 * layanan Firebase mana pun dipakai. Provider-nya beda per build:
 * `app/src/debug/.../AppCheckSetup.kt` (debug provider) dan
 * `app/src/release/.../AppCheckSetup.kt` (Play Integrity).
 */
class MoneyTrackerApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Tahap 7: App Check dipasang paling awal, sebelum Auth/Firestore/AI dipakai.
        AppCheckSetup.install(this)
        // Tahap 3: `this` = context Application (hidup selama aplikasi berjalan).
        container = AppContainer(this)
    }
}
