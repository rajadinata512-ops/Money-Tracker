package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pengujian domain Catatan: tidak memerlukan Firebase atau data pengguna. */
class TransactionNoteIntegrationTest {
    private val now = Instant.parse("2026-12-13T02:00:00Z")
    private val date = LocalDate.of(2026, 6, 29)
    private val zone = ZoneId.of("Asia/Jakarta")

    private val notes = """- Creamy Garlic Cheese (1x Rp22.727)
- BBQ Smoked Beef (1x Rp27.272)

Subtotal: Rp50.000
Pajak: Rp5.000
Grand Total: Rp55.000"""

    private fun item(note: String = "") = TransactionModel(
        id = "burger-1", title = "Burger Bangor", amount = 55_000,
        date = now, type = TransactionType.EXPENSE, category = "Makanan", note = note,
    )

    @Test fun scanPrefillKeepsPrintedGrandTotalAndEditableNote() {
        val receipt = ScannedReceipt("Burger Bangor", 55_000, "Makanan", date, true, note = notes)
        val draft = TransactionForm.newScanDraft("guest-a", receipt, now, zone)
        assertEquals("55000", draft.input.amountDigits)
        assertEquals(notes, draft.input.note)
        assertEquals(notes, TransactionForm.toDraft(draft.input).note)
        assertEquals(55_000L, TransactionForm.toDraft(draft.input).amount)
        assertTrue(draft.fromScan)
    }

    @Test fun editingExistingTransactionPreservesNote() {
        val input = TransactionForm.initial(item(notes), now)
        assertEquals(notes, input.note)
        val revised = input.copy(note = "Catatan diubah pengguna")
        assertEquals("Catatan diubah pengguna", TransactionForm.toDraft(revised).note)
        assertEquals(55_000L, TransactionForm.toDraft(revised).amount)
    }

    @Test fun oldTransactionWithoutNoteOpensWithEmptyNotes() {
        val input = TransactionForm.initial(item(), now)
        assertEquals("", input.note)
        assertEquals("", TransactionForm.toDraft(input).note)
        assertFalse(TransactionForm.validate(input).hasAny)
    }

    @Test fun noteCanHaveNewlinesAndIsOptional() {
        val draft = TransactionDraft("Toko", 15_000L, now, TransactionType.EXPENSE, "Makanan", "A\nB")
        assertEquals(null, TransactionValidator.validate(draft))
        assertEquals(null, TransactionValidator.validate(draft.copy(note = "")))
    }

    @Test fun tooLongNoteRejected() {
        val draft = TransactionDraft("Toko", 15_000L, now, TransactionType.EXPENSE, "Makanan", "X".repeat(TransactionValidator.MAX_NOTE_LENGTH + 1))
        assertTrue(TransactionValidator.validate(draft)?.contains("Catatan maksimal") == true)
    }

    @Test fun guestTransferIncludesNotesWithoutChangingIds() {
        val snapshot = GuestTransferPlan.prepare("guest-a", listOf(item(notes)))
        assertEquals(listOf("burger-1"), snapshot.items.map { it.id })
        assertEquals(notes, snapshot.items.single().draft.note)
        assertEquals(55_000L, snapshot.items.single().draft.amount)
    }

    @Test fun guestTransferLegacyItemWithoutNoteStillWorks() {
        val snapshot = GuestTransferPlan.prepare("guest-a", listOf(item()))
        assertEquals("", snapshot.items.single().draft.note)
        assertEquals(0, snapshot.skippedCount)
    }

    @Test fun transferringTooLongNoteDoesNotSilentlyTruncate() {
        val longItem = item("X".repeat(TransactionValidator.MAX_NOTE_LENGTH + 1))
        val snapshot = GuestTransferPlan.prepare("guest-a", listOf(longItem))
        assertEquals(0, snapshot.items.size)
        assertEquals(1, snapshot.skippedCount)
    }

    @Test fun changeTypeKeepsOtherCustomCategoryAndNote() {
        val current = TransactionForm.initial(item(notes).copy(category = "Bensin"), now)
        val switched = TransactionForm.changeType(current, TransactionType.INCOME)
        assertEquals("Bensin", TransactionForm.resolvedCategory(switched))
        assertEquals(notes, switched.note)
    }
}
