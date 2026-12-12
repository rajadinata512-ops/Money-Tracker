package com.example.moneytracker.domain

import com.example.moneytracker.data.local.AesGcmSnapshotCipher
import com.example.moneytracker.data.local.EncryptedFileTransferStore
import com.example.moneytracker.data.local.FlakyClearStore
import com.example.moneytracker.data.local.PermanentStoreProblem
import com.example.moneytracker.data.local.StoreSaveResult
import com.example.moneytracker.data.local.TemporaryStoreProblem
import com.example.moneytracker.data.local.TestKeys
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.data.repository.GuestReadException
import com.example.moneytracker.data.repository.GuestTransactionTransfer
import com.example.moneytracker.data.repository.GuestTransferBindResult
import com.example.moneytracker.data.repository.GuestTransferCleanupResult
import com.example.moneytracker.data.repository.GuestTransferDiscardResult
import com.example.moneytracker.data.repository.GuestTransferManager
import com.example.moneytracker.data.repository.GuestTransferOutcome
import com.example.moneytracker.data.repository.GuestTransferPrepareResult
import com.example.moneytracker.data.repository.GuestWriteResult
import com.example.moneytracker.data.repository.PendingTransferLookup
import com.example.moneytracker.utils.SimpleJson
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Instant

/**
 * Tahap 8: penyalinan transaksi tamu yang tahan aplikasi tertutup.
 * Penyimpanan SUNGGUHAN (file + AES-256-GCM, kunci perangkat lunak
 * [TestKeys] karena Android Keystore tidak ada di JVM) dan "Firestore" palsu
 * berupa peta ID -> transaksi + antrean tulisan yang belum terkirim.
 */
class GuestTransferManagerTest {

    private val guest = "guest-uid-1"
    private val target = "target-uid-A"
    private val other = "other-uid-B"
    private lateinit var dir: File
    private lateinit var file: File
    private lateinit var keys: TestKeys
    private lateinit var flaky: FlakyClearStore

    /** Firestore palsu: dokumen akun tujuan per ID + skenario hasil tiap pemanggilan write. */
    private class FakeFirestore : GuestTransactionTransfer {
        var guestData: List<TransactionModel> = emptyList()
        var readError: Exception? = null
        val targetDocs = LinkedHashMap<String, TransactionDraft>()

        /** Tulisan yang sudah masuk antrean lokal Firestore tetapi belum sampai server. */
        val offlineQueue = ArrayList<GuestTransferItem>()
        val writeScript = ArrayDeque<(GuestTransferSnapshot) -> GuestWriteResult>()
        var writeCalls = 0

        override suspend fun readGuestTransactions(guestUid: String): GuestTransferSnapshot {
            readError?.let { throw it }
            return GuestTransferPlan.prepare(guestUid, guestData)
        }

        // Adapter pengujian 103 test lama; produksi tidak memanggil API set lama.
        override suspend fun writeSafely(
            targetUid: String, record: PendingGuestTransfer,
            checkpoint: suspend (PendingGuestTransfer) -> StoreSaveResult,
        ): GuestWriteResult = writeToAccount(targetUid, record.snapshot)

        override suspend fun writeToAccount(targetUid: String, snapshot: GuestTransferSnapshot): GuestWriteResult {
            writeCalls++
            val step = writeScript.removeFirstOrNull() ?: { s: GuestTransferSnapshot ->
                s.items.forEach { targetDocs[it.id] = it.draft } // set() dengan ID lama
                GuestWriteResult.Confirmed
            }
            return step(snapshot)
        }

        /** Internet kembali: antrean terkirim (tidak peduli file lokal masih ada atau tidak). */
        fun goOnline() {
            offlineQueue.forEach { targetDocs[it.id] = it.draft }
            offlineQueue.clear()
        }
    }

    private lateinit var firestore: FakeFirestore

    private fun tx(id: String, title: String = "Belanja rahasia", amount: Long = 75_000) =
        TransactionModel(id, title, amount, Instant.parse("2026-12-10T03:04:05.123456789Z"), TransactionType.EXPENSE, "Makanan")

    /** ViewModel / aplikasi "dibuat ulang" = manager baru di atas file yang sama. */
    private fun newManager() = GuestTransferManager(flaky, firestore) { 1_000L }

    private fun tempBlocker() = File(dir, "pending.bin.tmp")

