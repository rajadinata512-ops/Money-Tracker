package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Perubahan catatan tidak mengubah versi codec dan perlindungan WAL lama. */
class GuestTransferNoteCodecTest {
    private val note = "Subtotal: Rp50.000\nPajak: Rp5.000\nGrand Total: Rp55.000"
    private val whenPurchased = Instant.parse("2026-06-29T14:51:00Z")
    private fun record() = PendingGuestTransfer(
        guestUid = "guest-x", targetUid = "account-y", targetLabel = "akun tujuan",
        targetEmail = "test@example.com", createdAtMillis = 44L,
        snapshot = GuestTransferPlan.prepare("guest-x", listOf(TransactionModel(
            "tx-1", "Burger Bangor", 55_000L, whenPurchased,
            TransactionType.EXPENSE, "Makanan", note = note,
        ))),
        progress = GuestTransferProgress(attemptedIds = setOf("tx-1"), confirmedIds = setOf("tx-1")),
    )

    @Test fun v2RoundTripRetainsNoteAndCheckpoint() {
        val actual = GuestTransferCodec.decode(GuestTransferCodec.encode(record()))
        assertEquals(2L, GuestTransferCodec.VERSION)
        assertEquals(note, actual.snapshot.items.single().draft.note)
        assertEquals(record().progress, actual.progress)
        assertEquals("account-y", actual.targetUid)
    }

    @Test fun oldV1WithoutNoteStillDecodesConservatively() {
        val legacy = """{"v":1,"guestUid":"guest-x","targetUid":"account-y","targetLabel":"akun tujuan","targetEmail":"test@example.com","createdAt":44,"skipped":0,"items":[{"id":"tx-1","title":"Burger Bangor","amount":55000,"sec":1782763860,"nano":0,"type":"expense","category":"Makanan"}]}"""
        val restored = GuestTransferCodec.decode(legacy.toByteArray())
        assertEquals("", restored.snapshot.items.single().draft.note)
        assertTrue("tx-1" in restored.progress.uncertainIds) // terikat: jangan replay otomatis
    }

    @Test fun oldUnboundV1HasNoAttemptedIds() {
        val legacy = """{"v":1,"guestUid":"guest-x","targetUid":null,"targetLabel":"akun tujuan","targetEmail":"test@example.com","createdAt":44,"skipped":0,"items":[{"id":"tx-1","title":"Burger Bangor","amount":55000,"sec":1782763860,"nano":0,"type":"expense","category":"Makanan"}]}"""
        val restored = GuestTransferCodec.decode(legacy.toByteArray())
        assertTrue(restored.progress.attemptedIds.isEmpty())
        assertEquals("", restored.snapshot.items.single().draft.note)
    }
}
