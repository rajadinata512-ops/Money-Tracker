package com.example.moneytracker.viewmodel

import com.example.moneytracker.data.local.PermanentStoreProblem
import com.example.moneytracker.data.local.TemporaryStoreProblem
import com.example.moneytracker.data.repository.GuestTransferBindResult
import com.example.moneytracker.data.repository.GuestTransferDiscardResult
import com.example.moneytracker.data.repository.GuestTransferOutcome
import com.example.moneytracker.data.repository.PendingTransferLookup
import com.example.moneytracker.domain.GuestTransferPlan
import com.example.moneytracker.domain.PendingGuestTransfer
import com.example.moneytracker.domain.PendingTransferStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tahap 8 final polish: keputusan tampilan yang diterapkan AuthViewModel
 * (dialog + Snackbar). Tanpa Firebase.
 */
class GuestTransferUiPolicyTest {

    private val uid = "target-A"
    private val shown = PendingTransferUi(uid, "a@b.com", total = 3, confirmedItems = 0, status = PendingTransferStatus.RESUMABLE)
    private val record = PendingGuestTransfer(
        guestUid = "guest-1",
        targetUid = null,
        targetLabel = "a@b.com",
        targetEmail = "a@b.com",
        createdAtMillis = 1L,
        snapshot = GuestTransferPlan.prepare("guest-1", emptyList()),
    )

    // Audit #13: discard gagal -> TIDAK ada pesan sukses, dialog tetap terbuka
    @Test
    fun discardFailed_keepsDialog_andShowsNoSuccess() {
        val effect = GuestTransferUiPolicy.afterDiscard(GuestTransferDiscardResult.DeleteFailed, shown)
        assertEquals(PendingDialogChange.Keep, effect.dialog)
        assertEquals(MessageKind.ERROR, effect.message?.kind)
        val success = GuestTransferUiPolicy.afterDiscard(GuestTransferDiscardResult.Discarded, shown).message!!.text
        assertFalse(effect.message!!.text == success)
        assertTrue(effect.message!!.text.contains("belum bisa dihapus"))
        assertTrue(effect.message!!.text.contains("Coba lagi"))
    }

    @Test
    fun discardUnavailable_keepsDialog_withError() {
        val effect = GuestTransferUiPolicy.afterDiscard(GuestTransferDiscardResult.Unavailable(TemporaryStoreProblem.IO), shown)
        assertEquals(PendingDialogChange.Keep, effect.dialog)
        assertEquals(MessageKind.ERROR, effect.message?.kind)
    }

    @Test
    fun discardSucceeded_closesDialog_withInfo() {
        val effect = GuestTransferUiPolicy.afterDiscard(GuestTransferDiscardResult.Discarded, shown)
        assertEquals(PendingDialogChange.Close, effect.dialog)
        assertEquals(MessageKind.INFO, effect.message?.kind)
        assertTrue(effect.message!!.text.contains("3 transaksi"))
    }

    // Audit #7/#8: bind gagal -> penyalinan TIDAK dimulai, dialog Coba Lagi
    @Test
    fun bindFailed_doesNotProceed_showsRetryDialog() {
        val effect = GuestTransferUiPolicy.afterBind(
            GuestTransferBindResult.SaveFailed(record, TemporaryStoreProblem.IO), uid, "a@b.com",
        )!!
        val dialog = effect.dialog as PendingDialogChange.Show
        assertEquals(PendingTransferStatus.BIND_FAILED, dialog.ui.status)
        assertEquals(uid, dialog.ui.targetUid)
        assertNull(effect.message)
    }

    @Test
    fun bindOk_proceeds() {
        assertNull(GuestTransferUiPolicy.afterBind(GuestTransferBindResult.Bound(record.copy(targetUid = uid)), uid, "a@b.com"))
    }

    @Test
    fun notBoundOutcome_showsBindFailed_notSuccess() {
        val effect = GuestTransferUiPolicy.afterOutcome(GuestTransferOutcome.NotBound(record), uid, "a@b.com")
        assertEquals(PendingTransferStatus.BIND_FAILED, (effect.dialog as PendingDialogChange.Show).ui.status)
        assertNull(effect.message)
    }

    @Test
    fun completed_isTheOnlySuccess_andMentionsFailedCleanup() {
        val ok = GuestTransferUiPolicy.afterOutcome(GuestTransferOutcome.Completed("a@b.com", 3, 0, cleanedUp = true), uid, "x")
        assertEquals(MessageKind.SUCCESS, ok.message?.kind)
        assertEquals(PendingDialogChange.Close, ok.dialog)
        val dirty = GuestTransferUiPolicy.afterOutcome(GuestTransferOutcome.Completed("a@b.com", 3, 0, cleanedUp = false), uid, "x")
        assertTrue(dirty.message!!.text.contains("belum bisa dihapus"))
        for (o in listOf(
            GuestTransferOutcome.NotConfirmed(record, 0),
            GuestTransferOutcome.Incomplete(record, 1, permanent = false),
            GuestTransferOutcome.StorageUnavailable(TemporaryStoreProblem.KEYSTORE),
            GuestTransferOutcome.Unrecoverable(PermanentStoreProblem.KEY_LOST, deleted = false),
            GuestTransferOutcome.NothingPending,
        )) {
            assertFalse(GuestTransferUiPolicy.afterOutcome(o, uid, "x").message?.kind == MessageKind.SUCCESS)
        }
    }

