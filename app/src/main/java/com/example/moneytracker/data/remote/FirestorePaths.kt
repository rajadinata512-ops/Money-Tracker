package com.example.moneytracker.data.remote

/** Nama field Firestore. Path dan lima field lama TIDAK berubah. */
object FirestorePaths {
    const val USERS = "users"
    const val TRANSACTIONS = "transactions"
    const val FIELD_TITLE = "title"
    const val FIELD_AMOUNT = "amount"
    const val FIELD_DATE = "date"
    const val FIELD_TYPE = "type"
    const val FIELD_CATEGORY = "category"
    /** Opsional untuk data lama; memerlukan penyesuaian `hasOnly` pada Rules bila ketat. */
    const val FIELD_NOTE = "note"
    const val TYPE_INCOME = "income"
    const val TYPE_EXPENSE = "expense"
    const val DEFAULT_CATEGORY = "Lainnya"
    /** Yang WAJIB ada tetap lima field lama. Note adalah opsional bagi data legacy. */
    val TRANSACTION_FIELDS: List<String> = listOf(
        FIELD_TITLE, FIELD_AMOUNT, FIELD_DATE, FIELD_TYPE, FIELD_CATEGORY,
    )
    val ALLOWED_TRANSACTION_FIELDS: List<String> = TRANSACTION_FIELDS + FIELD_NOTE

    fun transactionsPath(uid: String): String {
        require(uid.isNotBlank()) { "UID tidak boleh kosong" }
        return "$USERS/$uid/$TRANSACTIONS"
    }
}
