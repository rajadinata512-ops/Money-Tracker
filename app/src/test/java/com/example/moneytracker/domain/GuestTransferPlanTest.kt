package com.example.moneytracker.domain

import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GuestTransferPlanTest {

    private val date = Instant.parse("2026-12-10T03:00:00Z")

    private fun tx(id: String, amount: Long = 10_000, title: String = "Makan", category: String = "Makanan") =
        TransactionModel(id, title, amount, date, TransactionType.EXPENSE, category)

    @Test
    fun prepare_keepsOldIdsAndContent() {
        val snapshot = GuestTransferPlan.prepare("guest-1", listOf(tx("a1"), tx("b2", amount = 25_000)))
        assertEquals(listOf("a1", "b2"), snapshot.items.map { it.id })
        assertEquals(25_000L, snapshot.items[1].draft.amount)
        assertEquals(date, snapshot.items[0].draft.date)
        assertEquals("Makanan", snapshot.items[0].draft.category)
        assertEquals(0, snapshot.skippedCount)
    }

    @Test
    fun prepare_dropsInvalidAndDuplicate_andCountsThem() {
        val snapshot = GuestTransferPlan.prepare(
            guestUid = "guest-1",
            transactions = listOf(
                tx("ok"),
                tx("nol", amount = 0), // nominal tidak sah
                tx("judul", title = "baris\nbaru"), // judul tidak sah
                tx("bad/id"), // ID tidak sah (garis miring)
                tx("ok"), // ID ganda
            ),
            unreadableCount = 2, // dokumen rusak saat dibaca
        )
        assertEquals(listOf("ok"), snapshot.items.map { it.id })
        // 4 tidak lolos validasi + 2 tidak terbaca = 6.
        assertEquals(6, snapshot.skippedCount)
    }

    @Test
    fun prepare_empty() {
        val snapshot = GuestTransferPlan.prepare("guest-1", emptyList())
        assertTrue(snapshot.isEmpty)
        assertEquals(0, snapshot.skippedCount)
    }

    @Test
    fun batches_max500Writes() {
        val items = GuestTransferPlan.prepare("g", (1..1001).map { tx("id$it") }).items
        val batches = GuestTransferPlan.batches(items)
        // 1001 = 500 + 500 + 1 (batas WriteBatch Firestore 500 operasi).
        assertEquals(listOf(500, 500, 1), batches.map { it.size })
        assertEquals(items, batches.flatten())
        assertEquals(emptyList<List<GuestTransferItem>>(), GuestTransferPlan.batches(emptyList()))
        assertEquals(listOf(500), GuestTransferPlan.batches(items.take(500)).map { it.size })
    }

    @Test
    fun completedMessage_onlyAfterConfirmation() {
        assertEquals(
            "Berhasil masuk ke a@b.com. 3 transaksi tamu sudah tersalin ke akun ini.",
            GuestTransferPlan.completedMessage("a@b.com", copied = 3, skipped = 0),
        )
        assertTrue(GuestTransferPlan.completedMessage("a@b.com", 3, 2).endsWith("2 data tamu rusak tidak ikut disalin."))
        assertTrue(GuestTransferPlan.completedMessage("a@b.com", 0, 0).contains("Tidak ada transaksi tamu"))
    }

    @Test
    fun pendingMessages_neverCallConfirmedItemsFailed() {
        val notConfirmed = GuestTransferPlan.pendingMessage(PendingTransferStatus.NOT_CONFIRMED, 1001, 500, "a@b.com")
        assertTrue(notConfirmed.contains("belum dapat dikonfirmasi"))
        assertTrue(notConfirmed.contains("500 dari 1001 sudah dikonfirmasi"))
        assertFalse(notConfirmed.contains("berhasil disalin ke akun ini"))

        // Batch pertama (500) berhasil, batch kedua gagal: 500 TIDAK disebut gagal.
        val partial = GuestTransferPlan.pendingMessage(PendingTransferStatus.INCOMPLETE, 1001, 500, "a@b.com")
        assertTrue(partial.startsWith("Penyalinan transaksi belum selesai."))
        assertTrue(partial.contains("500 dari 1001 transaksi sudah dikonfirmasi tersalin"))
        assertFalse(partial.contains("gagal disalin"))

        val unknown = GuestTransferPlan.pendingMessage(PendingTransferStatus.INCOMPLETE, 3, 0, "a@b.com")
        assertEquals(
            "Penyalinan transaksi belum selesai. Sebagian transaksi mungkin sudah berhasil disalin. " +
                "Periksa koneksi internet dan pilih Coba Lagi untuk melanjutkan.",
            unknown,
        )
        assertTrue(GuestTransferPlan.pendingMessage(PendingTransferStatus.REJECTED, 3, 0, "x").contains("bukan masalah koneksi"))
        assertTrue(GuestTransferPlan.pendingMessage(PendingTransferStatus.RESUMABLE, 3, 0, "x").contains("Lanjutkan sekarang?"))
    }

    @Test
    fun snapshotToString_hidesTransactionContent() {
        val text = GuestTransferPlan.prepare("guest-uid-123456", listOf(tx("a1", title = "Gaji rahasia"))).toString()
        assertFalse(text.contains("Gaji rahasia"))
        assertFalse(text.contains("guest-uid-123456"))
        assertTrue(text.contains("items=1"))
    }

    // ------------------------------------------------------------ avatar profil

    @Test
    fun accountTitle_fallbacks() {
        fun user(name: String?, email: String?, guest: Boolean = false) = SessionUser("u", email, guest, displayName = name)
        assertEquals("Balqis", ProfileLabels.accountTitle(user("Balqis", "b@x.com"))) // nama normal
        assertEquals("b@x.com", ProfileLabels.accountTitle(user(null, "b@x.com"))) // nama null
        assertEquals("b@x.com", ProfileLabels.accountTitle(user("", "b@x.com"))) // nama kosong
        assertEquals("b@x.com", ProfileLabels.accountTitle(user("   ", "b@x.com"))) // nama spasi
        assertEquals("-", ProfileLabels.accountTitle(user(null, null))) // tanpa nama & email
        assertEquals("-", ProfileLabels.accountTitle(user(" ", " ")))
        assertEquals("Pengguna Tamu", ProfileLabels.accountTitle(user(null, null, guest = true)))
        // Baris email kedua hanya jika judulnya nama.
        assertEquals("b@x.com", ProfileLabels.secondaryEmail(user("Balqis", "b@x.com")))
        assertNull(ProfileLabels.secondaryEmail(user(" ", "b@x.com")))
    }

    @Test
    fun avatarInitial_fromNameOrEmail_noneForGuest() {
        assertEquals("B", ProfileLabels.avatarInitial(SessionUser("u", "balqis@x.com", false, displayName = "balqis fadhilah")))
        assertEquals("K", ProfileLabels.avatarInitial(SessionUser("u", "kartika@x.com", false)))
        assertEquals("K", ProfileLabels.avatarInitial(SessionUser("u", "kartika@x.com", false, displayName = "  ")))
        assertNull(ProfileLabels.avatarInitial(SessionUser("u", null, isAnonymous = true)))
        assertNull(ProfileLabels.avatarInitial(SessionUser("u", null, isAnonymous = false)))
    }
}
