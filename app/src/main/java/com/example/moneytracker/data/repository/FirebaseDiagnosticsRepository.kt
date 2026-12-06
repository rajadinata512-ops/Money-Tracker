package com.example.moneytracker.data.repository

import com.example.moneytracker.data.remote.FirestorePaths
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/** Identitas project Firebase yang terbaca dari google-services.json. */
data class FirebaseProjectInfo(
    val projectId: String,
    val appId: String,
)

/**
 * Hasil uji baca Firestore.
 *
 * @property documentCount jumlah dokumen yang terbaca (maksimal [limit]).
 * @property compatibleCount dokumen yang field-nya sesuai struktur Flutter lama.
 * @property missingCategoryCount dokumen lama tanpa field `category`
 *   (tetap sah; aplikasi akan memakai kategori "Lainnya").
 */
data class FirestoreReadReport(
    val path: String,
    val documentCount: Int,
    val compatibleCount: Int,
    val missingCategoryCount: Int,
    val limit: Int,
)

/**
 * Pemeriksaan koneksi Firebase untuk layar uji Tahap 2.
 *
 * SENGAJA hanya MEMBACA (read-only): tidak ada dokumen yang ditulis, diubah,
 * atau dihapus di database produksi. Uji tulis/ubah/hapus dilakukan di
 * Tahap 4 bersama TransactionRepository.
 *
 * Kelas ini dihapus bersama layar pemeriksaan pada Tahap 3.
 */
class FirebaseDiagnosticsRepository(
    private val firebaseApp: FirebaseApp,
    private val firestore: FirebaseFirestore,
) {

    /** Membaca project ID & app ID dari konfigurasi google-services.json. */
    fun projectInfo(): FirebaseProjectInfo = FirebaseProjectInfo(
        projectId = firebaseApp.options.projectId.orEmpty(),
        appId = firebaseApp.options.applicationId,
    )

    /**
     * Membaca maksimal [READ_LIMIT] dokumen dari `users/{uid}/transactions`
     * LANGSUNG ke server (`Source.SERVER`), bukan dari cache perangkat,
     * supaya hasilnya benar-benar membuktikan koneksi internet + izin rules.
     */
    suspend fun readOwnTransactionsFromServer(uid: String): FirestoreReadReport {
        val path = FirestorePaths.transactionsPath(uid)
        val snapshot = firestore
            .collection(FirestorePaths.USERS)
            .document(uid)
            .collection(FirestorePaths.TRANSACTIONS)
            .limit(READ_LIMIT.toLong())
            .get(Source.SERVER)
            .await()

        val documents = snapshot.documents
        return FirestoreReadReport(
            path = path,
            documentCount = documents.size,
            compatibleCount = documents.count { isCompatibleWithLegacyStructure(it) },
            missingCategoryCount = documents.count { !it.contains(FirestorePaths.FIELD_CATEGORY) },
            limit = READ_LIMIT,
        )
    }

    /**
     * Mencocokkan tipe field dengan `TransactionModel.fromMap` Flutter:
     * title String, amount Number, date Timestamp, type income/expense,
     * category String atau tidak ada (dokumen lama).
     */
    private fun isCompatibleWithLegacyStructure(doc: DocumentSnapshot): Boolean {
        val category = doc.get(FirestorePaths.FIELD_CATEGORY)
        val type = doc.get(FirestorePaths.FIELD_TYPE)
        return doc.get(FirestorePaths.FIELD_TITLE) is String &&
            doc.get(FirestorePaths.FIELD_AMOUNT) is Number &&
            doc.get(FirestorePaths.FIELD_DATE) is Timestamp &&
            (type == FirestorePaths.TYPE_INCOME || type == FirestorePaths.TYPE_EXPENSE) &&
            (category == null || category is String)
    }

    companion object {
        /**
         * Batas 20 dokumen: cukup sebagai sampel pemeriksaan struktur, dan
         * menjaga biaya tetap kecil (Firestore menghitung 1 "read" per
         * dokumen yang terbaca; koleksi kosong tetap dihitung 1 read).
         */
        const val READ_LIMIT = 20
    }
}