    /** Membuat penyimpanan berikutnya gagal (file sementara tidak bisa dibuat). */
    private fun breakWrites() {
        tempBlocker().mkdirs()
        File(tempBlocker(), "isi").writeText("x")
    }

    private fun fixWrites() {
        tempBlocker().deleteRecursively()
    }

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("guest-transfer").toFile()
        file = File(dir, "pending.bin")
        keys = TestKeys()
        flaky = FlakyClearStore(EncryptedFileTransferStore(file, AesGcmSnapshotCipher(keys)))
        firestore = FakeFirestore()
        firestore.guestData = listOf(tx("t1"), tx("t2", amount = 12_500), tx("t3"))
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private suspend fun prepareAndBind(manager: GuestTransferManager = newManager()): GuestTransferManager {
        assertTrue(manager.prepare(guest, "a@b.com", "A@B.com") is GuestTransferPrepareResult.Ready)
        assertTrue(manager.bindTarget(target, guest, "a@b.com") is GuestTransferBindResult.Bound)
        return manager
    }

    private fun found(lookup: PendingTransferLookup): PendingGuestTransfer =
        (lookup as? PendingTransferLookup.Found)?.record ?: throw AssertionError("harus Found, ternyata $lookup")

    // ---- Alur dasar (final fix) ------------------------------------------

    @Test
    fun snapshot_restoredAfterRecreation_withExactData() = runTest {
        val first = prepareAndBind()
        firestore.writeScript += { _ -> GuestWriteResult.NotConfirmed(0, 3) }
        assertTrue(first.resume(target) is GuestTransferOutcome.NotConfirmed)

        val restored = found(newManager().pendingFor(target, "a@b.com"))
        assertEquals(listOf("t1", "t2", "t3"), restored.snapshot.items.map { it.id })
        assertEquals(12_500L, restored.snapshot.items[1].draft.amount)
        assertEquals(Instant.parse("2026-12-10T03:04:05.123456789Z"), restored.snapshot.items[0].draft.date)
        assertEquals(target, restored.targetUid)
    }

    @Test
    fun confirmed_clearsStore() = runTest {
        val outcome = prepareAndBind().resume(target)
        assertEquals(GuestTransferOutcome.Completed("a@b.com", 3, 0, cleanedUp = true), outcome)
        assertFalse(file.exists())
        assertEquals(3, firestore.targetDocs.size)
    }

    @Test
    fun confirmed_butCleanupFails_isReportedHonestly() = runTest {
        val manager = prepareAndBind()
        flaky.failClear = true
        assertEquals(GuestTransferOutcome.Completed("a@b.com", 3, 0, cleanedUp = false), manager.resume(target))
        assertTrue(file.exists())
        // Dibuka lagi: ditawarkan lagi, menulis ulang ID yang sama (tanpa ganda), lalu bersih.
        flaky.failClear = false
        assertTrue(newManager().resume(target) is GuestTransferOutcome.Completed)
        assertEquals(3, firestore.targetDocs.size)
        assertFalse(file.exists())
    }

    @Test
    fun timeout_keepsStore() = runTest {
        val manager = prepareAndBind()
        firestore.writeScript += { _ -> GuestWriteResult.NotConfirmed(confirmedItems = 0, total = 3) }
        assertTrue(manager.resume(target) is GuestTransferOutcome.NotConfirmed)
        assertTrue(file.exists())
    }

    @Test
    fun firstBatchOk_secondFails_keepsWholeSnapshot() = runTest {
        firestore.guestData = (1..501).map { tx("id$it") }
        val manager = prepareAndBind()
        firestore.writeScript += { s ->
            s.items.take(500).forEach { firestore.targetDocs[it.id] = it.draft }
            GuestWriteResult.Failed(confirmedItems = 500, total = 501, permanent = false)
        }
        val outcome = manager.resume(target) as GuestTransferOutcome.Incomplete
        assertEquals(500, outcome.confirmedItems)
        assertEquals(501, outcome.record.count)
        assertTrue(file.exists())
        assertTrue(newManager().resume(target) is GuestTransferOutcome.Completed)
        assertEquals(501, firestore.targetDocs.size)
    }

