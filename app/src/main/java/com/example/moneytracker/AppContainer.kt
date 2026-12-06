package com.example.moneytracker

import com.example.moneytracker.data.repository.AuthRepository
import com.example.moneytracker.data.repository.FirebaseDiagnosticsRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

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
 * Tahap berikutnya menambahkan repository baru di sini
 * (Tahap 4: TransactionRepository, Tahap 7: ReceiptScannerRepository).
 */
class AppContainer {

    private val firebaseApp: FirebaseApp by lazy { FirebaseApp.getInstance() }
    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    val authRepository: AuthRepository by lazy { AuthRepository(firebaseAuth) }

    /** Hanya untuk layar pemeriksaan Tahap 2; dihapus di Tahap 3. */
    val firebaseDiagnosticsRepository: FirebaseDiagnosticsRepository by lazy {
        FirebaseDiagnosticsRepository(firebaseApp, firestore)
    }
}
