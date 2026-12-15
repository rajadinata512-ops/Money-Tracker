package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TransactionFormTest {

    private val now = Instant.parse("2026-12-07T05:00:00Z")

    private fun existing(category: String, type: TransactionType = TransactionType.EXPENSE) =
        TransactionModel("id1", "beli bensin", 20_000, Instant.parse("2026-09-19T11:35:00Z"), type, category)

    @Test
    fun initial_add_defaultsToExpenseFirstCategoryAndNow() {
        val input = TransactionForm.initial(null, now)
        assertEquals(TransactionType.EXPENSE, input.type)
        assertEquals("Makanan", input.selectedCategory)
        assertEquals("", input.amountDigits)
        assertEquals(now, input.date)
    }

    @Test
    fun initial_edit_customCategoryGoesToOtherChip() {
        val input = TransactionForm.initial(existing("bensin"), now)
        assertEquals(TransactionForm.OTHER_CATEGORY, input.selectedCategory)
        assertEquals("bensin", input.customCategory)
        assertEquals("20000", input.amountDigits)
        assertEquals("Bensin", TransactionForm.resolvedCategory(input))
    }

    @Test
    fun initial_edit_knownCategoryStaysOnChip() {
        val input = TransactionForm.initial(existing("Makanan"), now)
        assertEquals("Makanan", input.selectedCategory)
        assertEquals("", input.customCategory)
    }

    @Test
    fun changeType_resetsUnavailableCategory_keepsOther() {
        val food = TransactionForm.initial(null, now)
        assertEquals("Gaji", TransactionForm.changeType(food, TransactionType.INCOME).selectedCategory)
        val other = TransactionForm.initial(existing("bensin"), now)
        val switched = TransactionForm.changeType(other, TransactionType.INCOME)
        assertEquals(TransactionForm.OTHER_CATEGORY, switched.selectedCategory)
        assertEquals("Bensin", TransactionForm.resolvedCategory(switched))
    }

    @Test
    fun otherChipWithEmptyText_requiresName() {
        val input = TransactionForm.initial(null, now).copy(selectedCategory = "Lainnya", customCategory = "   ")
        assertEquals("", TransactionForm.resolvedCategory(input))
        assertEquals("Isi nama kategori terlebih dahulu", TransactionForm.validate(input).category)
        assertEquals("Isi nama kategori terlebih dahulu", TransactionForm.validate(input.copy(customCategory = "LAINNYA")).category)
        assertEquals("Bensin", TransactionForm.resolvedCategory(input.copy(customCategory = "  BENSIN  ")))
        assertEquals("Paket data", TransactionForm.resolvedCategory(input.copy(customCategory = " PAKET   DATA ")))
    }

    @Test
    fun validate_reportsFieldErrors() {
        val empty = TransactionForm.initial(null, now)
        val errors = TransactionForm.validate(empty)
        assertEquals("Judul tidak boleh kosong", errors.title)
        assertEquals("Nominal tidak boleh kosong", errors.amount)
        assertNull(errors.category)

        val longCategory = empty.copy(title = "x", amountDigits = "1", selectedCategory = "Lainnya", customCategory = "k".repeat(51))
        assertTrue(TransactionForm.validate(longCategory).category!!.contains("50"))
    }

    @Test
    fun validate_ok_andDraftIsTrimmed() {
        val input = TransactionForm.initial(null, now).copy(title = "  Belanja  ", amountDigits = "150000")
        assertFalse(TransactionForm.validate(input).hasAny)
        val draft = TransactionForm.toDraft(input)
        assertEquals("Belanja", draft.title)
        assertEquals(150_000L, draft.amount)
        assertEquals("Makanan", draft.category)
    }

    @Test
    fun datePolicy_rangeIs2000ToTodayPlus365() {
        val today = LocalDate.of(2026, 12, 7)
        assertTrue(TransactionDatePolicy.isPickable(LocalDate.of(2000, 1, 1), today))
        assertFalse(TransactionDatePolicy.isPickable(LocalDate.of(1999, 12, 31), today))
        assertTrue(TransactionDatePolicy.isPickable(LocalDate.of(2027, 12, 7), today))
        assertFalse(TransactionDatePolicy.isPickable(LocalDate.of(2027, 12, 8), today))
    }

    /** Bug B22: tanggal lama di luar rentang tidak dijadikan pilihan awal (picker tidak crash). */
    @Test
    fun datePolicy_initialPickerDate_outOfRangeIsNull() {
        val today = LocalDate.of(2026, 12, 7)
        assertNull(TransactionDatePolicy.initialPickerDate(LocalDate.of(1999, 5, 1), today))
        assertEquals(LocalDate.of(2026, 9, 1), TransactionDatePolicy.initialPickerDate(LocalDate.of(2026, 9, 1), today))
    }

    @Test
    fun datePolicy_withDate_keepsHourMinute_dropsSeconds() {
        val zone = ZoneId.of("Asia/Jakarta")
        val current = Instant.parse("2026-12-07T13:45:30Z") // 20.45.30 WIB
        val result = TransactionDatePolicy.withDate(current, LocalDate.of(2026, 11, 1), zone)
        assertEquals(Instant.parse("2026-11-01T13:45:00Z"), result)
    }

    @Test
    fun datePolicy_pickerMillisRoundTrip() {
        val date = LocalDate.of(2026, 12, 7)
        val millis = TransactionDatePolicy.dateToPickerMillis(date)
        assertEquals(Instant.parse("2026-12-07T00:00:00Z").toEpochMilli(), millis)
        assertEquals(date, TransactionDatePolicy.pickerMillisToDate(millis))
    }

    // ------------------------------------------- draf form (Tahap 5 final fix)

    @Test
    fun restoreDraft_sameOwnerAndTarget_keepsInputAndRequest() {
        val saved = TransactionForm.newDraft("A", null, now)
            .copy(input = TransactionForm.initial(null, now).copy(title = "Makan"), reservedTransactionId = "id-9", requestId = "x-1")
        val restored = TransactionForm.restoreDraft(saved, "A", null, null, now)
        assertEquals(saved, restored)
    }

    @Test
    fun restoreDraft_otherOwner_isDiscarded() {
        val saved = TransactionForm.newDraft("A", null, now).copy(input = TransactionForm.initial(null, now).copy(title = "rahasia A"))
        val restored = TransactionForm.restoreDraft(saved, "B", null, null, now)!!
        assertEquals("B", restored.ownerUid)
        assertEquals("", restored.input.title)
        assertNull(restored.reservedTransactionId)
    }

    @Test
    fun restoreDraft_otherTarget_isDiscarded() {
        val saved = TransactionForm.newDraft("A", existing("Makanan"), now).copy(requestId = "x-1")
        val restored = TransactionForm.restoreDraft(saved, "A", null, null, now)!!
        assertNull(restored.targetId)
        assertNull(restored.requestId)
    }

    /** Putar layar / pemulihan proses: draf melewati Bundle sebagai Serializable. */
    @Test
    fun draft_survivesJavaSerialization() {
        val draft = TransactionForm.newDraft("A", existing("bensin"), now).copy(reservedTransactionId = "id-1", submitted = true)
        val bytes = java.io.ByteArrayOutputStream().also { out ->
            java.io.ObjectOutputStream(out).use { it.writeObject(draft) }
        }.toByteArray()
        val copy = java.io.ObjectInputStream(bytes.inputStream()).use { it.readObject() }
        assertEquals(draft, copy)
    }

    // ------------------------- target edit, Loading/Error, dan penutupan form

    /** Skenario 1: transaksi sedang dihapus (hilang dari daftar) lalu HP diputar. */
    @Test
    fun restoreDraft_editTargetMissing_butSavedDraftMatches_keepsDraftAndRequest() {
        val saved = TransactionForm.newDraft("A", existing("Makanan"), now).copy(requestId = "vm1-3")
        val restored = TransactionForm.draftFor(saved, "A", "id1", existing = null, now = now)
        assertEquals(saved, restored)
        assertFalse(restored.closing)
    }

    @Test
    fun draftFor_editTargetMissing_withoutDraft_closesImmediately() {
        val draft = TransactionForm.draftFor(null, "A", "id1", existing = null, now = now)
        assertTrue(draft.closing)
        assertTrue(TransactionForm.isLocked(draft))
    }

    /** Skenario 3: setelah hasil sukses, form terkunci selama animasi tutup. */
    @Test
    fun closingDraft_isLocked_evenWithoutRequest() {
        val draft = TransactionForm.newDraft("A", null, now).copy(closing = true)
        assertNull(draft.requestId)
        assertTrue(TransactionForm.isLocked(draft))
    }

    @Test
    fun shouldCloseForMissingTarget_onlyWhenNothingPending() {
        val editing = TransactionForm.newDraft("A", existing("Makanan"), now)
        assertTrue(TransactionForm.shouldCloseForMissingTarget(editing, listLoaded = true, targetExists = false))
        // Skenario 2: Loading/Error -> hilangnya transaksi bukan tanda dihapus.
        assertFalse(TransactionForm.shouldCloseForMissingTarget(editing, listLoaded = false, targetExists = false))
        // Skenario 1: hapus dari form ini masih menunggu hasil.
        assertFalse(TransactionForm.shouldCloseForMissingTarget(editing.copy(requestId = "r"), true, false))
        // Pesan gagal harus tetap terbaca.
        assertFalse(TransactionForm.shouldCloseForMissingTarget(editing.copy(message = "ditolak"), true, false))
        assertFalse(TransactionForm.shouldCloseForMissingTarget(editing, listLoaded = true, targetExists = true))
        // Form tambah tidak pernah ditutup karena alasan ini.
        assertFalse(TransactionForm.shouldCloseForMissingTarget(TransactionForm.newDraft("A", null, now), true, false))
    }

    @Test
    fun closingFlag_survivesSerialization() {
        val draft = TransactionForm.newDraft("A", null, now).copy(closing = true)
        val bytes = java.io.ByteArrayOutputStream().also { out ->
            java.io.ObjectOutputStream(out).use { it.writeObject(draft) }
        }.toByteArray()
        val copy = java.io.ObjectInputStream(bytes.inputStream()).use { it.readObject() } as TransactionFormDraft
        assertTrue(copy.closing)
    }
}