    @Test
    fun batchConfirmed_sessionChanges_beforeNext_oneCountPreserved_andRetryAfterLogin() = runTest {
        firestore.guestData = (1..501).map { tx("id$it") }
        val manager = prepareAndBind()
        firestore.writeScript += { s ->
            s.items.take(500).forEach { firestore.targetDocs[it.id] = it.draft }
            GuestWriteResult.SessionChanged(confirmedItems = 500, total = 501)
        }
        val outcome = manager.resume(target) as GuestTransferOutcome.Incomplete
        assertTrue(outcome.sessionChanged)
        assertEquals(500, outcome.confirmedItems)
        assertEquals(501, outcome.record.count)
        assertTrue(file.exists())
        assertEquals(500, firestore.targetDocs.size)
        // Akun tujuan login ulang: file masih bound, retry memakai ID lama.
        assertTrue(newManager().pendingFor(target, null) is PendingTransferLookup.Found)
        assertTrue(newManager().resume(target) is GuestTransferOutcome.Completed)
        assertEquals(501, firestore.targetDocs.size)
    }

    @Test
    fun cancellationDuringTransfer_isNotConvertedIntoSuccessOrFailure() = runTest {
        val manager = prepareAndBind()
        firestore.writeScript += { _ -> throw kotlinx.coroutines.CancellationException("dibatalkan") }
        var thrown = false
        try {
            manager.resume(target)
        } catch (_: kotlinx.coroutines.CancellationException) {
            thrown = true
        }
        assertTrue(thrown)
        assertTrue(file.exists())
    }

    @Test
    fun postponeThenResumeLater() = runTest {
        prepareAndBind()
        firestore.writeScript += { _ -> GuestWriteResult.NotConfirmed(0, 3) }
        newManager().resume(target)
        val later = newManager()
        found(later.pendingFor(target, null))
        assertTrue(later.resume(target) is GuestTransferOutcome.Completed)
        assertEquals(PendingTransferLookup.None, later.pendingFor(target, null))
    }

    @Test
    fun loginFailed_stillGuest_clearsTemporaryData() = runTest {
        val manager = newManager()
        manager.prepare(guest, "a@b.com", "a@b.com")
        assertEquals(GuestTransferCleanupResult.Cleared, manager.cancelBeforeLogin(guest))
        assertFalse(file.exists())
    }

    @Test
    fun cancelBeforeLogin_doesNotClearAfterTargetKnown() = runTest {
        prepareAndBind()
        assertEquals(GuestTransferCleanupResult.NoAction, newManager().cancelBeforeLogin(guest))
        assertTrue(file.exists())
    }

    @Test
    fun appClosedRightAfterLogin_targetRecognisedByEmail() = runTest {
        newManager().prepare(guest, "A@B.com", " A@b.COM ") // UID tujuan belum tercatat
        assertEquals(PendingTransferLookup.None, newManager().pendingFor(other, "lain@x.com"))
        assertEquals(target, found(newManager().pendingFor(target, "a@b.com", emailVerified = true)).targetUid)
    }

    @Test
    fun appClosedBeforeLogin_guestStillLoggedIn_cleared() = runTest {
        newManager().prepare(guest, "a@b.com", "a@b.com")
        assertEquals(PendingTransferLookup.None, newManager().pendingFor(guest, null))
        assertFalse(file.exists())
    }

    @Test
    fun secondPrepareBlockedWhilePendingForAnotherAccount() = runTest {
        prepareAndBind()
        assertEquals(GuestTransferPrepareResult.Blocked("akun lain"), newManager().prepare("guest-uid-2", "c@d.com", "c@d.com"))
    }

    @Test
    fun sameGuest_cannotOverwriteUnboundTransferForDifferentEmail() = runTest {
        val manager = newManager()
        assertTrue(manager.prepare(guest, "akun A", "a@b.com") is GuestTransferPrepareResult.Ready)
        val oldBytes = file.readBytes()
        assertEquals(GuestTransferPrepareResult.Blocked("akun A"),
            manager.prepare(guest, "akun B", "b@b.com"))
        assertTrue(oldBytes.contentEquals(file.readBytes()))
        assertEquals(GuestTransferBindResult.NotForThisAccount,
            manager.bindTarget(target, guest, "b@b.com"))
        assertEquals(0, firestore.writeCalls)
    }

    @Test
    fun readFailure_doesNotSaveAnything() = runTest {
        firestore.readError = GuestReadException(permissionDenied = true)
        assertEquals(GuestTransferPrepareResult.ReadFailed(permissionDenied = true), newManager().prepare(guest, "a@b.com", "a@b.com"))
        assertFalse(file.exists())
    }

