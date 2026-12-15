package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionDraft
import java.time.Instant

class InvalidTransactionException(message: String) : IllegalArgumentException(message)

/** Validasi field transaksi sebelum penulisan. Batas 5 field lama dipertahankan. */
object TransactionValidator {
    const val MAX_AMOUNT = 999_999_999_999L
    const val MAX_TITLE_LENGTH = 100
    const val MAX_CATEGORY_LENGTH = 50
    /** Batasi ukuran catatan agar aman dari payload terlalu besar dan konsisten Rules usulan. */
    const val MAX_NOTE_LENGTH = 3_000
    const val MAX_DOCUMENT_ID_BYTES = 1500
    val MIN_DATE: Instant = Instant.parse("0001-01-01T00:00:00Z")
    val MAX_DATE: Instant = Instant.parse("9999-12-31T23:59:59.999999999Z")

    fun validate(draft: TransactionDraft): String? {
        val title = draft.title.trim()
        val category = draft.category.trim()
        val note = draft.note.trim()
        return when {
            title.isEmpty() -> "Judul transaksi wajib diisi."
            title.length > MAX_TITLE_LENGTH -> "Judul maksimal $MAX_TITLE_LENGTH karakter."
            title.hasLineBreak() -> "Judul tidak boleh berisi baris baru."
            draft.amount <= 0 -> "Nominal harus lebih dari Rp0."
            draft.amount > MAX_AMOUNT -> "Nominal maksimal Rp999.999.999.999."
            category.isEmpty() -> "Kategori wajib dipilih."
            category.length > MAX_CATEGORY_LENGTH -> "Nama kategori maksimal $MAX_CATEGORY_LENGTH karakter."
            category.hasLineBreak() -> "Kategori tidak boleh berisi baris baru."
            note.length > MAX_NOTE_LENGTH -> "Catatan maksimal $MAX_NOTE_LENGTH karakter."
            draft.date < MIN_DATE || draft.date > MAX_DATE -> "Tanggal di luar rentang yang didukung (tahun 1–9999)."
            else -> null
        }
    }

    fun requireValid(draft: TransactionDraft) {
        validate(draft)?.let { throw InvalidTransactionException(it) }
    }

    fun validateDocumentId(id: String): String? = when {
        id.isBlank() -> "ID transaksi kosong."
        id.contains('/') || id == "." || id == ".." -> "ID transaksi tidak valid."
        id.length >= 4 && id.startsWith("__") && id.endsWith("__") -> "ID transaksi tidak valid."
        id.toByteArray(Charsets.UTF_8).size > MAX_DOCUMENT_ID_BYTES -> "ID transaksi terlalu panjang."
        else -> null
    }

    fun requireValidDocumentId(id: String) {
        validateDocumentId(id)?.let { throw InvalidTransactionException(it) }
    }

    private fun String.hasLineBreak(): Boolean = contains('\n') || contains('\r')
}
