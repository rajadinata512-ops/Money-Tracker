package com.example.moneytracker.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.moneytracker.MoneyTrackerApplication
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.model.SkippedDocument
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionSnapshot
import com.example.moneytracker.data.repository.SessionChangedException
import com.example.moneytracker.data.repository.SessionSource
import com.example.moneytracker.data.repository.TransactionStore
import com.example.moneytracker.data.repository.WriteOperation
import com.example.moneytracker.data.repository.WriteStatus
import com.example.moneytracker.domain.FinancialSummary
import com.example.moneytracker.domain.InvalidTransactionException
import com.example.moneytracker.domain.MonthlyTransactionGroup
import com.example.moneytracker.domain.TransactionCalculator
import com.example.moneytracker.domain.TransactionGrouping
import com.example.moneytracker.utils.FirebaseErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/**
 * Status daftar transaksi — SATU state tidak berubah (immutable) yang memuat
 * semua data keuangan milik satu SESI login. Daftar, ringkasan, dan grup
 * bulan selalu berasal dari snapshot yang sama, sehingga tidak pernah tercampur.
 */
sealed interface TransactionListState {
    /** Sesi pemilik state ini (UID + nomor sesi). */
    val owner: SessionKey?
    val ownerUid: String? get() = owner?.uid

    /** Belum ada pengguna login. */
    data object NoUser : TransactionListState {
        override val owner: SessionKey? = null
    }

    /** Menunggu data pertama untuk [owner]. */
    data class Loading(override val owner: SessionKey) : TransactionListState

    data class Ready(
        override val owner: SessionKey,
        val items: List<TransactionModel>,
        val skipped: List<SkippedDocument>,
        val isFromCache: Boolean,
        val hasPendingWrites: Boolean,
        /** Dihitung dari [items] yang sama (TransactionCalculator). */
        val summary: FinancialSummary,
        /** Dihitung dari [items] yang sama (TransactionGrouping). */
        val monthlyGroups: List<MonthlyTransactionGroup>,
        /**
         * Transaksi yang dihapus dan belum mendapat hasil dari server.
         * Dokumen ini sudah hilang dari [items] (Firestore langsung
         * menghapusnya secara lokal), jadi dilacak terpisah.
         */
        val pendingDeleteIds: Set<String> = emptySet(),
        /**
         * ID transaksi yang punya operasi tulis (tambah/ubah/hapus) dari
         * aplikasi ini yang belum mendapat hasil dari server.
         */
        val unconfirmedIds: Set<String> = emptySet(),
    ) : TransactionListState {
        val skippedCount: Int get() = skipped.size

        /**
         * Jumlah transaksi dengan perubahan yang belum dikonfirmasi server:
         * gabungan metadata snapshot (`hasPendingWrites`, termasuk penulisan
         * dari sebelum aplikasi dibuka ulang) dan operasi yang dilacak
         * aplikasi (termasuk hapus). Satu transaksi dihitung sekali.
         */
        val pendingCount: Int
            get() = (items.asSequence().filter { it.hasPendingWrites }.map { it.id } + unconfirmedIds).toSet().size
    }

    /** Gagal memuat (dibedakan dari daftar kosong — bug B12). */
    data class Error(override val owner: SessionKey, val message: String) : TransactionListState

    companion object {
        /**
         * Pengaman: status milik SESI lain TIDAK PERNAH dikembalikan. Jika
         * pemiliknya berbeda dengan [active], hasilnya Loading untuk sesi
         * aktif (atau NoUser jika logout).
         */
        fun visibleFor(state: TransactionListState, active: SessionKey?): TransactionListState = when {
            active == null -> NoUser
            state.owner == active -> state
            else -> Loading(active)
        }
    }
}

/**
 * Status perubahan yang belum dikonfirmasi server, untuk peringatan keluar
 * dan pindah akun.
 *
 * @property count jumlah yang DIKETAHUI.
 * @property isCertain `false` jika data akun belum termuat (Loading/Error):
 *   jumlah sebenarnya tidak diketahui, jadi TIDAK boleh dianggap nol.
 */
