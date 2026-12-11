package com.example.moneytracker

import android.content.Context
import com.example.moneytracker.data.local.SessionPreferences
import com.example.moneytracker.data.remote.GoogleCredentialDataSource
import com.example.moneytracker.data.remote.ReceiptImageLoader
import com.example.moneytracker.data.repository.AuthRepository
import com.example.moneytracker.data.repository.ReceiptScanner
import com.example.moneytracker.data.repository.ReceiptScannerRepository
import com.example.moneytracker.data.repository.TransactionRepository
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
 * Tahap 3: menerima `Context` aplikasi (untuk SharedPreferences dan
 * Credential Manager) dan menghapus repository diagnostik Tahap 2.
 * Tahap 4: menambahkan Cloud Firestore + TransactionRepository.
 * Tahap 7: ReceiptScannerRepository (Scan Struk lewat Firebase AI Logic).
 *
 * @param appContext WAJIB context Application (bukan Activity) karena
 *   objek di sini hidup selama aplikasi berjalan.
 */
class AppContainer(private val appContext: Context) {

    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    // Cache offline (persistence) Firestore aktif secara default di Android,
    // jadi daftar transaksi tetap tampil dan bisa ditambah saat offline.
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    private val googleCredentialDataSource: GoogleCredentialDataSource by lazy {
        GoogleCredentialDataSource(appContext)
    }

    val sessionPreferences: SessionPreferences by lazy { SessionPreferences(appContext) }

    val authRepository: AuthRepository by lazy {
        AuthRepository(firebaseAuth, googleCredentialDataSource)
    }

    /**
     * `currentUid` dibaca langsung dari Firebase Auth setiap kali dipanggil,
     * supaya repository bisa menolak operasi jika sesi sudah berganti.
     */
    val transactionRepository: TransactionRepository by lazy {
        TransactionRepository(firestore) { firebaseAuth.currentUser?.uid }
    }

    /** Tahap 7: pembaca struk (foto -> Gemini -> data form). Tidak menulis ke Firestore. */
    val receiptScanner: ReceiptScanner by lazy {
        ReceiptScannerRepository(ReceiptImageLoader(appContext))
    }
}
