package com.example.moneytracker

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.initialize

/**
 * App Check untuk BUILD DEBUG (Tahap 7): debug provider.
 *
 * HP pengembangan / aplikasi yang di-install dari Android Studio tidak lolos
 * Play Integrity, jadi build debug memakai debug provider. Saat pertama kali
 * dipakai, SDK menulis ke Logcat:
 *   "Enter this debug secret into the allow list in the Firebase Console for your project: <TOKEN>"
 * Token itu didaftarkan di Firebase Console > App Check > Apps > (menu ⋮)
 * > Manage debug tokens. Token = RAHASIA: jangan di-commit, jangan dibagikan.
 *
 * File ini hanya ada di `app/src/debug`; build release memakai versi
 * `app/src/release` (Play Integrity), jadi debug provider tidak pernah ikut
 * ke APK rilis.
 */
internal object AppCheckSetup {

    /** Nama provider untuk ditampilkan di dokumen / diagnostik. */
    const val PROVIDER = "debug"

    fun install(app: Application) {
        Firebase.initialize(context = app)
        Firebase.appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    }
}