data class PendingWriteStatus(val count: Int, val isCertain: Boolean) {
    /** `true` jika perlu peringatan: ada perubahan tertunda ATAU statusnya belum diketahui. */
    val needsWarning: Boolean get() = count > 0 || !isCertain

    companion object {
        val NONE = PendingWriteStatus(count = 0, isCertain = true)
    }
}

/** Operasi tambah yang gagal dan boleh dicoba lagi dengan ID yang SAMA. */
data class PendingAdd(val owner: SessionKey, val transactionId: String, val draft: TransactionDraft)

/**
 * Pesan Snackbar milik satu akun.
 *
 * @property ownerUid akun pemilik; `null` = pesan saat tidak ada yang login.
 * @property sessionId sesi pemilik. `null` hanya untuk hasil akhir server atas
 *   penulisan yang tadi tertunda: pesan itu menyangkut DATA akun tersebut,
 *   jadi tetap ditampilkan ke akun yang sama walaupun ia sudah keluar-masuk
 *   lagi (Firestore memang baru mengirim penulisan itu saat akun yang sama
 *   masuk lagi). Tidak pernah ditampilkan ke UID lain.
 */
data class TransactionMessage(val ownerUid: String?, val sessionId: Long?, val message: UiMessage)

/** Operasi tulis yang sedang berjalan (untuk status "menyimpan"). [token] unik per operasi. */
private data class ActiveWrite(val token: Long, val owner: SessionKey)

/**
 * Satu penulisan yang sudah diserahkan ke Firestore dan dilacak SAMPAI hasil
 * server diterima. Dicatat SEBELUM penanganan hasilnya dipasang, jadi hasil
 * yang datang secepat apa pun selalu menemukan catatannya (perbaikan race
 * pending delete). Kunci = [operationId], bukan ID dokumen, sehingga dua
 * operasi pada dokumen yang sama tidak tercampur.
 */
private class TrackedWrite(
    val operationId: Long,
    val owner: SessionKey,
    val operation: WriteOperation,
    val transactionId: String,
    val result: Deferred<*>,
) {
    /** Siapa yang melaporkan hasil: pemanggil yang menunggu, atau laporan terlambat. */
    val reporting = AtomicInteger(WAITING)

    companion object {
        const val WAITING = 0
        const val DELIVERED = 1
        const val ABANDONED = 2
        const val REPORTED = 3
    }
}