    @Test
    fun prepare_strayTmp_isBlockedWithoutOverwriting() = runTest {
        breakWrites()
        assertEquals(GuestTransferPrepareResult.ExistingUnidentified, newManager().prepare(guest, "a@b.com", "a@b.com"))
        assertFalse(file.exists())
        assertTrue(tempBlocker().exists())
    }

    @Test
    fun discard_byTarget_deletes() = runTest {
        prepareAndBind()
        assertEquals(GuestTransferDiscardResult.Discarded, newManager().discard(target))
        assertFalse(file.exists())
    }

    // ---- Final polish: audit #1–#18 ----------------------------------------

    // #1 file tidak ditemukan
    @Test
    fun a01_noFile_isNone_everywhere() = runTest {
        val manager = newManager()
        assertEquals(PendingTransferLookup.None, manager.pendingFor(target, "a@b.com"))
        assertEquals(GuestTransferOutcome.NothingPending, manager.resume(target))
        assertEquals(GuestTransferBindResult.NotForThisAccount, manager.bindTarget(target, guest, "a@b.com"))
        assertEquals(GuestTransferDiscardResult.NotAllowed, manager.discard(target))
    }

    // #2 IOException saat membaca: tidak dihapus, tidak disamarkan
    @Test
    fun a02_readIoError_isUnavailable_andNothingDeleted() = runTest {
        file.mkdirs()
        File(file, "isi").writeText("x")
        val manager = newManager()
        assertEquals(PendingTransferLookup.Unavailable(TemporaryStoreProblem.IO), manager.pendingFor(target, "a@b.com"))
        assertEquals(GuestTransferOutcome.StorageUnavailable(TemporaryStoreProblem.IO), manager.resume(target))
        assertEquals(GuestTransferDiscardResult.Unavailable(TemporaryStoreProblem.IO), manager.discard(target))
        assertTrue(File(file, "isi").exists())
        assertEquals(0, firestore.writeCalls)
    }

    // #3 Keystore gagal sementara: salinan tetap, pulih setelah normal
    @Test
    fun a03_keystoreTemporaryFailure_keepsTransfer() = runTest {
        prepareAndBind()
        keys.keystoreDown = true
        val manager = newManager()
        assertEquals(PendingTransferLookup.Unavailable(TemporaryStoreProblem.KEYSTORE), manager.pendingFor(target, "a@b.com"))
        assertEquals(GuestTransferOutcome.StorageUnavailable(TemporaryStoreProblem.KEYSTORE), manager.resume(target))
        assertTrue(file.exists())
        keys.keystoreDown = false
        assertTrue(manager.resume(target) is GuestTransferOutcome.Completed)
    }

    // #4 ciphertext rusak
    @Test
    fun a04_corruptCiphertext_isCorrupted_andDeleted() = runTest {
        prepareAndBind()
        val bytes = file.readBytes()
        bytes[20] = (bytes[20].toInt() xor 0xFF).toByte()
        file.writeBytes(bytes)
        assertEquals(
            PendingTransferLookup.Corrupted(PermanentStoreProblem.AUTHENTICATION_FAILED, deleted = false),
            newManager().pendingFor(target, "a@b.com"),
        )
        assertTrue(file.exists()) // tidak hapus sebelum persetujuan
        assertEquals(0, firestore.writeCalls)
    }

    // #5 kunci tidak dapat dipulihkan
    @Test
    fun a05_keyLost_isUnrecoverable() = runTest {
        prepareAndBind()
        keys.key = null
        assertEquals(
            GuestTransferOutcome.Unrecoverable(PermanentStoreProblem.KEY_LOST, deleted = false),
            newManager().resume(target),
        )
        assertTrue(file.exists()) // kunci boleh pulih jika data Keystore tersedia lagi
        assertEquals(0, firestore.writeCalls)
    }

    // #6 file lama tetap ada saat penyimpanan baru gagal
    @Test
    fun a06_newSaveFails_oldRecordKept() = runTest {
        newManager().prepare(guest, "lama@b.com", "lama@b.com") // sisa persiapan tamu ini
        breakWrites()
        assertEquals(
            GuestTransferPrepareResult.StorageFailed(TemporaryStoreProblem.IO, tempCleaned = false),
            newManager().prepare(guest, "label baru", "lama@b.com"),
        )
        fixWrites()
        assertEquals("lama@b.com", found(newManager().pendingFor(target, "lama@b.com", emailVerified = true)).targetLabel)
    }

