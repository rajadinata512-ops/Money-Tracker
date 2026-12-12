package com.example.moneytracker.data.repository

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.domain.GuestTransferPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

/** Pengujian loop PER BATCH yang benar-benar dipakai oleh GuestTransferRepository. */
class GuestWriteBatchCoordinatorTest {
    private val target = "target-A"
    private val other = "other-B"

    private fun items(count: Int) = GuestTransferPlan.prepare(
        "guest-A", (1..count).map { i ->
            TransactionModel(
                "id$i", "Transaksi $i", 1000L + i,
                Instant.parse("2026-12-10T00:00:00Z"), TransactionType.EXPENSE, "Makanan",
            )
        },
    ).items

    private fun verify(uid: () -> String) = {
        if (uid() != target) throw SessionChangedException()
    }

    @Test
    fun firstBatchConfirmed_sessionChangesBeforeSecond_keeps500_andStops() = runTest {
        var signedIn = target
        var batchesSent = 0
        val result = GuestWriteBatchCoordinator.write(
            items = items(1001), requireSession = verify { signedIn },
            writeBatch = {
                batchesSent++
                signedIn = other // 500 dikonfirmasi; akun berganti sebelum batch 2.
                true
            },
            isPermanentFailure = { true },
        )
        assertEquals(GuestWriteResult.SessionChanged(500, 1001), result)
        assertEquals(1, batchesSent)
    }

    @Test
    fun firstBatchConfirmed_secondBatchCommitFails_keeps500() = runTest {
        var sent = 0
        val result = GuestWriteBatchCoordinator.write(
            items = items(501), requireSession = verify { target },
            writeBatch = {
                sent++
                if (sent == 2) throw IOException("commit gagal")
                true
            },
            isPermanentFailure = { it !is IOException },
        )
        assertEquals(GuestWriteResult.Failed(500, 501, permanent = false), result)
        assertEquals(2, sent)
    }

    @Test
    fun firstBatchConfirmed_secondBatchTimesOut_thirdNeverSent() = runTest {
        var sent = 0
        val result = GuestWriteBatchCoordinator.write(
            items = items(1001), requireSession = verify { target },
            writeBatch = { sent++; sent != 2 },
            isPermanentFailure = { true },
        )
        assertEquals(GuestWriteResult.NotConfirmed(500, 1001), result)
        assertEquals(2, sent)
    }

    @Test
    fun timeoutAndSessionChangeBeforeReturn_keepsPriorConfirmation() = runTest {
        var signedIn = target
        var sent = 0
        val result = GuestWriteBatchCoordinator.write(
            items = items(1001), requireSession = verify { signedIn },
            writeBatch = {
                sent++
                if (sent == 2) { signedIn = other; false } else true
            },
            isPermanentFailure = { false },
        )
        assertEquals(GuestWriteResult.SessionChanged(500, 1001), result)
        assertEquals(2, sent)
    }

    @Test
    fun cancellationDuringTransfer_isRethrown_notReportedAsFailure() = runTest {
        var sent = 0
        var caught = false
        try {
            GuestWriteBatchCoordinator.write(
                items = items(1001), requireSession = verify { target },
                writeBatch = {
                    sent++
                    if (sent == 2) throw CancellationException("parent cancelled")
                    true
                },
                isPermanentFailure = { true },
            )
        } catch (e: CancellationException) {
            caught = true
        }
        assertTrue(caught)
        assertEquals(2, sent)
    }

    @Test
    fun retryAfterSessionChange_usesSameIds_noDuplicates() = runTest {
        var signedIn = target
        val documents = linkedMapOf<String, Long>()
        var calls = 0
        val snapshot = items(501)
        val first = GuestWriteBatchCoordinator.write(
            items = snapshot, requireSession = verify { signedIn },
            writeBatch = { batch ->
                calls++
                batch.forEach { documents[it.id] = it.draft.amount }
                signedIn = other
                true
            },
            isPermanentFailure = { true },
        )
        assertEquals(GuestWriteResult.SessionChanged(500, 501), first)
        assertEquals(500, documents.size)
        signedIn = target
        val retried = GuestWriteBatchCoordinator.write(
            items = snapshot, requireSession = verify { signedIn },
            writeBatch = { batch ->
                calls++
                batch.forEach { documents[it.id] = it.draft.amount }
                true
            },
            isPermanentFailure = { true },
        )
        assertEquals(GuestWriteResult.Confirmed, retried)
        assertEquals(501, documents.size)
        assertEquals(3, calls)
        assertTrue(documents.containsKey("id1"))
        assertTrue(documents.containsKey("id501"))
    }

    @Test
    fun creatingBatchThrowsAfter500_keepsProgress() = runTest {
        var sent = 0
        val result = GuestWriteBatchCoordinator.write(
            items = items(501), requireSession = verify { target },
            writeBatch = {
                sent++
                if (sent == 2) throw IllegalStateException("batch() failed")
                true
            },
            isPermanentFailure = { true },
        )
        assertEquals(GuestWriteResult.Failed(500, 501, permanent = true), result)
        assertEquals(2, sent)
    }

    @Test
    fun sessionChangesWhileCommitFails_reportSessionChanged_notSuccess() = runTest {
        var signedIn = target
        var sent = 0
        val result = GuestWriteBatchCoordinator.write(
            items = items(501), requireSession = verify { signedIn },
            writeBatch = {
                sent++
                if (sent == 2) {
                    signedIn = other
                    throw IOException("network lost after sign-out")
                }
                true
            },
            isPermanentFailure = { false },
        )
        assertEquals(GuestWriteResult.SessionChanged(500, 501), result)
    }

    @Test
    fun initialSessionMismatch_sendsNothing() = runTest {
        var sent = false
        val result = GuestWriteBatchCoordinator.write(
            items = items(2), requireSession = verify { other },
            writeBatch = { sent = true; true },
            isPermanentFailure = { true },
        )
        assertEquals(GuestWriteResult.SessionChanged(0, 2), result)
        assertFalse(sent)
    }

    @Test
    fun sessionChangesAfterLastConfirmation_notClaimedComplete() = runTest {
        var signedIn = target
        val result = GuestWriteBatchCoordinator.write(
            items = items(2), requireSession = verify { signedIn },
            writeBatch = { signedIn = other; true },
            isPermanentFailure = { true },
        )
        assertEquals(GuestWriteResult.SessionChanged(2, 2), result)
    }
}
