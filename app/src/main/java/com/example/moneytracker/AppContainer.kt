package com.example.moneytracker

import android.content.Context
import com.example.moneytracker.data.local.SessionPreferences
import com.example.moneytracker.data.remote.GoogleCredentialDataSource
import com.example.moneytracker.data.repository.AuthRepository
import com.google.firebase.auth.FirebaseAuth

/**
 * "Wadah" dependency manual (tanpa Hilt/Koin) — satu instance per aplikasi.
 *
 * Padanan Flutter: `MultiProvider` di `main.dart` yang membuat
 * `FirestoreService` sekali lalu membagikannya ke semua provider.
 *
 * Firebase sendiri sudah diinisialisasi otomatis oleh SDK (lewat
 * FirebaseInitProvider) dari google-services.json SEBELUM
 * `Application.onCreate()`, jadi di sini cukup mengambil instance-nya.
 * Semua dibuat `by lazy` supaya tidak ada pekerjaan berat saat aplikasi
 * baru dibuka.
 *
 * Tahap 3: menerima `Context` aplikasi (untuk SharedPreferences dan
 * Credential Manager) dan menghapus repository diagnostik Tahap 2.
 * Tahap berikutnya menambahkan repository baru di sini
 * (Tahap 4: TransactionRepository, Tahap 7: ReceiptScannerRepository).
 *
 * @param appContext WAJIB context Application (bukan Activity) karena
 *   objek di sini hidup selama aplikasi berjalan.
 */
class AppContainer(private val appContext: Context) {

    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private val googleCredentialDataSource: GoogleCredentialDataSource by lazy {
        GoogleCredentialDataSource(appContext)
    }

    val sessionPreferences: SessionPreferences by lazy { SessionPreferences(appContext) }

    val authRepository: AuthRepository by lazy {
        AuthRepository(firebaseAuth, googleCredentialDataSource)
    }
}
