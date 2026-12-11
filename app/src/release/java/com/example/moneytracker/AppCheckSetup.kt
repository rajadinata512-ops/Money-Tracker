package com.example.moneytracker

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize

/**
 * App Check untuk BUILD RELEASE (Tahap 7): Play Integrity.
 *
 * Play Integrity memeriksa bahwa permintaan datang dari aplikasi asli yang
 * ditandatangani dengan kunci terdaftar (SHA-256 di Firebase Console), di HP
 * yang tidak dimodifikasi. Agar lolos, aplikasi biasanya harus di-install
 * dari Google Play (lihat TAHAP_7_SCAN.md bagian keterbatasan).
 */
internal object AppCheckSetup {

    const val PROVIDER = "play-integrity"

    fun install(app: Application) {
        Firebase.initialize(context = app)
        Firebase.appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
    }
}