/**
 * ViewModel transaksi — padanan `TransactionProvider` (Flutter).
 *
 * Isolasi antar-sesi:
 * 1. Sesi aktif (UID + nomor sesi dari `AuthRepository`) diamati terus
 *    ([SharingStarted.Eagerly]). Saat sesi berubah — termasuk keluar lalu
 *    masuk lagi ke akun yang SAMA — listener dipasang ulang, operasi yang
 *    sedang ditunggu dihentikan, dan pesan sesi lama dibuang.
 * 2. Semua data keuangan ada di satu [TransactionListState.Ready] yang
 *    membawa sesi pemilik, disaring dengan [TransactionListState.visibleFor].
 * 3. Setiap aksi tulis WAJIB menyebut sesi yang dilihat UI; aksi dari
 *    tampilan sesi lama ditolak.
 * 4. Token operasi: penyelesaian operasi lama tidak bisa menghapus status
 *    "menyimpan" milik operasi baru.
 * 5. Account linking (UID sama, nomor sesi sama) tidak memicu apa pun di atas.
 *
 * Pelacakan penulisan: setiap tambah/ubah/hapus dicatat di [trackedWrites]
 * SEBELUM hasil server bisa diproses, dan dihapus TEPAT saat hasil akhir
 * server datang (berhasil atau ditolak). Pembatalan coroutine yang menunggu
 * tidak membatalkan penulisan Firestore, dan tidak menghapus catatannya.
 *
 * @param zoneId zona waktu untuk pengelompokan bulan (default zona HP).
 * @param writeTimeoutMs batas tunggu konfirmasi server per penulisan.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionViewModel(
    private val sessionSource: SessionSource,
    private val store: TransactionStore,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val writeTimeoutMs: Long = WRITE_TIMEOUT_MS,
) : ViewModel() {

    private val activeSession: StateFlow<SessionKey?> = sessionSource.session
        .map { it?.sessionKey }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, sessionSource.session.value?.sessionKey)

    /** Dinaikkan oleh [retryLoading] untuk memasang ulang listener. */
    private val reloadCounter = MutableStateFlow(0)

    private var nextOperationId = 0L
    private val trackedWrites = MutableStateFlow<Map<Long, TrackedWrite>>(emptyMap())

    private val rawListState: StateFlow<TransactionListState> =
        combine(activeSession, reloadCounter) { session, _ -> session }
            .flatMapLatest { session -> stateFlowFor(session) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, initialStateFor(activeSession.value))

    val listState: StateFlow<TransactionListState> =
        combine(rawListState, activeSession, trackedWrites) { state, session, writes -> visibleState(state, session, writes) }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                visibleState(rawListState.value, activeSession.value, trackedWrites.value),
            )

    /**
     * Status perubahan yang belum dikonfirmasi server milik sesi aktif.
     * Saat data belum termuat, hanya operasi yang dilacak aplikasi yang
     * diketahui, dan statusnya ditandai TIDAK PASTI (bukan nol).
     */
    val pendingWrites: StateFlow<PendingWriteStatus> =
        combine(listState, trackedWrites) { state, writes -> pendingStatusFor(state, writes) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, pendingStatusFor(listState.value, trackedWrites.value))

    private var nextWriteToken = 0L
    private val activeWrite = MutableStateFlow<ActiveWrite?>(null)
    private var writeJob: Job? = null

    /** `true` hanya jika operasi tulis milik SESI AKTIF sedang berjalan. */
    val isSaving: StateFlow<Boolean> = combine(activeWrite, activeSession) { write, session ->
        write != null && write.owner == session
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val retryableAdd = MutableStateFlow<PendingAdd?>(null)

    /** `true` jika ada operasi tambah gagal milik sesi aktif yang bisa diulang. */
    val canRetryLastAdd: StateFlow<Boolean> = combine(retryableAdd, activeSession) { op, session ->
        op != null && op.owner == session
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isSyncingPending = MutableStateFlow(false)
    val isSyncingPending: StateFlow<Boolean> = _isSyncingPending.asStateFlow()

    private val _messages = Channel<TransactionMessage>(Channel.BUFFERED)

    /** Hanya pesan milik sesi yang aktif SAAT pesan diambil yang diteruskan. */
    val messages: Flow<TransactionMessage> = _messages.receiveAsFlow()
        .filter { message -> isForSession(message, activeSession.value) }

    init {
        viewModelScope.launch {
            activeSession.collect { session -> onActiveSessionChanged(session) }
        }
    }

    /** Memasang ulang listener setelah status Error (tombol "Coba lagi"). */
    fun retryLoading() {
        reloadCounter.value++
    }

    /** Tambah transaksi BARU (tindakan pengguna). Selalu memakai ID baru. */
    fun addTransaction(owner: SessionKey, draft: TransactionDraft) {
        if (!acceptsActionFrom(owner)) return
        if (activeWrite.value != null) return
        val transactionId = try {
            store.newTransactionId(owner.uid)
        } catch (e: Exception) {
            post(owner, UiMessage(FirebaseErrorMapper.fromThrowable(e), MessageKind.ERROR))
            return
        }
        submitAdd(PendingAdd(owner, transactionId, draft))
    }

    /** Ulangi operasi tambah terakhir yang gagal, dengan ID yang SAMA (tanpa duplikat). */
    fun retryLastAdd(owner: SessionKey) {
        if (!acceptsActionFrom(owner)) return
        val operation = retryableAdd.value ?: return
        if (operation.owner != owner) {
            retryableAdd.value = null
            return
        }
        submitAdd(operation)
    }

    fun updateTransaction(owner: SessionKey, transactionId: String, draft: TransactionDraft) =
        launchWrite(owner) { session ->
            val status = performWrite(session, WriteOperation.UPDATE, transactionId) {
                store.submitUpdate(session.uid, transactionId, draft)
            }
            statusMessage(status, "Transaksi diperbarui.")
        }

    fun deleteTransaction(owner: SessionKey, transactionId: String) = launchWrite(owner) { session ->
        val status = performWrite(session, WriteOperation.DELETE, transactionId) {
            store.submitDelete(session.uid, transactionId)
        }
        statusMessage(status, "Transaksi dihapus.")
    }

    /**
     * Hapus beberapa transaksi (pembersih data uji di halaman diagnostik).
     * Berhenti jika sesi berubah, dan melaporkan hasil sebagian.
     */
    fun deleteTransactions(owner: SessionKey, transactionIds: List<String>) {
        if (transactionIds.isEmpty()) return
        launchWrite(owner) { session ->
            var synced = 0
            var pending = 0
            var failed = 0
            for (id in transactionIds) {
                if (activeSession.value != session) break
                try {
                    val status = performWrite(session, WriteOperation.DELETE, id) {
                        store.submitDelete(session.uid, id)
                    }
                    when (status) {
                        WriteStatus.SYNCED -> synced++
                        WriteStatus.PENDING_SYNC -> pending++
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                }
            }
            deleteManyMessage(transactionIds.size, synced, pending, failed)
        }
    }

    /**
     * Coba kirim semua perubahan tertunda, menunggu paling lama
     * [SYNC_TIMEOUT_MS] (dipakai dialog keluar / pindah akun). Tidak menunggu
     * tanpa batas dan tidak menghapus cache apa pun.
     *
     * `waitForPendingWrites` selesai juga jika ada penulisan yang DITOLAK,
     * jadi hasilnya tidak dianggap bukti semua berhasil: hasil tiap operasi
     * yang dilacak aplikasi diperiksa satu per satu.
     */
    fun syncPendingWrites() {
        val session = activeSession.value ?: return
        if (_isSyncingPending.value) return
        _isSyncingPending.value = true
        // Daftar operasi diambil SEBELUM menunggu (operasi baru setelah ini
        // juga tidak ditunggu oleh waitForPendingWrites).
        val watched = trackedWrites.value.values.filter { it.owner.uid == session.uid }
        viewModelScope.launch {
            try {
                val processed = store.waitForPendingWrites(SYNC_TIMEOUT_MS)
                if (!processed) {
                    post(session, UiMessage(MSG_SYNC_TIMEOUT, MessageKind.INFO))
                    return@launch
                }
                // Callback hasil per operasi bisa tiba sesaat setelah
                // waitForPendingWrites selesai; beri jeda singkat.
                withTimeoutOrNull(OUTCOME_GRACE_MS) { watched.forEach { it.result.join() } }
                post(session, syncResultMessage(watched))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                post(session, UiMessage(FirebaseErrorMapper.fromThrowable(e), MessageKind.ERROR))
            } finally {
                _isSyncingPending.value = false
            }
        }
    }

    private fun submitAdd(operation: PendingAdd) = launchWrite(operation.owner) { session ->
        if (session != operation.owner) throw SessionChangedException()
        try {
            val status = performWrite(session, WriteOperation.ADD, operation.transactionId) {
                store.submitAdd(session.uid, operation.transactionId, operation.draft)
            }
            retryableAdd.value = null
            statusMessage(status, "Transaksi ditambahkan.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: InvalidTransactionException) {
            // Data tidak valid: mengulang dengan data yang sama tidak ada gunanya.
            retryableAdd.value = null
            throw e
        } catch (e: Exception) {
            retryableAdd.value = operation
            throw e
        }
    }

    /**
     * Menyerahkan satu penulisan ke Firestore lalu menunggu hasil server
     * paling lama [writeTimeoutMs].
     *
     * Urutan (perbaikan race pending delete):
     * 1. Sesi dicek; [submit] memvalidasi lalu mengirim. Jika gagal di sini,
     *    tidak ada yang terkirim dan tidak ada yang dicatat.
     * 2. Operasi DICATAT di [trackedWrites].
     * 3. Baru kemudian penangan hasil dipasang. Jika hasilnya sudah ada,
     *    penangan langsung jalan — tetapi catatannya sudah ada, jadi selalu
     *    bisa dihapus. Tidak ada urutan yang meninggalkan catatan menggantung.
     *
     * Hasil dilaporkan tepat satu kali: ke pemanggil (jika masih menunggu)
     * atau sebagai laporan terlambat (status atomik di [TrackedWrite]).
     */
    private suspend fun performWrite(
        session: SessionKey,
        operation: WriteOperation,
        transactionId: String,
        submit: () -> Deferred<*>,
    ): WriteStatus {
        if (activeSession.value != session) throw SessionChangedException()
        val result = submit()
        val tracked = TrackedWrite(++nextOperationId, session, operation, transactionId, result)
        trackedWrites.update { it + (tracked.operationId to tracked) }
        result.invokeOnCompletion { cause -> onWriteFinished(tracked, cause) }
        try {
            val confirmed = withTimeoutOrNull(writeTimeoutMs) {
                try {
                    result.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Ditolak server dalam batas waktu: pemanggil menerima error ini.
                    tracked.reporting.compareAndSet(TrackedWrite.WAITING, TrackedWrite.DELIVERED)
                    throw e
                }
                tracked.reporting.compareAndSet(TrackedWrite.WAITING, TrackedWrite.DELIVERED)
                true
            } ?: false
            return if (confirmed) WriteStatus.SYNCED else WriteStatus.PENDING_SYNC
        } finally {
            // Pemanggil berhenti tanpa menerima hasil (batas waktu / dibatalkan).
            // Jika hasil SUDAH ada di sela waktu itu, laporkan dari sini.
            if (tracked.reporting.compareAndSet(TrackedWrite.WAITING, TrackedWrite.ABANDONED) && result.isCompleted) {
                reportLateOnce(tracked, result.getCompletionExceptionOrNull())
            }
        }
    }

    /** Dipanggil TEPAT SEKALI saat hasil server datang (bisa dari thread mana pun). */
    private fun onWriteFinished(tracked: TrackedWrite, cause: Throwable?) {
        trackedWrites.update { it - tracked.operationId }
        reportLateOnce(tracked, cause)
    }

    private fun reportLateOnce(tracked: TrackedWrite, cause: Throwable?) {
        if (!tracked.reporting.compareAndSet(TrackedWrite.ABANDONED, TrackedWrite.REPORTED)) return
        if (cause == null || cause is CancellationException) return
        // Hanya ke akun pemilik data (lihat TransactionMessage.sessionId).
        _messages.trySend(
            TransactionMessage(
                ownerUid = tracked.owner.uid,
                sessionId = null,
                message = UiMessage(
                    "Perubahan yang tadi menunggu server ditolak saat ${tracked.operation.label} transaksi: " +
                        FirebaseErrorMapper.fromThrowable(cause),
                    MessageKind.ERROR,
                ),
            ),
        )
    }

    /**
     * Menolak aksi dari tampilan yang menampilkan SESI berbeda dengan sesi
     * aktif (mis. dialog dari sebelum keluar-masuk lagi).
     */
    private fun acceptsActionFrom(owner: SessionKey): Boolean {
        val session = activeSession.value
        return when {
            session == null -> {
                _messages.trySend(TransactionMessage(null, null, UiMessage(MSG_NOT_READY, MessageKind.ERROR)))
                false
            }
            session != owner -> {
                post(session, UiMessage(MSG_STALE_ACTION, MessageKind.ERROR))
                false
            }
            else -> true
        }
    }

    /**
     * Menjalankan satu operasi tulis yang terikat ke sesi [owner] dan token
     * unik. Pesan hasil hanya dikirim jika sesi itu masih aktif.
     */
    private fun launchWrite(owner: SessionKey, block: suspend (session: SessionKey) -> UiMessage) {
        if (!acceptsActionFrom(owner)) return
        if (activeWrite.value != null) return
        val token = ++nextWriteToken
        activeWrite.value = ActiveWrite(token, owner)
        writeJob = viewModelScope.launch {
            try {
                val message = block(owner)
                if (activeSession.value == owner) post(owner, message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeSession.value == owner) {
                    post(owner, UiMessage(FirebaseErrorMapper.fromThrowable(e), MessageKind.ERROR))
                }
            } finally {
                // Hanya melepas status milik operasi INI (token sama).
                activeWrite.update { current -> if (current?.token == token) null else current }
            }
        }
    }

    private fun onActiveSessionChanged(session: SessionKey?) {
        val write = activeWrite.value
        if (write != null && write.owner != session) {
            // Hanya MENGHENTIKAN PENUNGGUAN di aplikasi. Penulisan yang sudah
            // diserahkan ke Firestore tidak ikut batal, dan tetap dilacak di
            // trackedWrites sampai hasil server datang.
            writeJob?.cancel()
            writeJob = null
            activeWrite.value = null
        }
        if (retryableAdd.value?.owner != session) retryableAdd.value = null
    }

    private fun post(owner: SessionKey, message: UiMessage) {
        _messages.trySend(TransactionMessage(owner.uid, owner.sessionId, message))
    }

    private fun stateFlowFor(session: SessionKey?): Flow<TransactionListState> {
        if (session == null) return flowOf(TransactionListState.NoUser)
        return store.observeTransactions(session.uid)
            .map<TransactionSnapshot, TransactionListState> { snapshot ->
                TransactionListState.Ready(
                    owner = session,
                    items = snapshot.items,
                    skipped = snapshot.skipped,
                    isFromCache = snapshot.isFromCache,
                    hasPendingWrites = snapshot.hasPendingWrites,
                    summary = TransactionCalculator.summarize(snapshot.items),
                    monthlyGroups = TransactionGrouping.groupByMonth(snapshot.items, zoneId),
                )
            }
            .onStart { emit(TransactionListState.Loading(session)) }
            .catch { error -> emit(TransactionListState.Error(session, FirebaseErrorMapper.fromThrowable(error))) }
    }

    private fun initialStateFor(session: SessionKey?): TransactionListState =
        if (session == null) TransactionListState.NoUser else TransactionListState.Loading(session)

    private fun visibleState(
        state: TransactionListState,
        session: SessionKey?,
        writes: Map<Long, TrackedWrite>,
    ): TransactionListState {
        val visible = TransactionListState.visibleFor(state, session)
        if (visible !is TransactionListState.Ready) return visible
        // Antrean Firestore milik AKUN (UID), bukan sesi: operasi dari sesi
        // sebelumnya pada akun yang sama tetap ditunggu dan tetap dihitung.
        val mine = writes.values.filter { it.owner.uid == visible.owner.uid }
        val unconfirmed = mine.mapTo(HashSet()) { it.transactionId }
        val deletes = mine.asSequence().filter { it.operation == WriteOperation.DELETE }.map { it.transactionId }.toSet()
        return if (unconfirmed == visible.unconfirmedIds && deletes == visible.pendingDeleteIds) {
            visible
        } else {
            visible.copy(pendingDeleteIds = deletes, unconfirmedIds = unconfirmed)
        }
    }

    private fun pendingStatusFor(state: TransactionListState, writes: Map<Long, TrackedWrite>): PendingWriteStatus =
        when (state) {
            TransactionListState.NoUser -> PendingWriteStatus.NONE
            is TransactionListState.Ready -> PendingWriteStatus(state.pendingCount, isCertain = true)
            // Loading / Error: snapshot belum ada, jadi yang diketahui hanya
            // operasi yang dilacak aplikasi. Statusnya TIDAK PASTI.
            is TransactionListState.Loading, is TransactionListState.Error -> PendingWriteStatus(
                count = writes.values.asSequence().filter { it.owner.uid == state.ownerUid }.map { it.transactionId }.toSet().size,
                isCertain = false,
            )
        }

    private fun statusMessage(status: WriteStatus, successText: String): UiMessage = when (status) {
        WriteStatus.SYNCED -> UiMessage(successText, MessageKind.SUCCESS)
        // Bukan pesan sukses final: transaksi masih ditandai "menunggu server".
        WriteStatus.PENDING_SYNC -> UiMessage(MSG_PENDING, MessageKind.INFO)
    }

    private fun syncResultMessage(watched: List<TrackedWrite>): UiMessage {
        val rejected = watched.count { it.result.isCompleted && it.result.getCompletionExceptionOrNull() != null }
        val unknown = watched.count { !it.result.isCompleted }
        return when {
            rejected > 0 -> UiMessage(
                "Server sudah memproses perubahan, tetapi $rejected ditolak (lihat pesan sebelumnya).",
                MessageKind.ERROR,
            )
            unknown > 0 -> UiMessage(
                "Server sudah memproses antrean, tetapi hasil $unknown perubahan belum diterima aplikasi.",
                MessageKind.INFO,
            )
            watched.isEmpty() -> UiMessage(MSG_SYNC_NOTHING, MessageKind.SUCCESS)
            else -> UiMessage(MSG_SYNC_DONE, MessageKind.SUCCESS)
        }
    }

    companion object {
        /**
         * 10 detik: keputusan Tahap 4. Penulisan normal selesai < 1 detik,
         * jadi 10 detik cukup untuk jaringan seluler lambat tanpa membuat
         * pengguna menunggu lama saat offline. (Dipindah dari repository.)
         */
        const val WRITE_TIMEOUT_MS = 10_000L

        /** Batas tunggu tombol "Kirim dulu"; sama dengan [WRITE_TIMEOUT_MS]. */
        const val SYNC_TIMEOUT_MS = 10_000L

        /** Jeda singkat menunggu callback hasil per operasi setelah waitForPendingWrites. */
        const val OUTCOME_GRACE_MS = 1_000L

        const val MSG_PENDING =
            "Tersimpan di HP, menunggu konfirmasi server. Akan dikirim otomatis saat online."
        const val MSG_SYNC_TIMEOUT =
            "Belum semua perubahan terkirim (kemungkinan offline). Perubahan tetap tersimpan di HP."
        const val MSG_SYNC_DONE = "Semua perubahan sudah dikonfirmasi server."

        /**
         * Tidak ada operasi yang dilacak saat tombol ditekan; server sudah
         * memproses antreannya. (Penolakan yang terjadi SEBELUMNYA sudah
         * dilaporkan lewat pesan tersendiri.)
         */
        const val MSG_SYNC_NOTHING = "Tidak ada lagi perubahan yang menunggu server."
        const val MSG_NOT_READY = "Sesi login belum siap. Coba lagi sesaat lagi."
        const val MSG_STALE_ACTION = "Akun sudah berganti. Aksi dari tampilan sebelumnya dibatalkan."

        /**
         * Pesan untuk [active]: milik UID yang sama, dan milik sesi yang sama
         * (kecuali hasil akhir server, `sessionId == null`). Pesan tanpa UID
         * hanya untuk keadaan tanpa login.
         */
        internal fun isForSession(message: TransactionMessage, active: SessionKey?): Boolean =
            message.ownerUid == active?.uid &&
                (message.sessionId == null || message.sessionId == active?.sessionId)

        /** Pesan hasil hapus beberapa transaksi (termasuk hasil sebagian). */
        fun deleteManyMessage(total: Int, synced: Int, pending: Int, failed: Int): UiMessage {
            val processed = synced + pending + failed
            return when {
                failed == 0 && pending == 0 && processed == total ->
                    UiMessage("$synced transaksi dihapus.", MessageKind.SUCCESS)
                failed == 0 && processed == total ->
                    UiMessage("$synced dihapus, $pending menunggu server (dari $total).", MessageKind.INFO)
                else -> UiMessage(
                    "Hapus sebagian: $synced dihapus, $pending menunggu server, $failed gagal, " +
                        "${total - processed} tidak diproses (dari $total).",
                    MessageKind.ERROR,
                )
            }
        }

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MoneyTrackerApplication
                TransactionViewModel(
                    sessionSource = app.container.authRepository,
                    store = app.container.transactionRepository,
                )
            }
        }
    }
}
