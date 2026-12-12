package com.example.moneytracker.data.local

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.domain.GuestTransferPlan
import com.example.moneytracker.domain.PendingGuestTransfer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.AtomicMoveNotSupportedException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import java.time.Instant

/**
 * Tahap 8 final polish: jenis-jenis kegagalan penyimpanan salinan
 * terenkripsi. Penyimpanan SUNGGUHAN (file + AES-256-GCM); kegagalan dibuat
 * dengan cara nyata:
 * - I/O baca / hapus gagal : `pending.bin` dijadikan FOLDER berisi file
 *   (tidak bisa dibaca sebagai file & tidak bisa dihapus dengan delete biasa).
 * - Tulis gagal            : `pending.bin.tmp` dijadikan folder berisi file.
 * - Keystore bermasalah    : [TestKeys.keystoreDown].
 * - Kunci hilang           : [TestKeys.key] = `null`.
 * - Ciphertext rusak       : satu byte dibalik.
 */
class GuestTransferStoreTest {

    private lateinit var dir: File
    private lateinit var file: File
    private lateinit var keys: TestKeys
    private lateinit var store: EncryptedFileTransferStore

    private fun record(target: String? = "target-A", label: String = "a@b.com") = PendingGuestTransfer(
        guestUid = "guest-1",
        targetUid = target,
        targetLabel = label,
        targetEmail = "a@b.com",
        createdAtMillis = 7L,
        snapshot = GuestTransferPlan.prepare(
            "guest-1",
            listOf(TransactionModel("t1", "Kopi", 20_000, Instant.parse("2026-12-01T00:00:00Z"), TransactionType.EXPENSE, "Makanan")),
        ),
    )

    /** Membuat [path] menjadi folder berisi satu file. */
    private fun blockWithDirectory(path: File) {
        path.delete()
        path.mkdirs()
        File(path, "isi").writeText("x")
    }

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("store").toFile()
        file = File(dir, EncryptedFileTransferStore.FILE_NAME)
        keys = TestKeys()
        store = EncryptedFileTransferStore(file, AesGcmSnapshotCipher(keys))
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    // Audit #1: file tidak ditemukan
    @Test
    fun load_missingFile_isMissing() = runTest {
        assertEquals(StoreLoadResult.Missing, store.load())
    }

    @Test
    fun saveThenLoad_roundTrip_noTempLeft() = runTest {
        assertEquals(StoreSaveResult.Saved, store.save(record()))
        assertEquals(StoreLoadResult.Found(record()), store.load())
        assertFalse(File(dir, "pending.bin.tmp").exists())
    }

    // Audit #2: IOException saat membaca -> sementara, file TIDAK dihapus
    @Test
    fun load_ioError_isTemporary_andKeepsFile() = runTest {
        blockWithDirectory(file)
        assertEquals(StoreLoadResult.Unavailable(TemporaryStoreProblem.IO), store.load())
        assertTrue(file.exists())
        assertTrue(File(file, "isi").exists())
    }

    // Audit #3: Keystore gagal sementara -> file TIDAK dihapus, pulih setelah Keystore normal
    @Test
    fun load_keystoreTemporaryFailure_keepsFile_thenRecovers() = runTest {
        store.save(record())
        val before = file.readBytes()
        keys.keystoreDown = true
        assertEquals(StoreLoadResult.Unavailable(TemporaryStoreProblem.KEYSTORE), store.load())
        assertArrayEquals(before, file.readBytes())
        keys.keystoreDown = false
        assertEquals(StoreLoadResult.Found(record()), store.load())
    }

    // Audit #4: ciphertext rusak -> dilaporkan, TANPA hapus otomatis
    @Test
    fun load_corruptCiphertext_keptUntilConsent() = runTest {
        store.save(record())
        val bytes = file.readBytes()
        bytes[bytes.size - 5] = (bytes[bytes.size - 5].toInt() xor 0x01).toByte()
        file.writeBytes(bytes)
        assertEquals(StoreLoadResult.Corrupted(PermanentStoreProblem.AUTHENTICATION_FAILED, deleted = false), store.load())
        assertTrue(file.exists())
    }

    @Test
    fun load_otherKey_isAuthenticationFailure() = runTest {
        store.save(record())
        keys.key = TestKeys.newKey()
        assertEquals(StoreLoadResult.Corrupted(PermanentStoreProblem.AUTHENTICATION_FAILED, deleted = false), store.load())
    }

