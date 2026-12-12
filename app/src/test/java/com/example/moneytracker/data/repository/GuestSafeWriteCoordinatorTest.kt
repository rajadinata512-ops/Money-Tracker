package com.example.moneytracker.data.repository

import com.example.moneytracker.data.local.StoreSaveResult
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.domain.GuestTransferCodec
import com.example.moneytracker.domain.GuestTransferItem
import com.example.moneytracker.domain.GuestTransferSnapshot
import com.example.moneytracker.domain.PendingGuestTransfer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Simulasi Firestore server dengan map: hanya create-if-absent, tanpa fake overwrite. */
class GuestSafeWriteCoordinatorTest {
    private val target = "target-uid"
    private fun draft(title: String) = TransactionDraft(
        title, 42_000L, Instant.parse("2026-12-12T01:02:03Z"), TransactionType.EXPENSE, "Lainnya",
    )
    private fun item(i: Int) = GuestTransferItem("doc-$i", draft("Tamu-$i"))
    private fun record(size: Int) = PendingGuestTransfer(
        "guest-uid", target, "target@example.com", "target@example.com", 7L,
        GuestTransferSnapshot("guest-uid", (1..size).map(::item), 0),
    )
    private class Harness(initial: PendingGuestTransfer) {
        var disk: PendingGuestTransfer = initial
        val server = LinkedHashMap<String, TransactionDraft>()
        val submitted = ArrayList<List<String>>()
        var active = true
        var commitCalls = 0
        var scripted: (suspend (List<GuestTransferItem>) -> ConditionalCreateReport?)? = null
        var checkpointCount = 0
        var failCheckpoint: Int? = null

        suspend fun send(): GuestWriteResult = GuestSafeWriteCoordinator.transfer(
            initial = GuestTransferCodec.decode(GuestTransferCodec.encode(disk)),
            requireSession = { if (!active) throw SessionChangedException() },
            checkpoint = { value ->
                checkpointCount++
                if (checkpointCount == failCheckpoint) {
                    StoreSaveResult.Failed(com.example.moneytracker.data.local.TemporaryStoreProblem.IO)
                } else {
                    disk = GuestTransferCodec.decode(GuestTransferCodec.encode(value))
                    StoreSaveResult.Saved
                }
            },
            createIfAbsent = { items ->
                submitted += items.map { it.id }
                commitCalls++
                if (scripted != null) scripted!!.invoke(items) else run {
                    val exists = items.filter { server.containsKey(it.id) }.map { it.id }.toSet()
                    for (value in items) if (value.id !in exists) server[value.id] = value.draft
                    ConditionalCreateReport(items.map { it.id }.toSet() - exists, exists)
                }
            },
            permanentFailure = { false },
        )
    }

    @Test fun retryAfterTargetEdited_neverOverwritesConfirmed() = runTest {
        val h = Harness(record(2))
        assertEquals(GuestWriteResult.Confirmed, h.send())
        h.server["doc-1"] = draft("DIUBAH PENGGUNA")
        assertEquals(GuestWriteResult.Confirmed, h.send())
        assertEquals("DIUBAH PENGGUNA", h.server["doc-1"]?.title)
        assertEquals(1, h.commitCalls)
        assertEquals(2, h.disk.progress.confirmedIds.size)
    }

    @Test fun retryAfterTargetDeleted_doesNotResurrect() = runTest {
        val h = Harness(record(2))
        assertEquals(GuestWriteResult.Confirmed, h.send())
        h.server.remove("doc-2")
        assertEquals(GuestWriteResult.Confirmed, h.send()) // tidak butuh tulis lagi; hanya cleanup
        assertFalse(h.server.containsKey("doc-2"))
        assertEquals(1, h.commitCalls)
    }

    @Test fun existingSameIdDifferentContent_neverOverwrites() = runTest {
        val h = Harness(record(2))
        h.server["doc-1"] = draft("MILIK AKUN TUJUAN")
        val result = h.send() as GuestWriteResult.NeedsReview
        assertEquals(1, result.confirmedItems)
        assertEquals(1, result.existingItems)
        assertEquals(0, result.uncertainItems)
        assertEquals("MILIK AKUN TUJUAN", h.server["doc-1"]?.title)
        assertEquals(2, h.server.size)
        assertEquals(GuestWriteResult.NeedsReview(1, 2, 1, 0), h.send())
        assertEquals(1, h.commitCalls)
    }

    @Test fun sameIdEvenSameFields_isConflictNotEvidenceOfMigration() = runTest {
        val h = Harness(record(1))
        h.server["doc-1"] = item(1).draft
        assertEquals(GuestWriteResult.NeedsReview(0, 1, 1, 0), h.send())
        assertEquals(0, h.disk.progress.confirmedIds.size)
    }

    @Test fun appClosedAfterFirstConfirmedBatch_restores500AndOnlySendsRemainder() = runTest {
        val h = Harness(record(501))
        h.scripted = { items ->
            if (h.commitCalls == 2) throw CancellationException("aplikasi berhenti")
            items.forEach { h.server[it.id] = it.draft }
            ConditionalCreateReport(items.map { it.id }.toSet(), emptySet())
        }
        try { h.send(); error("cancellation wajib diteruskan") } catch (_: CancellationException) { }
        assertEquals(500, h.disk.progress.confirmedIds.size)
        assertEquals(501, h.disk.progress.attemptedIds.size) // batch 2 WAL sebelum cancellation
        h.scripted = null
        // batch 2 tidak dapat dibedakan dari commit-then-delete => tidak auto replay.
        assertEquals(GuestWriteResult.NeedsReview(500, 501, 0, 1), h.send())
        assertEquals(500, h.server.size)
        assertEquals(2, h.commitCalls)
    }

