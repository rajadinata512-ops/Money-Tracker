package com.example.moneytracker.data.model

import com.example.moneytracker.data.remote.FirestorePaths
import java.time.Instant

/** Firestore `type`: jangan mengganti nilai serialisasi Flutter lama. */
enum class TransactionType(val firestoreValue: String, val label: String) {
    INCOME(FirestorePaths.TYPE_INCOME, "Pemasukan"),
    EXPENSE(FirestorePaths.TYPE_EXPENSE, "Pengeluaran");

    companion object {
        fun fromFirestore(value: String?): TransactionType? =
            entries.firstOrNull { it.firestoreValue == value }
    }
}

/** Data terbaca. `note` opsional; default menjaga data lama dan konstruksi test. */
data class TransactionModel(
    val id: String,
    val title: String,
    val amount: Long,
    val date: Instant,
    val type: TransactionType,
    val category: String,
    val hasPendingWrites: Boolean = false,
    val note: String = "",
    /** Non-financial metadata warning only; never logged or sent to Firestore. */
    val hasInvalidNote: Boolean = false,
) {
    val isIncome: Boolean get() = type == TransactionType.INCOME
}

/** Data yang akan ditulis. `note` terakhir agar pemanggil lama tetap kompatibel. */
data class TransactionDraft(
    val title: String,
    val amount: Long,
    val date: Instant,
    val type: TransactionType,
    val category: String,
    val note: String = "",
    /** Preserve unreadable existing note if editing only financial fields. */
    val preserveUnreadableNote: Boolean = false,
)

enum class SkipReason(val label: String) {
    AMOUNT_NOT_NUMBER("nominal kosong / bukan angka"),
    AMOUNT_NOT_FINITE("nominal NaN / tak hingga"),
    AMOUNT_NOT_POSITIVE("nominal nol atau negatif"),
    AMOUNT_FRACTION("nominal berisi pecahan (bukan rupiah bulat)"),
    AMOUNT_OVER_LIMIT("nominal melebihi Rp999.999.999.999"),
    DATE_INVALID("tanggal bukan Timestamp"),
    TYPE_INVALID("jenis bukan income/expense"),
    NOTE_INVALID("catatan bukan teks"),
}

data class SkippedDocument(val id: String, val reason: SkipReason)

data class TransactionSnapshot(
    val uid: String,
    val items: List<TransactionModel>,
    val skipped: List<SkippedDocument>,
    val isFromCache: Boolean,
    val hasPendingWrites: Boolean,
)
