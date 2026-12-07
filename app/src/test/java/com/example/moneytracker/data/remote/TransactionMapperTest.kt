package com.example.moneytracker.data.remote

import com.example.moneytracker.data.model.SkipReason
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Date

/**
 * Dokumen Flutter lama tetap terbaca TEPAT (tanpa pembulatan), dokumen rusak
 * dilewati dengan alasan, dan dokumen baru ditulis dengan tepat 5 field.
 */
class TransactionMapperTest {

    private val date = Instant.parse("2026-12-07T03:15:00Z")

    private fun fields(
        title: Any? = "Makan siang",
        amount: Any? = 25000.0,
        date: Any? = Date.from(this.date),
        type: Any? = "expense",
        category: Any? = "Makanan",
    ): Map<String, Any?> = mapOf(
        "title" to title,
        "amount" to amount,
        "date" to date,
        "type" to type,
        "category" to category,
    )

    private fun valid(fields: Map<String, Any?>): TransactionModel {
        val result = TransactionMapper.fromFields("doc", fields)
        assertTrue("seharusnya valid: $result", result is MapResult.Valid)
        return (result as MapResult.Valid).transaction
    }

    private fun skipReason(fields: Map<String, Any?>): SkipReason {
        val result = TransactionMapper.fromFields("doc", fields)
        assertTrue("seharusnya dilewati: $result", result is MapResult.Skipped)
        return (result as MapResult.Skipped).reason
    }

    @Test
    fun flutterDocument_withWholeDoubleAmount_isReadExactly() {
        val item = valid(fields())
        assertEquals(25_000L, item.amount)
        assertEquals(date, item.date)
        assertEquals(TransactionType.EXPENSE, item.type)
        assertEquals("Makanan", item.category)
        assertEquals(false, item.hasPendingWrites)
        // Nilai maksimum sebagai Double juga tepat (masih jauh di bawah 2^53).
        assertEquals(999_999_999_999L, valid(fields(amount = 999_999_999_999.0)).amount)
    }

    @Test
    fun longAmount_andIncomeType_areRead() {
        val item = valid(fields(amount = 150_000L, type = "income"))
        assertEquals(150_000L, item.amount)
        assertEquals(TransactionType.INCOME, item.type)
    }

    @Test
    fun oldDocumentWithoutCategoryOrTitle_usesFlutterFallbacks() {
        val item = valid(fields(category = null, title = null))
        assertEquals("Lainnya", item.category)
        assertEquals("", item.title)
        assertEquals("Lainnya", valid(fields(category = "   ")).category)
    }

    @Test
    fun legacyFractionalAmount_isSkippedNotRounded() {
        assertEquals(SkipReason.AMOUNT_FRACTION, skipReason(fields(amount = 1500.5)))
        assertEquals(SkipReason.AMOUNT_FRACTION, skipReason(fields(amount = 0.4)))
    }

    @Test
    fun invalidAmounts_haveSpecificReasons() {
        assertEquals(SkipReason.AMOUNT_NOT_NUMBER, skipReason(fields(amount = null)))
        assertEquals(SkipReason.AMOUNT_NOT_NUMBER, skipReason(fields(amount = "25000")))
        assertEquals(SkipReason.AMOUNT_NOT_FINITE, skipReason(fields(amount = Double.NaN)))
        assertEquals(SkipReason.AMOUNT_NOT_FINITE, skipReason(fields(amount = Double.POSITIVE_INFINITY)))
        assertEquals(SkipReason.AMOUNT_NOT_POSITIVE, skipReason(fields(amount = 0)))
        assertEquals(SkipReason.AMOUNT_NOT_POSITIVE, skipReason(fields(amount = -500.0)))
        assertEquals(SkipReason.AMOUNT_NOT_POSITIVE, skipReason(fields(amount = -1L)))
        assertEquals(SkipReason.AMOUNT_OVER_LIMIT, skipReason(fields(amount = 1_000_000_000_000L)))
        assertEquals(SkipReason.AMOUNT_OVER_LIMIT, skipReason(fields(amount = 1.0e12)))
    }

    @Test
    fun invalidDateOrType_isSkipped() {
        assertEquals(SkipReason.DATE_INVALID, skipReason(fields(date = null)))
        assertEquals(SkipReason.DATE_INVALID, skipReason(fields(date = "2026-12-07")))
        // Flutter menganggap teks apa pun sebagai "expense"; di sini ditolak.
        assertEquals(SkipReason.TYPE_INVALID, skipReason(fields(type = "transfer")))
    }

    @Test
    fun pendingWriteFlag_isCarried() {
        val result = TransactionMapper.fromFields("doc", fields(), hasPendingWrites = true)
        assertEquals(true, (result as MapResult.Valid).transaction.hasPendingWrites)
    }

    @Test
    fun toFirestoreMap_hasExactlyFiveFields_andTrimsText() {
        val map = TransactionMapper.toFirestoreMap(
            TransactionDraft(
                title = "  Gaji Desember  ",
                amount = 5_000_000L,
                date = date,
                type = TransactionType.INCOME,
                category = " Gaji ",
            ),
        )
        assertEquals(FirestorePaths.TRANSACTION_FIELDS.toSet(), map.keys)
        assertEquals("Gaji Desember", map["title"])
        assertEquals(5_000_000L, map["amount"])
        assertEquals(Date.from(date), map["date"])
        assertEquals("income", map["type"])
        assertEquals("Gaji", map["category"])
    }
}