    @Test fun crashAfterConfirmedFirstBatchBeforeSendingSecond_isRecoverable() = runTest {
        val h = Harness(record(501))
        h.scripted = { items ->
            items.forEach { h.server[it.id] = it.draft }
            ConditionalCreateReport(items.map { it.id }.toSet(), emptySet())
        }
        // Siapkan keadaan disk yang persis terjadi setelah batch pertama,
        // sebelum batch kedua ditandai attempted.
        val onlyFirst = Harness(record(500))
        assertEquals(GuestWriteResult.Confirmed, onlyFirst.send())
        h.disk = h.disk.copy(progress = onlyFirst.disk.progress)
        h.server.putAll(onlyFirst.server)
        assertEquals(GuestWriteResult.Confirmed, h.send())
        assertEquals(501, h.server.size)
        assertEquals(listOf("doc-501"), h.submitted.single())
    }

    @Test fun secondBatchTimedOut_keepsFirstConfirmedAndDoesNotAutoReplay() = runTest {
        val h = Harness(record(501))
        h.scripted = { items ->
            if (h.commitCalls == 2) null else {
                items.forEach { h.server[it.id] = it.draft }
                ConditionalCreateReport(items.map { it.id }.toSet(), emptySet())
            }
        }
        assertEquals(GuestWriteResult.NotConfirmed(500, 501), h.send())
        assertEquals(500, h.disk.progress.confirmedIds.size)
        assertEquals(501, h.disk.progress.attemptedIds.size)
        assertEquals(GuestWriteResult.NeedsReview(500, 501, 0, 1), h.send())
        assertEquals(2, h.commitCalls)
    }

    @Test fun sessionChangesAfterBatch1_preservesCountAndDoesNotSendBatch2() = runTest {
        val h = Harness(record(501))
        h.scripted = { items ->
            items.forEach { h.server[it.id] = it.draft }
            h.active = false
            ConditionalCreateReport(items.map { it.id }.toSet(), emptySet())
        }
        val outcome = h.send() as GuestWriteResult.SessionChanged
        assertEquals(500, outcome.confirmedItems)
        assertEquals(1, h.commitCalls)
        assertEquals(500, h.disk.progress.confirmedIds.size)
        h.active = true
        h.scripted = null
        assertEquals(GuestWriteResult.Confirmed, h.send())
        assertEquals(501, h.server.size)
    }

    @Test fun failedCheckpointBeforeSend_neverWritesServer() = runTest {
        val h = Harness(record(1))
        h.failCheckpoint = 1
        val result = h.send() as GuestWriteResult.CheckpointFailed
        assertFalse(result.permanent)
        assertEquals(0, result.confirmedItems)
        assertEquals(0, h.commitCalls)
        assertEquals(0, h.disk.progress.attemptedIds.size)
    }

    @Test fun checkpointFailsAfterCommit_restartDoesNotOverwriteUserEdit() = runTest {
        val h = Harness(record(1))
        h.failCheckpoint = 2
        val result = h.send() as GuestWriteResult.CheckpointFailed
        assertEquals(0, result.confirmedItems) // belum durable, konservatif
        assertEquals(1, h.disk.progress.uncertainIds.size)
        h.server["doc-1"] = draft("SUDAH DIEDIT")
        h.failCheckpoint = null
        assertEquals(GuestWriteResult.NeedsReview(0, 1, 0, 1), h.send())
        assertEquals("SUDAH DIEDIT", h.server["doc-1"]?.title)
        assertEquals(1, h.commitCalls)
    }

    private fun asLegacyV1(record: PendingGuestTransfer): PendingGuestTransfer {
        val encoded = String(GuestTransferCodec.encode(record), Charsets.UTF_8)
        require(encoded.contains("\"v\":2"))
        return GuestTransferCodec.decode(encoded.replaceFirst("\"v\":2", "\"v\":1").toByteArray())
    }

    @Test fun oldV1BoundFile_doesNotResurrectPreviouslyDeletedTransaction() = runTest {
        val legacy = asLegacyV1(record(2))
        assertEquals(2, legacy.progress.uncertainIds.size)
        val h = Harness(legacy)
        // Pada versi lama doc-1 mungkin telah berhasil lalu sengaja dihapus.
        assertEquals(GuestWriteResult.NeedsReview(0, 2, 0, 2), h.send())
        assertEquals(0, h.commitCalls)
        assertTrue(h.server.isEmpty())
    }

    @Test fun oldV1UnboundFile_stillCanBindSafely_beforeAnyWrites() {
        val legacy = asLegacyV1(record(2).copy(targetUid = null))
        assertTrue(legacy.progress.attemptedIds.isEmpty())
        assertTrue(legacy.progress.uncertainIds.isEmpty())
    }

    @Test fun timeoutThenUserDeleted_neverRecreates() = runTest {
        val h = Harness(record(1))
        h.scripted = { values ->
            values.forEach { h.server[it.id] = it.draft } // commit sukses, ack hilang
            null
        }
        assertTrue(h.send() is GuestWriteResult.NotConfirmed)
        h.server.remove("doc-1")
        assertEquals(GuestWriteResult.NeedsReview(0, 1, 0, 1), h.send())
        assertFalse(h.server.containsKey("doc-1"))
    }
}