    // #7 bindTarget gagal menyimpan: tidak ada tulisan, file lama tetap, bisa diulang
    @Test
    fun a07_bindSaveFails_noWrites_thenRetryBinds() = runTest {
        val manager = newManager()
        manager.prepare(guest, "a@b.com", "a@b.com")
        breakWrites()
        val bind = manager.bindTarget(target, guest, "a@b.com")
        assertTrue(bind is GuestTransferBindResult.SaveFailed)
        assertEquals(null, (bind as GuestTransferBindResult.SaveFailed).record.targetUid)
        assertEquals(0, firestore.writeCalls)
        assertTrue(file.exists())
        fixWrites()
        assertTrue(manager.bindTarget(target, guest, "a@b.com") is GuestTransferBindResult.Bound)
        assertTrue(manager.resume(target) is GuestTransferOutcome.Completed)
        assertEquals(1, firestore.writeCalls)
    }

    // #8 resume tidak berjalan jika UID tujuan belum tersimpan
    @Test
    fun a08_resumeWithoutStoredTarget_doesNotWrite() = runTest {
        val manager = newManager()
        manager.prepare(guest, "a@b.com", "a@b.com")
        assertEquals(GuestTransferOutcome.NothingPending, manager.resume(target))
        assertEquals(0, firestore.writeCalls)
        assertTrue(file.exists())
    }

    // #9 pendingFor melaporkan kegagalan penyimpanan, bukan null/None
    @Test
    fun a09_pendingFor_reportsStorageFailure() = runTest {
        prepareAndBind()
        keys.keystoreDown = true
        val lookup = newManager().pendingFor(target, "a@b.com")
        assertTrue(lookup is PendingTransferLookup.Unavailable)
        assertFalse(lookup == PendingTransferLookup.None)
    }

    // #10 prepare tidak menimpa salinan yang tidak bisa dibaca
    @Test
    fun a10_prepare_doesNotOverwriteUnreadableRecord() = runTest {
        prepareAndBind()
        val before = file.readBytes()
        keys.keystoreDown = true
        assertEquals(
            GuestTransferPrepareResult.ExistingUnreadable(TemporaryStoreProblem.KEYSTORE),
            newManager().prepare("guest-uid-2", "c@d.com", "c@d.com"),
        )
        assertTrue(before.contentEquals(file.readBytes()))
        keys.keystoreDown = false
        assertEquals(target, found(newManager().pendingFor(target, null)).targetUid)
    }

    // #11 clear gagal menghapus (lewat cancelBeforeLogin / pendingFor tamu): salinan tidak dianggap hilang
    @Test
    fun a11_clearFails_recordStillThere() = runTest {
        newManager().prepare(guest, "a@b.com", "a@b.com")
        flaky.failClear = true
        assertEquals(GuestTransferCleanupResult.DeleteFailed, newManager().cancelBeforeLogin(guest))
        assertTrue(file.exists())
        assertEquals(PendingTransferLookup.CleanupFailed, newManager().pendingFor(guest, null))
        flaky.failClear = false
        assertEquals(GuestTransferCleanupResult.Cleared, newManager().cancelBeforeLogin(guest))
        assertFalse(file.exists())
    }

    // #12 discard gagal menghapus
    @Test
    fun a12_discardDeleteFails_isReported() = runTest {
        prepareAndBind()
        flaky.failClear = true
        assertEquals(GuestTransferDiscardResult.DeleteFailed, newManager().discard(target))
        assertTrue(file.exists())
        flaky.failClear = false
        assertEquals(GuestTransferDiscardResult.Discarded, newManager().discard(target))
    }

    // #14 penyalinan tidak dapat diakses UID lain
    @Test
    fun a14_otherUid_cannotSeeUseBindOrDiscard() = runTest {
        prepareAndBind()
        val manager = newManager()
        assertEquals(PendingTransferLookup.None, manager.pendingFor(other, "b@x.com"))
        assertEquals(GuestTransferOutcome.NothingPending, manager.resume(other))
        assertEquals(GuestTransferBindResult.NotForThisAccount, manager.bindTarget(other, guest, "b@x.com"))
        assertEquals(GuestTransferDiscardResult.NotAllowed, manager.discard(other))
        assertTrue(file.exists())
        assertEquals(0, firestore.writeCalls)
    }

