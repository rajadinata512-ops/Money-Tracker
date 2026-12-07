package com.example.moneytracker.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionSnapshot
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.data.repository.SessionSource
import com.example.moneytracker.data.repository.TransactionStore
import com.example.moneytracker.data.repository.WriteStatus
import com.example.moneytracker.domain.FinancialSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * Menguji TransactionViewModel memakai sesi & repository PALSU (tanpa Firebase):
 * isolasi antar-sesi (termasuk keluar lalu masuk lagi ke UID yang sama),
 * retry tanpa duplikat, pelacakan penulisan sampai hasil server, status
 * pending untuk dialog keluar, dan pembersihan listener.
 *
 * Hasil server dimodelkan dengan [CompletableDeferred] yang diselesaikan oleh
 * test. "Menunggu server" (lewat batas waktu) dibuat dengan batas waktu 0 ms
 * sehingga test tidak bergantung pada jam.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionViewModelTest {

    // ---------------------------------------------------------------- fakes

    private class FakeSession(initial: SessionUser?) : SessionSource {
        override val session = MutableStateFlow(initial)
    }

    private class FakeStore : TransactionStore {
        private val streams = mutableMapOf<String, MutableSharedFlow<TransactionSnapshot>>()
        val activeListeners = mutableMapOf<String, Int>()
        val observeCalls = mutableListOf<String>()
        var failNextObserve: Exception? = null
        val addCalls = mutableListOf<String>()
        val deleteCalls = mutableListOf<Pair<String, String>>()

        /** Hasil server untuk tiap penulisan; default: langsung dikonfirmasi. */
        var addResult: (uid: String, id: String) -> Deferred<Unit> = { _, _ -> CompletableDeferred(Unit) }
        var deleteResult: (uid: String, id: String) -> Deferred<Unit> = { _, _ -> CompletableDeferred(Unit) }
        var waitResult = true

        /** Dijalankan selama waitForPendingWrites (meniru server memproses antrean). */
        var duringWait: () -> Unit = {}
        private var idCounter = 0

        fun stream(uid: String) = streams.getOrPut(uid) { MutableSharedFlow(replay = 1) }

        override fun observeTransactions(uid: String): Flow<TransactionSnapshot> = flow {
            observeCalls += uid
            failNextObserve?.let {
                failNextObserve = null
                throw it
            }
            activeListeners[uid] = (activeListeners[uid] ?: 0) + 1
            try {
                emitAll(stream(uid))
            } finally {
                activeListeners[uid] = activeListeners.getValue(uid) - 1
            }
        }

        override fun newTransactionId(uid: String): String = "id-${++idCounter}"

        override fun submitAdd(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*> {
            addCalls += transactionId
            return addResult(uid, transactionId)
        }

        override fun submitUpdate(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*> =
            CompletableDeferred(Unit)

        override fun submitDelete(uid: String, transactionId: String): Deferred<*> {
            deleteCalls += uid to transactionId
            return deleteResult(uid, transactionId)
        }

        override suspend fun waitForPendingWrites(timeoutMs: Long): Boolean {
            duringWait()
            return waitResult
        }
    }

    // -------------------------------------------------------------- helpers

    private val createdViewModels = mutableListOf<TransactionViewModel>()

    private fun newViewModel(session: SessionSource, store: TransactionStore, writeTimeoutMs: Long = 10_000L) =
        TransactionViewModel(session, store, ZoneOffset.UTC, writeTimeoutMs).also { createdViewModels += it }

    private fun user(uid: String, anonymous: Boolean = false, sessionId: Long = 1) = SessionUser(
        uid = uid,
        email = if (anonymous) null else "$uid@contoh.com",
        isAnonymous = anonymous,
        sessionId = sessionId,
    )

    private fun key(uid: String, sessionId: Long = 1) = SessionKey(uid, sessionId)

    private fun tx(id: String, amount: Long, type: TransactionType, pending: Boolean = false) =
        TransactionModel(id, "t$id", amount, Instant.parse("2026-12-07T03:00:00Z"), type, "Lainnya", pending)

    private fun snapshot(uid: String, vararg items: TransactionModel) = TransactionSnapshot(
        uid = uid,
        items = items.toList(),
        skipped = emptyList(),
        isFromCache = false,
        hasPendingWrites = items.any { it.hasPendingWrites },
    )

    private fun rejected(): Deferred<Unit> = CompletableDeferred<Unit>().apply { completeExceptionally(IllegalStateException("ditolak")) }

    private val draft = TransactionDraft("[UJI] x", 150_000, Instant.parse("2026-12-07T03:00:00Z"), TransactionType.INCOME, "Gaji")

    /** Mengumpulkan pesan seperti UI (penyaringan sesi terjadi saat diambil). */
    private fun TestScope.messagesOf(viewModel: TransactionViewModel): MutableList<TransactionMessage> {
        val list = mutableListOf<TransactionMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.messages.collect { list += it } }
        return list
    }

    private fun TransactionViewModel.ready() = listState.value as TransactionListState.Ready

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        // Pembersihan: menghentikan semua coroutine & listener ViewModel uji
        // (sama dengan yang terjadi saat ViewModel dibersihkan Android).
        createdViewModels.forEach { it.viewModelScope.cancel() }
        createdViewModels.clear()
        Dispatchers.resetMain()
    }

    // ---------------------------------------------------- pergantian sesi

    @Test
    fun uidChange_neverShowsOldAccountDataOrSummary_andStopsOldListener() = runTest {
        val session = FakeSession(user("A"))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        store.stream("A").tryEmit(snapshot("A", tx("1", 10_000, TransactionType.INCOME)))
        assertEquals(10_000L, vm.ready().summary.totalIncome)

        session.session.value = user("B")

        assertEquals(TransactionListState.Loading(key("B")), vm.listState.value)
        assertEquals(0, store.activeListeners["A"])
        assertEquals(1, store.activeListeners["B"])
    }

    @Test
    fun logout_clearsStateAndListener() = runTest {
        val session = FakeSession(user("A"))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        store.stream("A").tryEmit(snapshot("A", tx("1", 10_000, TransactionType.INCOME)))

        session.session.value = null

        assertEquals(TransactionListState.NoUser, vm.listState.value)
        assertEquals(0, store.activeListeners["A"])
    }

    @Test
    fun snapshotFromOldSession_isIgnored() = runTest {
        val session = FakeSession(user("A"))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        session.session.value = user("B")

        store.stream("A").tryEmit(snapshot("A", tx("1", 10_000, TransactionType.INCOME)))

        assertEquals(TransactionListState.Loading(key("B")), vm.listState.value)
    }

    @Test
    fun visibleFor_neverReturnsOtherSessionsState() {
        val readyA1 = TransactionListState.Ready(
            owner = key("A", 1),
            items = emptyList(),
            skipped = emptyList(),
            isFromCache = false,
            hasPendingWrites = false,
            summary = FinancialSummary.EMPTY,
            monthlyGroups = emptyList(),
        )
        assertEquals(TransactionListState.Loading(key("B")), TransactionListState.visibleFor(readyA1, key("B")))
        // UID sama, sesi berbeda (keluar lalu masuk lagi): tetap tidak ditampilkan.
        assertEquals(TransactionListState.Loading(key("A", 2)), TransactionListState.visibleFor(readyA1, key("A", 2)))
        assertEquals(TransactionListState.NoUser, TransactionListState.visibleFor(readyA1, null))
        assertEquals(readyA1, TransactionListState.visibleFor(readyA1, key("A", 1)))
    }

    @Test
    fun accountLinking_sameSession_keepsListenerAndData() = runTest {
        val session = FakeSession(user("A", anonymous = true))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        store.stream("A").tryEmit(snapshot("A", tx("1", 10_000, TransactionType.INCOME)))

        // Tamu -> akun permanen: UID dan nomor sesi tetap (bukan logout).
        session.session.value = user("A", anonymous = false)

        assertEquals(listOf("A"), store.observeCalls)
        assertTrue(vm.listState.value is TransactionListState.Ready)
    }

    @Test
    fun staleCallbackFromOldAccount_isRejected() = runTest {
        val session = FakeSession(user("A"))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        session.session.value = user("B")
        val messages = messagesOf(vm)

        vm.addTransaction(key("A"), draft)
        vm.deleteTransactions(key("A"), listOf("x", "y"))

        assertTrue(store.addCalls.isEmpty())
        assertTrue(store.deleteCalls.isEmpty())
        assertTrue(messages.all { it.message.text == TransactionViewModel.MSG_STALE_ACTION })
    }

    // ------------------------- audit akhir no. 1: keluar-masuk ke UID yang SAMA

    @Test
    fun reloginSameUid_staleCallbackFromOldSession_isRejected() = runTest {
        val session = FakeSession(user("A", sessionId = 1))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        session.session.value = null
        session.session.value = user("A", sessionId = 2)
        val messages = messagesOf(vm)

        // Tombol dari tampilan sesi 1 ditekan setelah masuk lagi (sesi 2).
        vm.addTransaction(key("A", 1), draft)
        vm.deleteTransaction(key("A", 1), "x")

        assertTrue(store.addCalls.isEmpty())
        assertTrue(store.deleteCalls.isEmpty())
        assertEquals(2, messages.size)
        assertTrue(messages.all { it.message.text == TransactionViewModel.MSG_STALE_ACTION })
    }

    @Test
    fun reloginSameUid_detectedEvenIfLogoutValueWasMissed() = runTest {
        val session = FakeSession(user("A", sessionId = 1))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        store.stream("A").tryEmit(snapshot("A", tx("1", 10_000, TransactionType.INCOME)))

        // StateFlow hanya menyimpan nilai terakhir: nilai null di antaranya bisa terlewat.
        session.session.value = user("A", sessionId = 2)

        assertEquals(listOf("A", "A"), store.observeCalls)
        assertEquals(key("A", 2), vm.listState.value.owner)
    }

    @Test
    fun reloginSameUid_queuedMessageOfOldSession_isNotShown() = runTest {
        val session = FakeSession(user("A", sessionId = 1))
        val vm = newViewModel(session, FakeStore())

        // Pesan sukses sesi 1 masuk antrean, UI belum mengambilnya.
        vm.addTransaction(key("A", 1), draft)
        session.session.value = null
        session.session.value = user("A", sessionId = 2)
        val messages = messagesOf(vm)

        assertTrue(messages.isEmpty())
    }

    @Test
    fun reloginSameUid_oldWriteCannotClearNewWriteLoading() = runTest {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val results = ArrayDeque(listOf(first, second))
        val store = FakeStore().apply { addResult = { _, _ -> results.removeFirst() } }
        val session = FakeSession(user("A", sessionId = 1))
        val vm = newViewModel(session, store)

        vm.addTransaction(key("A", 1), draft)
        session.session.value = null
        session.session.value = user("A", sessionId = 2)
        vm.addTransaction(key("A", 2), draft)
        assertTrue(vm.isSaving.value)

        first.complete(Unit)
        assertTrue("status menyimpan operasi baru tidak boleh hilang", vm.isSaving.value)

        second.complete(Unit)
        assertFalse(vm.isSaving.value)
    }

    @Test
    fun queuedMessageOfOldAccount_isNotShownToNewAccount() = runTest {
        val session = FakeSession(user("A"))
        val vm = newViewModel(session, FakeStore())

        vm.addTransaction(key("A"), draft)
        session.session.value = user("B", sessionId = 2)
        val messages = messagesOf(vm)

        assertTrue(messages.isEmpty())
    }

    @Test
    fun messageFilter_rules() {
        val a1 = key("A", 1)
        val a2 = key("A", 2)
        val fromSession1 = TransactionMessage("A", 1, UiMessage("x", MessageKind.INFO))
        val serverVerdictForA = TransactionMessage("A", null, UiMessage("ditolak", MessageKind.ERROR))
        assertTrue(TransactionViewModel.isForSession(fromSession1, a1))
        assertFalse(TransactionViewModel.isForSession(fromSession1, a2))
        // Hasil akhir server atas data akun A: tetap untuk akun A, tidak untuk B.
        assertTrue(TransactionViewModel.isForSession(serverVerdictForA, a2))
        assertFalse(TransactionViewModel.isForSession(serverVerdictForA, key("B", 3)))
    }

    // ----------------------------------------------------------- penulisan

    @Test
    fun retryAdd_reusesSameId_noDuplicate_butNewActionGetsNewId() = runTest {
        val store = FakeStore()
        var rejectFirst = true
        store.addResult = { _, _ ->
            if (rejectFirst) {
                rejectFirst = false
                rejected()
            } else {
                CompletableDeferred(Unit)
            }
        }
        val vm = newViewModel(FakeSession(user("A")), store)

        vm.addTransaction(key("A"), draft)
        assertTrue(vm.canRetryLastAdd.value)
        vm.retryLastAdd(key("A"))

        assertEquals(listOf("id-1", "id-1"), store.addCalls)
        assertFalse(vm.canRetryLastAdd.value)

        vm.addTransaction(key("A"), draft)
        assertEquals("id-2", store.addCalls.last())
    }

    @Test
    fun pendingWrite_isInfo_notFinalSuccess() = runTest {
        val store = FakeStore().apply { addResult = { _, _ -> CompletableDeferred() } }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        val messages = messagesOf(vm)

        vm.addTransaction(key("A"), draft)

        assertEquals(listOf(UiMessage(TransactionViewModel.MSG_PENDING, MessageKind.INFO)), messages.map { it.message })
    }

    @Test
    fun pendingAddOrUpdate_isCountedFromSnapshotMetadata() = runTest {
        val store = FakeStore()
        val vm = newViewModel(FakeSession(user("A")), store)
        store.stream("A").tryEmit(snapshot("A", tx("1", 5_000, TransactionType.EXPENSE, pending = true)))
        assertEquals(PendingWriteStatus(1, isCertain = true), vm.pendingWrites.value)

        store.stream("A").tryEmit(snapshot("A", tx("1", 5_000, TransactionType.EXPENSE, pending = false)))
        assertEquals(PendingWriteStatus.NONE, vm.pendingWrites.value)
    }

    @Test
    fun lateServerRejection_isShownOnlyToItsAccount() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply { deleteResult = { _, _ -> serverResult } }
        val session = FakeSession(user("A"))
        val vm = newViewModel(session, store, writeTimeoutMs = 0)
        vm.deleteTransaction(key("A"), "d1")
        session.session.value = user("B", sessionId = 2)
        val messages = messagesOf(vm)

        serverResult.completeExceptionally(IllegalStateException("ditolak"))

        assertTrue("akun B tidak boleh melihat penolakan milik A", messages.isEmpty())
    }

    @Test
    fun lateServerRejection_reachesSameAccountAfterRelogin() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply { deleteResult = { _, _ -> serverResult } }
        val session = FakeSession(user("A", sessionId = 1))
        val vm = newViewModel(session, store, writeTimeoutMs = 0)
        vm.deleteTransaction(key("A", 1), "d1")
        session.session.value = null
        session.session.value = user("A", sessionId = 2)
        val messages = messagesOf(vm)

        // Firestore baru mengirim penulisan A saat A masuk lagi; hasilnya menyangkut data A.
        serverResult.completeExceptionally(IllegalStateException("ditolak"))

        assertEquals(MessageKind.ERROR, messages.single().message.kind)
        assertTrue(messages.single().message.text.contains("ditolak"))
    }

    @Test
    fun cancelledWaitOfOldAccount_isNotShown_loadingReleased_butWriteStillTracked() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply { addResult = { _, _ -> serverResult } }
        val session = FakeSession(user("A"))
        val vm = newViewModel(session, store)
        val messages = messagesOf(vm)

        vm.addTransaction(key("A"), draft)
        assertTrue(vm.isSaving.value)

        session.session.value = null
        assertFalse(vm.isSaving.value)

        // Membatalkan PENUNGGUAN tidak membatalkan penulisan: setelah A masuk lagi
        // (data belum termuat), penulisan itu masih dihitung.
        session.session.value = user("A", sessionId = 2)
        assertEquals(PendingWriteStatus(1, isCertain = false, isLoaded = false), vm.pendingWrites.value)

        serverResult.complete(Unit)
        assertEquals(PendingWriteStatus(0, isCertain = false, isLoaded = false), vm.pendingWrites.value)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun writeWithoutSession_isRejected() = runTest {
        val store = FakeStore()
        val vm = newViewModel(FakeSession(null), store)
        val messages = messagesOf(vm)

        vm.addTransaction(key("A"), draft)

        assertTrue(store.addCalls.isEmpty())
        assertEquals(MessageKind.ERROR, messages.single().message.kind)
    }

    @Test
    fun deleteMany_reportsPartialResult() = runTest {
        val store = FakeStore().apply {
            deleteResult = { _, id -> if (id == "b") rejected() else CompletableDeferred(Unit) }
        }
        val vm = newViewModel(FakeSession(user("A")), store)
        val messages = messagesOf(vm)

        vm.deleteTransactions(key("A"), listOf("a", "b", "c"))

        val message = messages.single().message
        assertEquals(MessageKind.ERROR, message.kind)
        assertTrue(message.text.contains("2 dihapus"))
        assertTrue(message.text.contains("1 gagal"))
    }

    @Test
    fun deleteManyMessage_variants() {
        assertEquals(UiMessage("3 transaksi dihapus.", MessageKind.SUCCESS), TransactionViewModel.deleteManyMessage(3, 3, 0, 0))
        assertEquals(MessageKind.INFO, TransactionViewModel.deleteManyMessage(3, 2, 1, 0).kind)
        val stopped = TransactionViewModel.deleteManyMessage(3, 1, 0, 0)
        assertEquals(MessageKind.ERROR, stopped.kind)
        assertTrue(stopped.text.contains("2 tidak diproses"))
    }

    // --------------------- audit akhir no. 3: pelacakan pending delete tanpa race

    @Test
    fun pendingDelete_trackedUntilServerConfirms() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply { deleteResult = { _, _ -> serverResult } }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        store.stream("A").tryEmit(snapshot("A"))

        vm.deleteTransaction(key("A"), "d1")
        assertEquals(setOf("d1"), vm.ready().pendingDeleteIds)
        assertEquals(PendingWriteStatus(1, isCertain = true), vm.pendingWrites.value)

        serverResult.complete(Unit)
        assertEquals(emptySet<String>(), vm.ready().pendingDeleteIds)
        assertEquals(PendingWriteStatus.NONE, vm.pendingWrites.value)
    }

    @Test
    fun resultArrivingBeforeCallerResumes_leavesNothingBehind() = runTest {
        // Hasil server SUDAH ada saat penulisan diserahkan, tetapi pemanggil
        // berhenti menunggu (batas waktu 0): urutan terburuk dari race lama.
        val store = FakeStore().apply { deleteResult = { _, _ -> CompletableDeferred(Unit) } }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        store.stream("A").tryEmit(snapshot("A"))

        vm.deleteTransaction(key("A"), "d1")

        assertEquals(emptySet<String>(), vm.ready().pendingDeleteIds)
        assertEquals(PendingWriteStatus.NONE, vm.pendingWrites.value)
    }

    @Test
    fun rejectedPendingDelete_clearsPending_andReportsError() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply { deleteResult = { _, _ -> serverResult } }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        store.stream("A").tryEmit(snapshot("A"))
        val messages = messagesOf(vm)

        vm.deleteTransaction(key("A"), "d1")
        serverResult.completeExceptionally(IllegalStateException("ditolak"))

        assertEquals(emptySet<String>(), vm.ready().pendingDeleteIds)
        assertEquals(MessageKind.ERROR, messages.last().message.kind)
        assertTrue(messages.last().message.text.contains("menghapus"))
    }

    @Test
    fun twoDeletesOfSameId_areTrackedSeparately() = runTest {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val results = ArrayDeque(listOf(first, second))
        val store = FakeStore().apply { deleteResult = { _, _ -> results.removeFirst() } }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        store.stream("A").tryEmit(snapshot("A"))

        vm.deleteTransaction(key("A"), "d1")
        vm.deleteTransaction(key("A"), "d1")
        first.complete(Unit)

        assertEquals("operasi kedua masih menunggu", setOf("d1"), vm.ready().pendingDeleteIds)
        second.complete(Unit)
        assertEquals(emptySet<String>(), vm.ready().pendingDeleteIds)
    }

    // ------------------- audit akhir no. 2: status pending sebelum keluar

    @Test
    fun pendingStatus_isUncertain_whileDataNotLoaded() = runTest {
        val vm = newViewModel(FakeSession(user("A")), FakeStore())

        // Loading: belum ada snapshot, jadi tidak boleh dianggap "tidak ada pending".
        assertEquals(PendingWriteStatus(0, isCertain = false, isLoaded = false), vm.pendingWrites.value)
        assertTrue(vm.pendingWrites.value.needsWarning)
    }

    @Test
    fun pendingStatus_countsTrackedWrites_evenWhenListenerFailed() = runTest {
        val store = FakeStore().apply {
            failNextObserve = IllegalStateException("putus")
            addResult = { _, _ -> CompletableDeferred() }
        }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        assertTrue(vm.listState.value is TransactionListState.Error)

        vm.addTransaction(key("A"), draft)

        assertEquals(PendingWriteStatus(1, isCertain = false, isLoaded = false), vm.pendingWrites.value)
    }

    @Test
    fun syncPendingWrites_processedButRejected_isNotReportedAsSuccess() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply {
            addResult = { _, _ -> serverResult }
            waitResult = true
            // Server memproses antrean dan MENOLAK penulisan; waitForPendingWrites tetap "selesai".
            duringWait = { serverResult.completeExceptionally(IllegalStateException("ditolak")) }
        }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        val messages = messagesOf(vm)
        vm.addTransaction(key("A"), draft)

        vm.syncPendingWrites()

        val last = messages.last().message
        assertEquals(MessageKind.ERROR, last.kind)
        assertTrue(last.text.contains("1 ditolak"))
        assertFalse(vm.isSyncingPending.value)
    }

    @Test
    fun syncPendingWrites_allConfirmed_isSuccess() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply {
            addResult = { _, _ -> serverResult }
            duringWait = { serverResult.complete(Unit) }
        }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)
        val messages = messagesOf(vm)
        vm.addTransaction(key("A"), draft)

        vm.syncPendingWrites()

        assertEquals(UiMessage(TransactionViewModel.MSG_SYNC_DONE, MessageKind.SUCCESS), messages.last().message)
    }

    @Test
    fun syncPendingWrites_nothingTracked_saysNothingIsWaiting() = runTest {
        val vm = newViewModel(FakeSession(user("A")), FakeStore())
        val messages = messagesOf(vm)

        vm.syncPendingWrites()

        assertEquals(UiMessage(TransactionViewModel.MSG_SYNC_NOTHING, MessageKind.SUCCESS), messages.single().message)
    }

    @Test
    fun anonymousLogout_withPendingWrites_canTrySyncWithTimeout() = runTest {
        val store = FakeStore().apply { waitResult = false }
        val vm = newViewModel(FakeSession(user("G", anonymous = true)), store)
        val messages = messagesOf(vm)
        store.stream("G").tryEmit(snapshot("G", tx("1", 5_000, TransactionType.EXPENSE, pending = true)))
        assertEquals(1, vm.pendingWrites.value.count)

        vm.syncPendingWrites()

        assertEquals(UiMessage(TransactionViewModel.MSG_SYNC_TIMEOUT, MessageKind.INFO), messages.single().message)
        assertFalse(vm.isSyncingPending.value)
    }

    // ----------------------------------------------------- form (Tahap 5)

    @Test
    fun formRequest_runningAndResult_comeFromOneSource() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply { addResult = { _, _ -> serverResult } }
        val vm = newViewModel(FakeSession(user("A")), store)
        val messages = messagesOf(vm)

        val requestId = vm.addTransaction(key("A"), draft, fromForm = true)!!
        assertEquals(FormRequestState.Running(key("A")), vm.formRequests.value[requestId])

        serverResult.complete(Unit)

        // Saat status menyimpan sudah lepas, hasilnya PASTI sudah tercatat.
        assertFalse(vm.isSaving.value)
        val finished = vm.formRequests.value[requestId] as FormRequestState.Finished
        assertTrue(finished.succeeded)
        assertEquals(WriteStatus.SYNCED, finished.status)
        assertEquals(MessageKind.SUCCESS, messages.single().message.kind)
    }

    @Test
    fun formRequest_pending_isDistinctFromConfirmed() = runTest {
        val store = FakeStore().apply { addResult = { _, _ -> CompletableDeferred() } }
        val vm = newViewModel(FakeSession(user("A")), store, writeTimeoutMs = 0)

        val requestId = vm.addTransaction(key("A"), draft, fromForm = true)!!

        val finished = vm.formRequests.value[requestId] as FormRequestState.Finished
        assertTrue(finished.succeeded)
        assertEquals(WriteStatus.PENDING_SYNC, finished.status)
    }

    @Test
    fun formRequest_error_goesToFormNotSnackbar_andCanBeConsumed() = runTest {
        val store = FakeStore().apply { addResult = { _, _ -> rejected() } }
        val vm = newViewModel(FakeSession(user("A")), store)
        val messages = messagesOf(vm)

        val requestId = vm.addTransaction(key("A"), draft, fromForm = true)!!

        val finished = vm.formRequests.value[requestId] as FormRequestState.Finished
        assertFalse(finished.succeeded)
        assertTrue(messages.isEmpty())
        vm.consumeFormRequest(requestId)
        assertEquals(null, vm.formRequests.value[requestId])
    }

    @Test
    fun formRequests_ofOldSession_areCleared() = runTest {
        val session = FakeSession(user("A", sessionId = 1))
        val store = FakeStore().apply { deleteResult = { _, _ -> CompletableDeferred() } }
        val vm = newViewModel(session, store)
        val requestId = vm.deleteTransaction(key("A", 1), "x", fromForm = true)!!
        assertTrue(requestId in vm.formRequests.value)

        session.session.value = user("A", sessionId = 2)

        assertFalse(requestId in vm.formRequests.value)
    }

    /**
     * Skenario rotasi / listener Loading pada sesi yang SAMA: hasil permintaan
     * tetap tersimpan sampai form mengambilnya (consumeFormRequest).
     */
    @Test
    fun formRequest_survivesReloadOfSameSession_untilConsumed() = runTest {
        val serverResult = CompletableDeferred<Unit>()
        val store = FakeStore().apply { deleteResult = { _, _ -> serverResult } }
        val vm = newViewModel(FakeSession(user("A")), store)
        store.stream("A").tryEmit(snapshot("A"))
        val requestId = vm.deleteTransaction(key("A"), "d1", fromForm = true)!!

        vm.retryLoading() // listener dipasang ulang -> Loading untuk sesi yang sama
        serverResult.complete(Unit)

        assertTrue(vm.formRequests.value[requestId] is FormRequestState.Finished)
        vm.consumeFormRequest(requestId)
        assertEquals(null, vm.formRequests.value[requestId])
    }

    @Test
    fun formSubmit_rejectedWhenStale_returnsNull() = runTest {
        val vm = newViewModel(FakeSession(user("B")), FakeStore())
        assertEquals(null, vm.updateTransaction(key("A"), "x", draft, fromForm = true))
    }

    @Test
    fun doubleSubmit_secondIsRejected_noSecondWrite() = runTest {
        val store = FakeStore().apply { addResult = { _, _ -> CompletableDeferred() } }
        val vm = newViewModel(FakeSession(user("A")), store)
        val reserved = vm.reserveTransactionId(key("A"))!!

        val first = vm.addTransaction(key("A"), draft, fromForm = true, transactionId = reserved)
        val second = vm.addTransaction(key("A"), draft, fromForm = true, transactionId = reserved)

        assertTrue(first != null)
        assertEquals(null, second)
        assertEquals(listOf(reserved), store.addCalls)
    }

    @Test
    fun formRetry_reusesReservedId_noDuplicate() = runTest {
        var rejectFirst = true
        val store = FakeStore().apply {
            addResult = { _, _ ->
                if (rejectFirst) {
                    rejectFirst = false
                    rejected()
                } else {
                    CompletableDeferred(Unit)
                }
            }
        }
        val vm = newViewModel(FakeSession(user("A")), store)
        val reserved = vm.reserveTransactionId(key("A"))!!

        vm.addTransaction(key("A"), draft, fromForm = true, transactionId = reserved)
        vm.addTransaction(key("A"), draft, fromForm = true, transactionId = reserved)

        assertEquals(listOf(reserved, reserved), store.addCalls)
        // Form baru = tindakan baru = ID baru.
        assertTrue(vm.reserveTransactionId(key("A")) != reserved)
    }

    @Test
    fun requestIds_fromRecreatedViewModel_neverMatchOldOnes() = runTest {
        // Meniru proses aplikasi dipulihkan: ViewModel baru, token mulai dari awal lagi.
        val oldVm = newViewModel(FakeSession(user("A")), FakeStore())
        val oldId = oldVm.addTransaction(key("A"), draft, fromForm = true)!!
        val newVm = newViewModel(FakeSession(user("A")), FakeStore())
        val newId = newVm.addTransaction(key("A"), draft, fromForm = true)!!

        assertTrue(oldId != newId)
        assertEquals("ID lama tidak dikenal = hasil tidak diketahui", null, newVm.formRequests.value[oldId])
    }

    @Test
    fun deleteFromHistory_whileBusy_isRejectedWithMessage() = runTest {
        val store = FakeStore().apply { addResult = { _, _ -> CompletableDeferred() } }
        val vm = newViewModel(FakeSession(user("A")), store)
        val messages = messagesOf(vm)
        vm.addTransaction(key("A"), draft)
        assertTrue(vm.isSaving.value)

        val started = vm.deleteTransaction(key("A"), "d1")

        assertEquals(null, started)
        assertTrue(store.deleteCalls.isEmpty())
        assertEquals(UiMessage(TransactionViewModel.MSG_BUSY, MessageKind.INFO), messages.single().message)
    }

    // ------------------------------------- status sinkron & refresh (Tahap 5)

    @Test
    fun metadataPending_withZeroCount_isNotTreatedAsSynced() = runTest {
        val store = FakeStore()
        val vm = newViewModel(FakeSession(user("A")), store)

        // Tidak ada transaksi yang ditandai, tetapi snapshot masih hasPendingWrites
        // (mis. hapus dari sebelum aplikasi dibuka ulang).
        store.stream("A").tryEmit(snapshot("A").copy(hasPendingWrites = true))

        val ready = vm.ready()
        assertEquals(0, ready.pendingCount)
        assertTrue(ready.hasUncountedPendingWrites)
        assertTrue(ready.hasUnconfirmedChanges)
        assertEquals(PendingWriteStatus(0, isCertain = false, isLoaded = true), vm.pendingWrites.value)
        assertTrue(vm.pendingWrites.value.needsWarning)
    }

    @Test
    fun refresh_reattachesListenerOnce_keepsContent_andFinishesOnNewData() = runTest {
        val store = FakeStore()
        val vm = newViewModel(FakeSession(user("A")), store)
        store.stream("A").tryEmit(snapshot("A", tx("1", 10_000, TransactionType.INCOME)))
        val before = vm.ready()

        // Tanpa replay baru, listener baru belum mengirim data: konten lama tetap tampil.
        store.stream("A").resetReplayCache()
        vm.refresh()

        assertTrue(vm.isRefreshing.value)
        assertEquals(before, vm.listState.value)
        assertEquals(listOf("A", "A"), store.observeCalls)
        assertEquals("tidak ada listener ganda", 1, store.activeListeners["A"])

        store.stream("A").tryEmit(snapshot("A", tx("1", 10_000, TransactionType.INCOME), tx("2", 5_000, TransactionType.EXPENSE)))
        assertFalse(vm.isRefreshing.value)
        assertEquals(2, vm.ready().items.size)
    }

    @Test
    fun refresh_endsWhenSessionChanges() = runTest {
        val session = FakeSession(user("A"))
        val store = FakeStore()
        val vm = newViewModel(session, store)
        store.stream("A").tryEmit(snapshot("A"))
        store.stream("A").resetReplayCache()
        vm.refresh()
        assertTrue(vm.isRefreshing.value)

        session.session.value = user("B", sessionId = 2)

        assertFalse(vm.isRefreshing.value)
        assertEquals(TransactionListState.Loading(key("B", 2)), vm.listState.value)
    }

    // ------------------------------------------------- listener & ringkasan

    @Test
    fun listenerError_thenRetry_recovers() = runTest {
        val store = FakeStore().apply { failNextObserve = IllegalStateException("putus") }
        val vm = newViewModel(FakeSession(user("A")), store)
        assertTrue(vm.listState.value is TransactionListState.Error)

        vm.retryLoading()
        assertEquals(TransactionListState.Loading(key("A")), vm.listState.value)

        store.stream("A").tryEmit(snapshot("A"))
        assertTrue(vm.listState.value is TransactionListState.Ready)
    }

    @Test
    fun summaryAndMonthlyGroups_comeFromSameReadyState() = runTest {
        val store = FakeStore()
        val vm = newViewModel(FakeSession(user("A")), store)

        store.stream("A").tryEmit(
            snapshot("A", tx("1", 150_000, TransactionType.INCOME), tx("2", 25_000, TransactionType.EXPENSE)),
        )

        val ready = vm.ready()
        assertEquals(125_000L, ready.summary.balance)
        assertEquals(listOf("Desember 2026"), ready.monthlyGroups.map { it.label })
    }

    @Test
    fun clearingViewModel_stopsListener() = runTest {
        val store = FakeStore()
        val vm = newViewModel(FakeSession(user("A")), store)
        assertEquals(1, store.activeListeners["A"])

        vm.viewModelScope.cancel()

        assertEquals(0, store.activeListeners["A"])
    }
}
