package com.example.moneytracker.data.remote

import com.example.moneytracker.data.model.SkipReason
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Date

/** Kompatibilitas dokumen Firestore lama (5 field) dengan catatan opsional. */
class TransactionNotesMapperTest {
    private val date = Instant.parse("2026-06-29T14:51:00Z")
    private fun old(): Map<String, Any?> = mapOf(
        "title" to "Burger Bangor", "amount" to 55_000.0,
        "date" to Date.from(date), "type" to "expense", "category" to "Makanan",
    )
    private fun draft(note: String) = TransactionDraft(
        "Burger Bangor", 55_000, date, TransactionType.EXPENSE, "Makanan", note,
    )
    @Test fun oldDocumentHasEmptyNoteAndExactAmount() {
        val result = TransactionMapper.fromFields("tx-1", old()) as MapResult.Valid
        assertEquals("", result.transaction.note)
        assertEquals(55_000L, result.transaction.amount)
    }
    @Test fun newDocumentKeepsNoteWithoutModifyingAmount() {
        val result = TransactionMapper.fromFields("tx-1", old() + ("note" to "Pajak: Rp5.000")) as MapResult.Valid
        assertEquals("Pajak: Rp5.000", result.transaction.note)
        assertEquals(55_000L, result.transaction.amount)
    }
    @Test fun legacyWritesStillHaveExactlyFiveFields() {
        val map = TransactionMapper.toFirestoreMap(draft(""))
        assertEquals(FirestorePaths.TRANSACTION_FIELDS.toSet(), map.keys)
        assertEquals(55_000L, map["amount"])
    }
    @Test fun optionalNoteIsWrittenOnlyWhenPresent() {
        val map = TransactionMapper.toFirestoreMap(draft("Pajak: Rp5.000"))
        assertEquals("Pajak: Rp5.000", map["note"])
        assertEquals(FirestorePaths.TRANSACTION_FIELDS.toSet() + "note", map.keys)
    }
    @Test fun corruptedNoteDoesNotHideValidFinancialTransaction() {
        val result = TransactionMapper.fromFields("tx-1", old() + ("note" to 42)) as MapResult.Valid
        assertEquals("", result.transaction.note)
        assertTrue(result.transaction.hasInvalidNote)
        assertEquals(55_000L, result.transaction.amount)
        // Isolated total still includes the valid financial record.
        val summary = com.example.moneytracker.domain.TransactionCalculator.summarize(listOf(result.transaction))
        assertEquals(55_000L, summary.totalExpense)
        assertEquals(-55_000L, summary.balance)
    }
    @Test fun excessiveNoteFallsBackWithoutDroppingTransaction() {
        val result = TransactionMapper.fromFields("tx-1", old() + ("note" to "x".repeat(3_001))) as MapResult.Valid
        assertEquals("", result.transaction.note)
        assertTrue(result.transaction.hasInvalidNote)
        assertEquals(55_000L, result.transaction.amount)
    }
    @Test fun fractionalAmountStillRejected() {
        val result = TransactionMapper.fromFields("tx-1", old() + ("amount" to 55_000.5)) as MapResult.Skipped
        assertEquals(SkipReason.AMOUNT_FRACTION, result.reason)
    }
    @Test fun unreadableNoteCanBePreservedWhenEditingOtherFields() {
        val tx = (TransactionMapper.fromFields("tx-1", old() + ("note" to mapOf("bad" to "value"))) as MapResult.Valid).transaction
        val input = com.example.moneytracker.domain.TransactionForm.initial(tx, date)
        assertTrue(input.preserveUnreadableNote)
        val draft = com.example.moneytracker.domain.TransactionForm.toDraft(input.copy(title = "Burger Bangkok"))
        assertTrue(draft.preserveUnreadableNote)
        assertEquals("", draft.note)
        assertTrue(!TransactionMapper.toFirestoreMap(draft).containsKey(FirestorePaths.FIELD_NOTE))
        // Repository update skips FieldValue.delete() when preserveUnreadableNote is true.
    }
    @Test fun editingUnreadableNoteExplicitlyClearsPreserveFlag() {
        val tx = (TransactionMapper.fromFields("tx-1", old() + ("note" to listOf(42))) as MapResult.Valid).transaction
        val input = com.example.moneytracker.domain.TransactionForm.initial(tx, date)
        val modified = input.copy(note = "Catatan pengganti", preserveUnreadableNote = false)
        val draft = com.example.moneytracker.domain.TransactionForm.toDraft(modified)
        assertTrue(!draft.preserveUnreadableNote)
        assertEquals("Catatan pengganti", TransactionMapper.toFirestoreMap(draft)[FirestorePaths.FIELD_NOTE])
    }

}