    @Test
    fun a14b_bind_refusesRecordOfAnotherGuest() = runTest {
        newManager().prepare(guest, "a@b.com", "a@b.com")
        assertEquals(GuestTransferBindResult.NotForThisAccount, newManager().bindTarget(target, "guest-lain", "a@b.com"))
        assertEquals(GuestTransferOutcome.NothingPending, newManager().resume(target))
    }

    @Test
    fun verifiedUidButDifferentAuthenticatedEmail_neverBoundOrCopied() = runTest {
        val manager = newManager()
        assertTrue(manager.prepare(guest, "a@b.com", "a@b.com") is GuestTransferPrepareResult.Ready)
        assertEquals(GuestTransferBindResult.NotForThisAccount,
            manager.bindTarget(target, guest, "other@b.com"))
        assertEquals(GuestTransferBindResult.NotForThisAccount,
            manager.bindTarget(target, guest, null))
        assertEquals(GuestTransferOutcome.NothingPending, manager.resume(target))
        assertTrue(file.exists())
        assertEquals(0, firestore.writeCalls)
        assertTrue(manager.bindTarget(target, guest, "a@b.com") is GuestTransferBindResult.Bound)
    }

    // #15 tulisan yang sudah diantrekan Firestore TIDAK batal karena file lokal dibuang
    @Test
    fun a15_discardDoesNotCancelQueuedFirestoreWrites() = runTest {
        val manager = prepareAndBind()
        firestore.writeScript += { s ->
            firestore.offlineQueue += s.items // batch pertama masuk antrean, lalu batas waktu habis
            GuestWriteResult.NotConfirmed(0, s.items.size)
        }
        assertTrue(manager.resume(target) is GuestTransferOutcome.NotConfirmed)
        assertEquals(GuestTransferDiscardResult.Discarded, manager.discard(target))
        assertEquals(1, firestore.writeCalls) // discard tidak memanggil Firestore sama sekali
        firestore.goOnline()
        assertEquals(setOf("t1", "t2", "t3"), firestore.targetDocs.keys) // tetap tersinkron
        val warning = GuestTransferPlan.discardWarning(3, "a@b.com")
        assertTrue(warning.contains("tidak membatalkan penulisan yang sebelumnya sudah masuk antrean Firestore"))
        assertTrue(warning.contains("masih mungkin tersinkronisasi"))
    }

    // #16 Google tanpa email dilarang SEBELUM menulis snapshot/login.
    @Test
    fun a16_googleWithoutEmail_preparationDenied_andNoFileCreated() = runTest {
        val manager = newManager()
        assertEquals(
            GuestTransferPrepareResult.IdentityUnverifiable,
            manager.prepare(guest, "akun Google tersebut", null),
        )
        assertFalse(file.exists())
        assertEquals(0, firestore.writeCalls)
    }

    @Test
    fun legacyGoogleWithoutEmail_neverBoundOrExposed_toWrongUid() = runTest {
        val legacy = PendingGuestTransfer(
            guestUid = guest, targetUid = null, targetLabel = "akun Google tersebut",
            targetEmail = null, createdAtMillis = 1L,
            snapshot = GuestTransferPlan.prepare(guest, firestore.guestData),
        )
        assertEquals(StoreSaveResult.Saved, flaky.save(legacy)) // data dari aplikasi versi lama
        val manager = newManager()
        assertEquals(PendingTransferLookup.UnidentifiedLocal, manager.pendingFor(target, null))
        assertEquals(PendingTransferLookup.UnidentifiedLocal, manager.pendingFor(other, "x@gmail.com"))
        assertEquals(GuestTransferBindResult.IdentityUnverifiable, manager.bindTarget(target, guest, "a@b.com"))
        assertEquals(GuestTransferOutcome.NothingPending, manager.resume(target))
        assertEquals(GuestTransferDiscardResult.NotAllowed, manager.discard(other))
        assertEquals(0, firestore.writeCalls)
        assertEquals(GuestTransferPrepareResult.ExistingUnidentified,
            manager.prepare(guest, "a@b.com", "a@b.com"))
        assertTrue(file.exists())
        // Setelah peringatan eksplisit di UI: hanya file lokal dibersihkan.
        assertEquals(GuestTransferDiscardResult.Discarded, manager.discardUnidentifiedLocal(target))
        assertFalse(file.exists())
        assertEquals(0, firestore.writeCalls)
        assertTrue(manager.prepare(guest, "a@b.com", "a@b.com") is GuestTransferPrepareResult.Ready)
    }

