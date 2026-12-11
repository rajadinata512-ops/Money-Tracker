package com.example.moneytracker.viewmodel

import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.repository.ReceiptScanner
import com.example.moneytracker.domain.ReceiptErrorMapper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptScanViewModelTest {

    private val userA = SessionKey("uid-a", 1)
    private val userB = SessionKey("uid-b", 2)
    private val receipt = ScannedReceipt("Belanja: Teh", 75_000, "Makanan", LocalDate.of(2026, 12, 5), true)

    /**
     * Pembaca palsu: setiap scan menunggu [pending] sampai diselesaikan test.
     * [released] mencatat foto yang dilepas (di aplikasi: foto kamera sementara dihapus).
     */
    private class FakeScanner : ReceiptScanner {
        var pending = CompletableDeferred<ScannedReceipt>()
        val requests = mutableListOf<String>()
        val released = mutableListOf<String>()
        override suspend fun scan(imageUri: String): ScannedReceipt {
            requests += imageUri
            return pending.await()
        }
        override fun release(imageUri: String) {
            released += imageUri
        }
    }

    private lateinit var scanner: FakeScanner
    private lateinit var viewModel: ReceiptScanViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scanner = FakeScanner()
        viewModel = ReceiptScanViewModel(scanner)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun success_goesScanningThenScanned_neverSavesAnything() = runTest {
        assertTrue(viewModel.scan(userA, "content://foto/1"))
        assertEquals(ReceiptScanState.Scanning(userA), viewModel.state.value)
        scanner.pending.complete(receipt)
        assertEquals(ReceiptScanState.Scanned(userA, receipt), viewModel.state.value)
        assertEquals(listOf("content://foto/1"), scanner.requests)
    }

    @Test
    fun knownError_isReported() = runTest {
        viewModel.scan(userA, "content://foto/1")
        scanner.pending.completeExceptionally(ReceiptScanException(ReceiptScanError.NOT_RECEIPT))
        assertEquals(ReceiptScanState.Failed(userA, ReceiptScanError.NOT_RECEIPT), viewModel.state.value)
    }

    @Test
    fun unexpectedError_becomesUnknown() = runTest {
        viewModel.scan(userA, "content://foto/1")
        scanner.pending.completeExceptionally(IllegalStateException("aneh"))
        assertEquals(ReceiptScanState.Failed(userA, ReceiptScanError.UNKNOWN), viewModel.state.value)
    }

    @Test
    fun secondScanWhileRunning_isIgnored() = runTest {
        assertTrue(viewModel.scan(userA, "content://foto/1"))
        assertFalse(viewModel.scan(userA, "content://foto/2"))
        assertEquals(1, scanner.requests.size)
    }

    @Test
    fun cancel_returnsToIdle_andLateResultIsDropped() = runTest {
        viewModel.scan(userA, "content://foto/1")
        viewModel.cancel()
        assertEquals(ReceiptScanState.Idle, viewModel.state.value)
        scanner.pending.complete(receipt) // datang terlambat
        assertEquals(ReceiptScanState.Idle, viewModel.state.value)
    }

    @Test
    fun consume_onlyByOwner() = runTest {
        viewModel.scan(userA, "content://foto/1")
        scanner.pending.complete(receipt)
        viewModel.consume(userB)
        assertTrue(viewModel.state.value is ReceiptScanState.Scanned)
        viewModel.consume(userA)
        assertEquals(ReceiptScanState.Idle, viewModel.state.value)
    }

    @Test
    fun sessionChange_cancelsScan_andHidesOldResult() = runTest {
        viewModel.scan(userA, "content://foto/1")
        viewModel.resetFor(userB)
        assertEquals(ReceiptScanState.Idle, viewModel.state.value)
        scanner.pending.complete(receipt)
        assertEquals(ReceiptScanState.Idle, viewModel.state.value)
        // Setelah dibatalkan, akun baru boleh langsung scan.
        scanner.pending = CompletableDeferred()
        assertTrue(viewModel.scan(userB, "content://foto/2"))
    }

    @Test
    fun resetForSameSession_keepsState() = runTest {
        viewModel.scan(userA, "content://foto/1")
        scanner.pending.complete(receipt)
        viewModel.resetFor(userA)
        assertEquals(ReceiptScanState.Scanned(userA, receipt), viewModel.state.value)
    }

    @Test
    fun visibleFor_hidesOtherSessions() {
        val scanned = ReceiptScanState.Scanned(userA, receipt)
        assertEquals(scanned, ReceiptScanState.visibleFor(scanned, userA))
        assertEquals(ReceiptScanState.Idle, ReceiptScanState.visibleFor(scanned, userB))
        assertEquals(ReceiptScanState.Idle, ReceiptScanState.visibleFor(scanned, null))
    }

    // ------------------------------------------------------------ foto dilepas (final fix)

    @Test
    fun photoReleased_afterSuccess_notBefore() = runTest {
        viewModel.scan(userA, "content://kamera/1")
        assertEquals(emptyList<String>(), scanner.released) // masih dipakai selama scan
        scanner.pending.complete(receipt)
        assertEquals(listOf("content://kamera/1"), scanner.released)
    }

    @Test
    fun photoReleased_afterFailure() = runTest {
        viewModel.scan(userA, "content://kamera/1")
        scanner.pending.completeExceptionally(ReceiptScanException(ReceiptScanError.NETWORK))
        assertEquals(ReceiptScanState.Failed(userA, ReceiptScanError.NETWORK), viewModel.state.value)
        assertEquals(listOf("content://kamera/1"), scanner.released)
    }

    @Test
    fun photoReleased_whenCancelledDuringProcessing() = runTest {
        viewModel.scan(userA, "content://kamera/1")
        viewModel.cancel()
        assertEquals(listOf("content://kamera/1"), scanner.released)
    }

    @Test
    fun photoReleased_whenRejectedBecauseBusy() = runTest {
        viewModel.scan(userA, "content://kamera/1")
        assertFalse(viewModel.scan(userA, "content://kamera/2"))
        assertEquals(listOf("content://kamera/2"), scanner.released) // foto kedua langsung dilepas
    }

    @Test
    fun photoReleased_whenSessionChanges() = runTest {
        viewModel.scan(userA, "content://kamera/1")
        viewModel.resetFor(userB)
        assertEquals(listOf("content://kamera/1"), scanner.released)
    }

    @Test
    fun photoReleasedExactlyOnce() = runTest {
        viewModel.scan(userA, "content://kamera/1")
        scanner.pending.complete(receipt)
        viewModel.consume(userA)
        viewModel.cancel()
        viewModel.resetFor(userB)
        assertEquals(1, scanner.released.size)
    }

    // ------------------------------------------------------------ pemetaan error SDK

    private class QuotaExceededException(message: String) : RuntimeException(message)
    private class PromptBlockedException : RuntimeException("blocked")
    private class RequestTimeoutException : RuntimeException("timeout")
    private class ServerException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

    @Test
    fun errorMapper_mapsSdkErrors() {
        assertEquals(ReceiptScanError.QUOTA, ReceiptErrorMapper.map(QuotaExceededException("x")))
        assertEquals(ReceiptScanError.BLOCKED, ReceiptErrorMapper.map(PromptBlockedException()))
        assertEquals(ReceiptScanError.TIMEOUT, ReceiptErrorMapper.map(RequestTimeoutException()))
        assertEquals(
            ReceiptScanError.APP_CHECK,
            ReceiptErrorMapper.map(ServerException("PERMISSION_DENIED: To access this model, you must enforce Firebase App Check.")),
        )
        assertEquals(ReceiptScanError.APP_CHECK, ReceiptErrorMapper.map(ServerException("HTTP 403 Forbidden")))
        assertEquals(
            ReceiptScanError.NOT_ENABLED,
            ReceiptErrorMapper.map(ServerException("Firebase AI Logic API has not been used in project 123 before or it is disabled")),
        )
        assertEquals(ReceiptScanError.NETWORK, ReceiptErrorMapper.map(ServerException("gagal", IOException("Unable to resolve host"))))
        assertEquals(ReceiptScanError.UNKNOWN, ReceiptErrorMapper.map(ServerException("Internal error 500")))
        // "4030" bukan kode 403.
        assertEquals(ReceiptScanError.UNKNOWN, ReceiptErrorMapper.map(ServerException("item 4030")))
    }
}
