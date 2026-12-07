package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionDraft
import java.time.Instant

/** Data transaksi ditolak sebelum dikirim ke Firestore. Pesannya sudah Bahasa Indonesia. */
class InvalidTransactionException(message: String) : IllegalArgumentException(message)

/**
 * Validasi transaksi SEBELUM ditulis ke Firestore.
 *
 * Batas nominal/judul/kategori sama persis dengan `isValidTransaction` di
 * `firestore.rules`, supaya kesalahan tertangkap di HP dengan pesan yang
 * jelas, bukan "PERMISSION_DENIED" dari server.
 *
 * Asal-usul angka:
 * - [MAX_AMOUNT] 999.999.999.999 : `_maxAmount` Flutter dan rules (12 digit).
 * - [MAX_TITLE_LENGTH] 100       : rules Tahap 2 (judul scan maks 60 + ruang judul manual).
 * - [MAX_CATEGORY_LENGTH] 50     : rules Tahap 2.
 * - [MIN_DATE] / [MAX_DATE]      : rentang tipe Timestamp Firestore,
 *                                  0001-01-01 s.d. 9999-12-31 (UTC).
 * - [MAX_DOCUMENT_ID_BYTES] 1500 : batas ukuran ID dokumen Firestore.
 */
object TransactionValidator {

    const val MAX_AMOUNT = 999_999_999_999L
    const val MAX_TITLE_LENGTH = 100
    const val MAX_CATEGORY_LENGTH = 50
    const val MAX_DOCUMENT_ID_BYTES = 1500
    val MIN_DATE: Instant = Instant.parse("0001-01-01T00:00:00Z")
    val MAX_DATE: Instant = Instant.parse("9999-12-31T23:59:59.999999999Z")

    /** @return pesan error pertama, atau `null` jika valid. */
    fun validate(draft: TransactionDraft): String? {
        val title = draft.title.trim()
        val category = draft.category.trim()
        return when {
            title.isEmpty() -> "Judul transaksi wajib diisi."
            title.length > MAX_TITLE_LENGTH -> "Judul maksimal $MAX_TITLE_LENGTH karakter."
            // Form Flutter memakai TextFormField satu baris, jadi judul tidak pernah berisi baris baru.
            title.hasLineBreak() -> "Judul tidak boleh berisi baris baru."
            draft.amount <= 0 -> "Nominal harus lebih dari Rp0."
            draft.amount > MAX_AMOUNT -> "Nominal maksimal Rp999.999.999.999."
            category.isEmpty() -> "Kategori wajib dipilih."
            category.length > MAX_CATEGORY_LENGTH -> "Nama kategori maksimal $MAX_CATEGORY_LENGTH karakter."
            category.hasLineBreak() -> "Kategori tidak boleh berisi baris baru."
            draft.date < MIN_DATE || draft.date > MAX_DATE -> "Tanggal di luar rentang yang didukung (tahun 1–9999)."
            else -> null
        }
    }

    /** @throws InvalidTransactionException jika tidak valid. */
    fun requireValid(draft: TransactionDraft) {
        validate(draft)?.let { throw InvalidTransactionException(it) }
    }

    /**
     * Aturan ID dokumen Firestore: tidak kosong, tanpa "/", bukan "." atau
     * "..", tidak berpola `__...__` (dicadangkan Firestore), maks 1500 byte.
     *
     * @return pesan error, atau `null` jika valid.
     */
    fun validateDocumentId(id: String): String? = when {
        id.isBlank() -> "ID transaksi kosong."
        id.contains('/') || id == "." || id == ".." -> "ID transaksi tidak valid."
        id.length >= 4 && id.startsWith("__") && id.endsWith("__") -> "ID transaksi tidak valid."
        id.toByteArray(Charsets.UTF_8).size > MAX_DOCUMENT_ID_BYTES -> "ID transaksi terlalu panjang."
        else -> null
    }

    /** @throws InvalidTransactionException jika ID tidak valid. */
    fun requireValidDocumentId(id: String) {
        validateDocumentId(id)?.let { throw InvalidTransactionException(it) }
    }

    private fun String.hasLineBreak(): Boolean = contains('\n') || contains('\r')
}