    @Test
    fun legacyGoogleWithoutEmail_notAutomaticallyClearedEvenForGuest() = runTest {
        val legacy = PendingGuestTransfer(
            guestUid = guest, targetUid = null, targetLabel = "akun Google tersebut",
            targetEmail = null, createdAtMillis = 1L,
            snapshot = GuestTransferPlan.prepare(guest, firestore.guestData),
        )
        flaky.save(legacy)
        assertEquals(PendingTransferLookup.UnidentifiedLocal, newManager().pendingFor(guest, null))
        assertEquals(GuestTransferCleanupResult.NoAction, newManager().cancelBeforeLogin(guest))
        assertTrue(file.exists())
        assertEquals(0, firestore.writeCalls)
    }

    @Test
    fun legacyDeleteFails_stillBlocked_retrySafely() = runTest {
        val legacy = PendingGuestTransfer(
            guestUid = guest, targetUid = null, targetLabel = "akun Google tersebut",
            targetEmail = null, createdAtMillis = 1L,
            snapshot = GuestTransferPlan.prepare(guest, firestore.guestData),
        )
        flaky.save(legacy)
        flaky.failClear = true
        assertEquals(GuestTransferDiscardResult.DeleteFailed, newManager().discardUnidentifiedLocal(target))
        assertTrue(file.exists())
        assertEquals(PendingTransferLookup.UnidentifiedLocal, newManager().pendingFor(other, null))
        flaky.failClear = false
        assertEquals(GuestTransferDiscardResult.Discarded, newManager().discardUnidentifiedLocal(target))
        assertFalse(file.exists())
    }

    @Test
    fun temporaryKeystoreError_neverDeletesOrDiscardsOrphan() = runTest {
        prepareAndBind()
        keys.keystoreDown = true
        assertEquals(
            GuestTransferDiscardResult.Unavailable(TemporaryStoreProblem.KEYSTORE),
            newManager().discardUnidentifiedLocal(other),
        )
        assertTrue(file.exists())
    }

    @Test
    fun knownUidMismatch_cannotDiscardWithGenericCleanup() = runTest {
        prepareAndBind()
        assertEquals(GuestTransferDiscardResult.NotAllowed, newManager().discardUnidentifiedLocal(other))
        assertEquals(GuestTransferDiscardResult.NotAllowed, newManager().discard(other))
        assertTrue(file.exists())
    }

    // #17 retry tidak membuat transaksi ganda
    @Test
    fun a17_retry_isIdempotent() = runTest {
        val manager = prepareAndBind()
        firestore.writeScript += { s ->
            s.items.forEach { firestore.targetDocs[it.id] = it.draft } // tertulis, konfirmasi tidak datang
            GuestWriteResult.NotConfirmed(0, s.items.size)
        }
        manager.resume(target)
        manager.resume(target)
        assertEquals(setOf("t1", "t2", "t3"), firestore.targetDocs.keys)
        assertEquals(2, firestore.writeCalls)
    }

    // #18 sebagian batch terkonfirmasi, sisanya belum
    @Test
    fun a18_someBatchesConfirmed_restNot_reportedExactly() = runTest {
        firestore.guestData = (1..1001).map { tx("id$it") }
        val manager = prepareAndBind()
        firestore.writeScript += { s ->
            s.items.take(500).forEach { firestore.targetDocs[it.id] = it.draft } // batch 1 terkonfirmasi
            firestore.offlineQueue += s.items.subList(500, 1000) // batch 2 diantrekan, lewat batas waktu
            GuestWriteResult.NotConfirmed(confirmedItems = 500, total = 1001) // batch 3 tidak dikirim
        }
        val outcome = manager.resume(target) as GuestTransferOutcome.NotConfirmed
        assertEquals(500, outcome.confirmedItems)
        assertEquals(1001, outcome.record.count)
        val text = GuestTransferPlan.pendingMessage(PendingTransferStatus.NOT_CONFIRMED, 1001, 500, "a@b.com")
        assertTrue(text.contains("500 dari 1001"))
        assertFalse(text.contains("gagal"))
        firestore.goOnline()
        assertTrue(newManager().resume(target) is GuestTransferOutcome.Completed)
        assertEquals(1001, firestore.targetDocs.size) // tanpa ganda
    }

