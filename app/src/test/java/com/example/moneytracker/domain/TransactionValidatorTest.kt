package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Batas validasi harus sama dengan `isValidTransaction` di firestore.rules. */
class TransactionValidatorTest {

    private fun draft(
        title: String = "Makan siang",
        amount: Long = 25_000L,
        category: String = "Makanan",
        date: Instant = Instant.parse("2026-12-07T03:15:00Z"),
    ) = TransactionDraft(title, amount, date, TransactionType.EXPENSE, category)

    @Test
    fun validDraft_passes_includingBoundaries() {
        assertNull(TransactionValidator.validate(draft()))
        assertNull(TransactionValidator.validate(draft(title = "a".repeat(100))))
        assertNull(TransactionValidator.validate(draft(category = "k".repeat(50))))
        assertNull(TransactionValidator.validate(draft(amount = 999_999_999_999L)))
        assertNull(TransactionValidator.validate(draft(amount = 1L)))
        assertNull(TransactionValidator.validate(draft(date = TransactionValidator.MIN_DATE)))
        assertNull(TransactionValidator.validate(draft(date = TransactionValidator.MAX_DATE)))
    }

    @Test
    fun title_isRequired_max100_singleLine() {
        assertEquals("Judul transaksi wajib diisi.", TransactionValidator.validate(draft(title = "   ")))
        assertEquals("Judul maksimal 100 karakter.", TransactionValidator.validate(draft(title = "a".repeat(101))))
        assertEquals("Judul tidak boleh berisi baris baru.", TransactionValidator.validate(draft(title = "Makan\nsiang")))
    }

    @Test
    fun amount_mustBeBetween1AndMax() {
        assertEquals("Nominal harus lebih dari Rp0.", TransactionValidator.validate(draft(amount = 0L)))
        assertEquals("Nominal harus lebih dari Rp0.", TransactionValidator.validate(draft(amount = -1L)))
        assertEquals("Nominal maksimal Rp999.999.999.999.", TransactionValidator.validate(draft(amount = 1_000_000_000_000L)))
    }

    @Test
    fun category_isRequired_max50_singleLine() {
        assertEquals("Kategori wajib dipilih.", TransactionValidator.validate(draft(category = "")))
        assertEquals("Nama kategori maksimal 50 karakter.", TransactionValidator.validate(draft(category = "k".repeat(51))))
        assertEquals("Kategori tidak boleh berisi baris baru.", TransactionValidator.validate(draft(category = "Ma\rkan")))
    }

    @Test
    fun date_outsideFirestoreTimestampRange_isRejected() {
        val message = "Tanggal di luar rentang yang didukung (tahun 1–9999)."
        assertEquals(message, TransactionValidator.validate(draft(date = TransactionValidator.MIN_DATE.minusNanos(1))))
        assertEquals(message, TransactionValidator.validate(draft(date = TransactionValidator.MAX_DATE.plusNanos(1))))
    }

    @Test
    fun documentId_rules() {
        assertNull(TransactionValidator.validateDocumentId("aB3dE5fG7hI9jK1lM2nO"))
        assertEquals("ID transaksi kosong.", TransactionValidator.validateDocumentId(""))
        assertEquals("ID transaksi kosong.", TransactionValidator.validateDocumentId("   "))
        assertEquals("ID transaksi tidak valid.", TransactionValidator.validateDocumentId("a/b"))
        assertEquals("ID transaksi tidak valid.", TransactionValidator.validateDocumentId("."))
        assertEquals("ID transaksi tidak valid.", TransactionValidator.validateDocumentId(".."))
        assertEquals("ID transaksi tidak valid.", TransactionValidator.validateDocumentId("__id__"))
        assertEquals("ID transaksi terlalu panjang.", TransactionValidator.validateDocumentId("x".repeat(1501)))
    }

    @Test(expected = InvalidTransactionException::class)
    fun requireValid_throwsForInvalidDraft() {
        TransactionValidator.requireValid(draft(amount = 0L))
    }

    @Test(expected = InvalidTransactionException::class)
    fun requireValidDocumentId_throwsForBlankId() {
        TransactionValidator.requireValidDocumentId("")
    }
}