    // Audit #9: lookup gagal -> diberitahukan (bukan diam), dialog tidak dibuat dari data yang tidak terbaca
    @Test
    fun lookupUnavailable_isReported_forAccount_silentForGuest() {
        val acc = GuestTransferUiPolicy.afterLookup(PendingTransferLookup.Unavailable(TemporaryStoreProblem.IO), uid, isGuest = false)
        assertEquals(PendingTransferStatus.STORAGE_UNAVAILABLE, (acc.dialog as PendingDialogChange.Show).ui.status)
        assertEquals(0, (acc.dialog as PendingDialogChange.Show).ui.total)
        assertEquals(GuestTransferUiPolicy.MSG_STORAGE_UNAVAILABLE, acc.message?.text)
        val guest = GuestTransferUiPolicy.afterLookup(PendingTransferLookup.Unavailable(TemporaryStoreProblem.IO), "guest-1", isGuest = true)
        assertEquals(MessageKind.ERROR, guest.message?.kind)
        assertEquals(PendingDialogChange.Keep, guest.dialog) // tamu belum punya UID tujuan untuk retry
    }

    @Test
    fun lookupCorrupted_saysWhetherDeleted() {
        val deleted = GuestTransferUiPolicy.afterLookup(PendingTransferLookup.Corrupted(PermanentStoreProblem.AUTHENTICATION_FAILED, true), uid, false)
        assertTrue(deleted.message!!.text.contains("sudah dihapus"))
        val notDeleted = GuestTransferUiPolicy.afterLookup(PendingTransferLookup.Corrupted(PermanentStoreProblem.AUTHENTICATION_FAILED, false), uid, false)
        assertTrue(notDeleted.message!!.text.contains("Tidak ada file yang dihapus otomatis"))
        assertEquals(PendingTransferStatus.LOCAL_UNRECOVERABLE,
            (notDeleted.dialog as PendingDialogChange.Show).ui.status)
    }

    @Test
    fun lookupFound_showsResumable() {
        val effect = GuestTransferUiPolicy.afterLookup(PendingTransferLookup.Found(record.copy(targetUid = uid)), uid, false)
        assertEquals(PendingTransferStatus.RESUMABLE, (effect.dialog as PendingDialogChange.Show).ui.status)
    }

    @Test
    fun legacyOrphan_showsNoTransactionData_butOffersExplicitLocalCleanup() {
        val effect = GuestTransferUiPolicy.afterLookup(PendingTransferLookup.UnidentifiedLocal, "other-user", false)
        val ui = (effect.dialog as PendingDialogChange.Show).ui
        assertEquals(PendingTransferStatus.LEGACY_UNIDENTIFIED, ui.status)
        assertTrue(ui.isLocalCleanup)
        assertEquals(0, ui.total)
        assertEquals("salinan lama di perangkat ini", ui.targetLabel)
        assertNull(effect.message)
        val warning = GuestTransferPlan.localCleanupWarning()
        assertTrue(warning.contains("tidak dapat dikaitkan"))
        assertTrue(warning.contains("pending.bin.tmp"))
        assertTrue(warning.contains("Tidak ada transaksi di Cloud Firestore yang dihapus"))
    }

    @Test
    fun guestCleanupFailed_displaysRetryableLocalCleanup() {
        val effect = GuestTransferUiPolicy.afterLookup(PendingTransferLookup.CleanupFailed, "guest-1", true)
        assertEquals(PendingTransferStatus.CLEANUP_PENDING, (effect.dialog as PendingDialogChange.Show).ui.status)
        assertEquals(MessageKind.ERROR, effect.message?.kind)
    }

    @Test
    fun sessionChanged_preservesConfirmedCount_inUi() {
        val signed = record.copy(targetUid = uid)
        val result = GuestTransferOutcome.Incomplete(signed, confirmedItems = 500, permanent = false, sessionChanged = true)
        val effect = GuestTransferUiPolicy.afterOutcome(result, uid, "a@b.com")
        val ui = (effect.dialog as PendingDialogChange.Show).ui
        assertEquals(PendingTransferStatus.SESSION_CHANGED, ui.status)
        assertEquals(500, ui.confirmedItems)
        assertNull(effect.message)
        val msg = GuestTransferPlan.pendingMessage(ui.status, 501, ui.confirmedItems, "a@b.com")
        assertTrue(msg.contains("500 dari 501"))
    }

    @Test
    fun bindTempCleanupFailure_isReportedSeparately() {
        val effect = GuestTransferUiPolicy.afterBind(
            GuestTransferBindResult.SaveFailed(record, TemporaryStoreProblem.IO, tempCleaned = false), uid, "a@b.com",
        )!!
        assertEquals(GuestTransferUiPolicy.MSG_TEMP_NOT_CLEANED, effect.message?.text)
        assertEquals(PendingTransferStatus.BIND_FAILED, (effect.dialog as PendingDialogChange.Show).ui.status)
    }

    @Test
    fun permanentSavingFailure_neverSaysTryLater() {
        val effect = GuestTransferUiPolicy.afterBind(
            GuestTransferBindResult.PermanentFailure(PermanentStoreProblem.KEY_LOST), uid, "a@b.com",
        )!!
        assertEquals(PendingTransferStatus.LOCAL_UNRECOVERABLE, (effect.dialog as PendingDialogChange.Show).ui.status)
        assertFalse(effect.message!!.text.contains("beberapa saat"))
    }

    @Test
    fun newStatusMessages_areHonest() {
        val bind = GuestTransferPlan.pendingMessage(PendingTransferStatus.BIND_FAILED, 3, 0, "a@b.com")
        assertTrue(bind.contains("belum ada yang ditulis"))
        val storage = GuestTransferPlan.pendingMessage(PendingTransferStatus.STORAGE_UNAVAILABLE, 0, 0, "a@b.com")
        assertTrue(storage.contains("Tidak ada yang dihapus"))
    }
}