    @Test
    fun load_unknownHeader_isBadFormat() = runTest {
        file.writeBytes(byteArrayOf(9, 12, 1, 2, 3))
        assertEquals(StoreLoadResult.Corrupted(PermanentStoreProblem.BAD_FORMAT, deleted = false), store.load())
        assertTrue(file.exists())
    }

    // Audit #5: kunci benar-benar tidak bisa dipulihkan; dekripsi TIDAK membuat kunci baru
    @Test
    fun load_keyLost_isCorrupted_andNoNewKeyCreated() = runTest {
        store.save(record())
        keys.key = null
        assertEquals(StoreLoadResult.Corrupted(PermanentStoreProblem.KEY_LOST, deleted = false), store.load())
        assertEquals(null, keys.key)
        assertTrue(file.exists())
    }

    // Audit #6: penyimpanan baru gagal -> file LAMA tetap utuh, file sementara dibersihkan
    @Test
    fun save_writeFailure_keepsOldFile() = runTest {
        store.save(record(label = "lama@b.com"))
        val temp = File(dir, "pending.bin.tmp")
        blockWithDirectory(temp)
        assertEquals(StoreSaveResult.Failed(TemporaryStoreProblem.IO, tempCleaned = false), store.save(record(label = "baru@b.com")))
        assertEquals(StoreLoadResult.Found(record(label = "lama@b.com")), store.load())
    }

    @Test
    fun save_keystoreFailure_keepsOldFile_andWritesNothing() = runTest {
        store.save(record(label = "lama@b.com"))
        val before = file.readBytes()
        keys.keystoreDown = true
        assertEquals(StoreSaveResult.Failed(TemporaryStoreProblem.KEYSTORE), store.save(record(label = "baru@b.com")))
        assertArrayEquals(before, file.readBytes())
        assertFalse(File(dir, "pending.bin.tmp").exists())
    }

    @Test
    fun save_keystoreUnavailable_withPreexistingTmp_reportsTmpNotCleaned() = runTest {
        assertEquals(StoreSaveResult.Saved, store.save(record(label = "lama")))
        val oldBytes = file.readBytes()
        val temp = File(dir, "pending.bin.tmp")
        temp.writeText("file sementara dari operasi lama")
        keys.keystoreDown = true
        assertEquals(
            StoreSaveResult.Failed(TemporaryStoreProblem.KEYSTORE, tempCleaned = false),
            store.save(record(label = "baru")),
        )
        assertArrayEquals(oldBytes, file.readBytes())
        assertTrue(temp.exists()) // tidak dibuang saat Keystore bermasalah
    }

    @Test
    fun save_replacesOldFileCompletely() = runTest {
        store.save(record(label = "lama@b.com"))
        store.save(record(label = "baru@b.com"))
        assertEquals(StoreLoadResult.Found(record(label = "baru@b.com")), store.load())
        assertFalse(File(dir, "pending.bin.tmp").exists())
    }

    // Audit #11: clear() gagal menghapus -> melaporkan gagal
    @Test
    fun clear_deleteFailure_returnsFalse() = runTest {
        blockWithDirectory(file)
        assertFalse(store.clear())
        assertTrue(file.exists())
    }

    @Test
    fun clear_success_verified() = runTest {
        store.save(record())
        assertTrue(store.clear())
        assertFalse(file.exists())
        assertTrue(store.clear()) // tidak ada file = sudah bersih
    }

    // Delete main sukses, temp gagal: hasil tetap false dan kedua file diperiksa.
    @Test
    fun clear_mainDeleted_butTempNotDeleted_returnsFalse() = runTest {
        store.save(record())
        val temp = File(dir, "pending.bin.tmp")
        blockWithDirectory(temp) // direktori tak kosong tidak dapat dihapus sebagai satu file
        assertFalse(store.clear())
        assertFalse(file.exists())
        assertTrue(temp.exists())
        assertTrue(File(temp, "isi").exists())
        temp.deleteRecursively()
        assertTrue(store.clear()) // retry aman, membersihkan sisa temp
    }

