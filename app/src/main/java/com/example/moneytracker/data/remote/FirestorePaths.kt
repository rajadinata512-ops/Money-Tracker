package com.example.moneytracker.data.remote

/**
 * Nama koleksi & field Cloud Firestore — SATU-SATUNYA tempat nama-nama ini
 * ditulis di kode Kotlin.
 *
 * Asal-usul: disalin persis dari aplikasi Flutter lama supaya data lama tetap
 * terbaca dan aplikasi Flutter lama tetap bisa membaca data baru:
 * - `firestore_service.dart`  -> `_db.collection('users').doc(uid).collection('transactions')`
 * - `transaction_model.dart`  -> field `title`, `amount`, `date`, `type`, `category`
 * - `transaction_model.dart`  -> nilai `type` hanya `income` / `expense`
 * - `transaction_model.dart`  -> fallback kategori `Lainnya` untuk dokumen lama
 *
 * Struktur:
 * ```
 * users/{uid}/transactions/{transactionId}
 * ```
 */
object FirestorePaths {
    const val USERS = "users"
    const val TRANSACTIONS = "transactions"

    const val FIELD_TITLE = "title"
    const val FIELD_AMOUNT = "amount"
    const val FIELD_DATE = "date"
    const val FIELD_TYPE = "type"
    const val FIELD_CATEGORY = "category"

    const val TYPE_INCOME = "income"
    const val TYPE_EXPENSE = "expense"

    /** Kategori pengganti untuk dokumen lama yang belum punya field `category`. */
    const val DEFAULT_CATEGORY = "Lainnya"

    /** Kelima field yang wajib ada pada dokumen transaksi baru. */
    val TRANSACTION_FIELDS: List<String> = listOf(
        FIELD_TITLE,
        FIELD_AMOUNT,
        FIELD_DATE,
        FIELD_TYPE,
        FIELD_CATEGORY,
    )

    /**
     * Path koleksi transaksi milik satu pengguna, mis. `users/abc123/transactions`.
     * Menolak UID kosong agar tidak pernah terbentuk path `users//transactions`.
     */
    fun transactionsPath(uid: String): String {
        require(uid.isNotBlank()) { "UID tidak boleh kosong" }
        return "$USERS/$uid/$TRANSACTIONS"
    }
}
