package com.example.moneytracker.data.model

import com.example.moneytracker.data.remote.FirestorePaths
import java.time.Instant

/**
 * Jenis transaksi. Nilai [firestoreValue] disimpan di field `type` dan
 * HARUS sama dengan Flutter (`income` / `expense`) serta Security Rules.
 */
enum class TransactionType(val firestoreValue: String, val label: String) {
    INCOME(FirestorePaths.TYPE_INCOME, "Pemasukan"),
    EXPENSE(FirestorePaths.TYPE_EXPENSE, "Pengeluaran");

    companion object {
        /**
         * @return jenis yang cocok, atau `null` jika teksnya tidak dikenal.
         * Flutter lama menganggap teks apa pun selain `income` sebagai
         * pengeluaran; di sini teks tak dikenal ditolak supaya data rusak
         * tidak diam-diam dihitung sebagai pengeluaran.
         */
        fun fromFirestore(value: String?): TransactionType? =
            entries.firstOrNull { it.firestoreValue == value }
    }
}

/**
 * Satu transaksi yang sudah tersimpan — padanan `TransactionModel`
 * di `transaction_model.dart`.
 *
 * Perbedaan dari Flutter (disengaja):
 * - [amount] berupa `Long` rupiah utuh, bukan `double`. Form Flutter juga
 *   hanya menerima digit (RupiahInputFormatter, maks 12 digit), jadi data
 *   lama dari aplikasi selalu bulat. Nilai pecahan hanya mungkin dari luar
 *   aplikasi dan DILEWATI dengan alasan yang dilaporkan (lihat [SkipReason]),
 *   bukan dibulatkan.
 * - [date] berupa `Instant` (titik waktu UTC). Diubah ke tanggal lokal HP
 *   hanya saat ditampilkan/dikelompokkan.
 *
 * @property id ID dokumen Firestore.
 * @property hasPendingWrites `true` jika perubahan transaksi ini baru ada di
 *   HP dan belum dikonfirmasi server (`DocumentSnapshot.metadata.hasPendingWrites()`).
 */
data class TransactionModel(
    val id: String,
    val title: String,
    val amount: Long,
    val date: Instant,
    val type: TransactionType,
    val category: String,
    val hasPendingWrites: Boolean = false,
) {
    val isIncome: Boolean get() = type == TransactionType.INCOME
}

/**
 * Data transaksi yang AKAN disimpan (belum punya ID). Dipakai untuk tambah
 * dan edit, supaya ID tidak pernah ikut ditulis ke isi dokumen.
 */
data class TransactionDraft(
    val title: String,
    val amount: Long,
    val date: Instant,
    val type: TransactionType,
    val category: String,
)

/** Alasan sebuah dokumen tidak bisa dibaca sebagai transaksi. */
enum class SkipReason(val label: String) {
    AMOUNT_NOT_NUMBER("nominal kosong / bukan angka"),
    AMOUNT_NOT_FINITE("nominal NaN / tak hingga"),
    AMOUNT_NOT_POSITIVE("nominal nol atau negatif"),
    AMOUNT_FRACTION("nominal berisi pecahan (bukan rupiah bulat)"),
    AMOUNT_OVER_LIMIT("nominal melebihi Rp999.999.999.999"),
    DATE_INVALID("tanggal bukan Timestamp"),
    TYPE_INVALID("jenis bukan income/expense"),
}

/** Dokumen yang dilewati beserta alasannya (untuk diagnostik). */
data class SkippedDocument(val id: String, val reason: SkipReason)

/**
 * Hasil satu pembaruan listener real-time.
 *
 * Catatan: query memakai `orderBy("date")`, sehingga dokumen yang TIDAK
 * punya field `date` sama sekali tidak pernah dikembalikan Firestore.
 * [skipped] hanya mencakup dokumen yang dikembalikan query.
 */
data class TransactionSnapshot(
    /** Pemilik data ini. */
    val uid: String,
    /** Transaksi valid, terbaru di atas. */
    val items: List<TransactionModel>,
    val skipped: List<SkippedDocument>,
    /** `true` jika data berasal dari cache HP (offline / belum tersambung server). */
    val isFromCache: Boolean,
    /** `true` jika ada perubahan lokal yang belum dikonfirmasi server. */
    val hasPendingWrites: Boolean,
)