    @Test
    fun clear_mainNotDeleted_evenIfTempDeleted_returnsFalse() = runTest {
        blockWithDirectory(file)
        val temp = File(dir, "pending.bin.tmp")
        temp.writeText("sisa")
        assertFalse(store.clear())
        assertTrue(file.exists())
        assertFalse(temp.exists())
    }

    @Test
    fun clear_bothFilesDeleted_returnsTrue() = runTest {
        store.save(record())
        val temp = File(dir, "pending.bin.tmp")
        temp.writeText("sisa")
        assertTrue(store.clear())
        assertFalse(file.exists())
        assertFalse(temp.exists())
    }

    @Test
    fun clear_neitherFileExists_returnsTrue() = runTest {
        assertFalse(file.exists())
        assertFalse(File(dir, "pending.bin.tmp").exists())
        assertTrue(store.clear())
    }

    @Test
    fun save_tempRemainsAfterWriteFailure_cleanupFailureIsReported() = runTest {
        keys.key = TestKeys.newKey() // kunci sudah ada: gagal karena I/O, bukan kunci hilang
        val temp = File(dir, "pending.bin.tmp")
        blockWithDirectory(temp)
        assertEquals(
            StoreSaveResult.Failed(TemporaryStoreProblem.IO, tempCleaned = false),
            store.save(record()),
        )
        assertTrue(temp.exists())
        assertTrue(File(temp, "isi").exists())
        assertEquals(StoreLoadResult.StrayTemp, store.load())
    }

    @Test
    fun save_keyLost_isPermanent_doesNotReplaceOrResetKey() = runTest {
        assertEquals(StoreSaveResult.Saved, store.save(record(label = "lama")))
        val oldKey = keys.key
        val oldFile = file.readBytes()
        keys.key = null
        assertEquals(
            StoreSaveResult.PermanentFailure(PermanentStoreProblem.KEY_LOST),
            store.save(record(label = "baru")),
        )
        assertEquals(null, keys.key)
        assertArrayEquals(oldFile, file.readBytes())
        // Kunci lama dapat disediakan lagi untuk tes: bukti file tetap terbaca.
        keys.key = oldKey
        assertEquals(StoreLoadResult.Found(record(label = "lama")), store.load())
    }

    @Test
    fun save_atomicReplaceUnsupported_oldFileRemainsAndTmpRemoved() = runTest {
        store.save(record(label = "lama"))
        val oldBytes = file.readBytes()
        val withFailedMove = EncryptedFileTransferStore(
            file, AesGcmSnapshotCipher(keys),
            atomicReplace = { _, _ -> throw AtomicMoveNotSupportedException("pending.bin.tmp", "pending.bin", "unsupported") },
        )
        assertEquals(
            StoreSaveResult.Failed(TemporaryStoreProblem.IO, tempCleaned = true),
            withFailedMove.save(record(label = "baru")),
        )
        assertArrayEquals(oldBytes, file.readBytes())
        assertEquals(StoreLoadResult.Found(record(label = "lama")), store.load())
        assertFalse(File(dir, "pending.bin.tmp").exists())
    }

    @Test
    fun permanentKeystoreFailureCause_isRecognizedThroughProviderWrapper() {
        val wrapped = ProviderException("provider failed", UnrecoverableKeyException("invalidated"))
        assertTrue(wrapped.hasPermanentKeyFailure())
        assertFalse(ProviderException("temporarily busy").hasPermanentKeyFailure())
    }

    @Test
    fun save_keystoreUnavailable_isTemporary_keepsOldBytes() = runTest {
        store.save(record(label = "lama"))
        val old = file.readBytes()
        keys.keystoreDown = true
        assertEquals(
            StoreSaveResult.Failed(TemporaryStoreProblem.KEYSTORE),
            store.save(record(label = "baru")),
        )
        assertArrayEquals(old, file.readBytes())
    }

    @Test
    fun load_tempOnly_isNotMissing_andNeedsExplicitCleanup() = runTest {
        File(dir, "pending.bin.tmp").writeText("sisa")
        assertEquals(StoreLoadResult.StrayTemp, store.load())
        assertTrue(store.clear())
        assertEquals(StoreLoadResult.Missing, store.load())
    }

    @Test
    fun storedBytes_areEncrypted() = runTest {
        store.save(record())
        val text = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(text.contains("Kopi"))
        assertFalse(text.contains("guest-1"))
        assertFalse(text.contains("20000"))
    }
}