    // ---- Kebijakan Firestore & codec ---------------------------------------

    @Test
    fun failurePolicy_networkUsesCache_permissionDoesNot() {
        assertTrue(FirestoreFailurePolicy.isTransient("UNAVAILABLE"))
        assertTrue(FirestoreFailurePolicy.isTransient("DEADLINE_EXCEEDED"))
        assertTrue(FirestoreFailurePolicy.isTransient(null, isIoError = true))
        assertFalse(FirestoreFailurePolicy.isTransient("PERMISSION_DENIED"))
        assertFalse(FirestoreFailurePolicy.isTransient("UNAUTHENTICATED"))
        assertFalse(FirestoreFailurePolicy.isTransient("INVALID_ARGUMENT"))
        assertFalse(FirestoreFailurePolicy.isTransient(null))
        assertTrue(FirestoreFailurePolicy.isPermissionProblem("PERMISSION_DENIED"))
        assertTrue(FirestoreFailurePolicy.isPermissionProblem("UNAUTHENTICATED"))
        assertFalse(FirestoreFailurePolicy.isPermissionProblem("UNAVAILABLE"))
    }

    @Test
    fun codec_roundTrip_andRejectsGarbage() {
        val record = PendingGuestTransfer(
            guest, target, "a@b.com", "a@b.com", 42L,
            GuestTransferPlan.prepare(guest, listOf(tx("t1", title = "Kopi \"enak\" baru")), unreadableCount = 2),
        )
        assertEquals(record, GuestTransferCodec.decode(GuestTransferCodec.encode(record)))
        try {
            GuestTransferCodec.decode("bukan json".toByteArray())
            throw AssertionError("seharusnya gagal")
        } catch (e: IllegalArgumentException) {
            // benar
        }
        assertEquals("""{"a":[1,true,null,"x\"y"]}""", SimpleJson.stringify(mapOf("a" to listOf(1L, true, null, "x\"y"))))
    }
    @Test
    fun recoveryUnverifiedEmail_neverBindsOrCopies() = runTest {
        val m = newManager()
        assertTrue(m.prepare(guest, "a@b.com", "a@b.com") is GuestTransferPrepareResult.Ready)
        assertEquals(PendingTransferLookup.IdentityUnverified, m.pendingFor(target, "a@b.com", emailVerified = false))
        assertEquals(GuestTransferOutcome.NothingPending, m.resume(target))
        assertEquals(0, firestore.writeCalls)
        assertTrue(file.exists())
    }

    @Test
    fun recoveryVerifiedEmail_bindsAfterProcessDeath() = runTest {
        newManager().prepare(guest, "a@b.com", "a@b.com")
        val m = newManager()
        assertEquals(target, found(m.pendingFor(target, "a@b.com", emailVerified = true)).targetUid)
        assertTrue(m.resume(target) is GuestTransferOutcome.Completed)
    }

    @Test
    fun recoveryDifferentUidAndEmail_isNotExposed() = runTest {
        newManager().prepare(guest, "a@b.com", "a@b.com")
        assertEquals(PendingTransferLookup.None, newManager().pendingFor(other, "other@b.com", emailVerified = true))
        assertEquals(GuestTransferOutcome.NothingPending, newManager().resume(other))
        assertEquals(0, firestore.writeCalls)
        assertTrue(file.exists())
    }

    @Test
    fun confirmedUidAlwaysTakesPrecedence_overEmailChange() = runTest {
        prepareAndBind()
        assertEquals(target, found(newManager().pendingFor(target, null, false)).targetUid)
        assertEquals(PendingTransferLookup.None, newManager().pendingFor(other, "a@b.com", true))
    }

    @Test
    fun codecLegacyVersion1_loadsWithEmptyProgress() = runTest {
        val record = PendingGuestTransfer(
            guest, null, "a@b.com", "a@b.com", 7L,
            GuestTransferPlan.prepare(guest, firestore.guestData),
        )
        val json = String(GuestTransferCodec.encode(record), Charsets.UTF_8)
            .replace("\"v\":2", "\"v\":1")
        val old = GuestTransferCodec.decode(json.toByteArray(Charsets.UTF_8))
        assertEquals(record, old)
        assertEquals(emptySet<String>(), old.progress.attemptedIds)
    }


}
