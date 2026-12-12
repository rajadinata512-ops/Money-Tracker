package com.example.moneytracker.data.local

import com.example.moneytracker.domain.GuestTransferCodec
import com.example.moneytracker.domain.PendingGuestTransfer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// ---------------------------------------------------------------------------
// Hasil penyimpanan (Tahap 8 final polish): setiap kegagalan diberi jenis,
// supaya gangguan SEMENTARA tidak pernah diperlakukan seperti kerusakan.
// ---------------------------------------------------------------------------

/** Kenapa salinan sementara tidak bisa dibaca / ditulis SAAT INI (file tetap disimpan). */
enum class TemporaryStoreProblem {
    /** B. Kegagalan I/O (baca/tulis file). */
    IO,

    /** C. Android Keystore sedang bermasalah (mis. belum siap, sibuk). */
    KEYSTORE,
}

/** Kenapa salinan sementara TERBUKTI tidak bisa dipulihkan. */
enum class PermanentStoreProblem {
    /** D. Autentikasi AES-GCM gagal: isi rusak / diubah / kunci lain. */
    AUTHENTICATION_FAILED,

    /** D. Format file tidak dikenal / JSON di dalamnya rusak. */
    BAD_FORMAT,

    /** E. Kunci enkripsi tidak ada lagi / tidak berlaku permanen. */
    KEY_LOST,
}

/** Hasil [PendingTransferStore.load]. */
sealed interface StoreLoadResult {
    /** A. Tidak ada salinan sementara. */
    data object Missing : StoreLoadResult

    data class Found(val record: PendingGuestTransfer) : StoreLoadResult

    /** File utama tidak ada, tetapi pending.bin.tmp masih tersisa. Jangan timpa tanpa persetujuan. */
    data object StrayTemp : StoreLoadResult

    /** Ada, tetapi belum bisa dibaca sekarang. File TIDAK dihapus. */
    data class Unavailable(val problem: TemporaryStoreProblem) : StoreLoadResult

    /**
     * Snapshot tidak bisa didekripsi. TIDAK dihapus otomatis: perlu persetujuan
     * eksplisit, termasuk saat kunci Android Keystore benar-benar hilang.
     * [deleted] dipertahankan untuk kompatibilitas hasil, selalu false saat load.
     */
    data class Corrupted(val problem: PermanentStoreProblem, val deleted: Boolean) : StoreLoadResult
}

/** Hasil [PendingTransferStore.save]. */
sealed interface StoreSaveResult {
    data object Saved : StoreSaveResult

    /** Gangguan sementara; [tempCleaned] false berarti pending.bin.tmp MASIH ada. */
    data class Failed(val problem: TemporaryStoreProblem, val tempCleaned: Boolean = true) : StoreSaveResult

    /** Kegagalan permanen (mis. key hilang): jangan menyarankan retry sementara. */
    data class PermanentFailure(val problem: PermanentStoreProblem) : StoreSaveResult
}

/** Penyimpanan SATU penyalinan transaksi tamu yang tertunda (Tahap 8). */
interface PendingTransferStore {
    suspend fun save(record: PendingGuestTransfer): StoreSaveResult

    suspend fun load(): StoreLoadResult

    /** @return `true` hanya jika pending.bin DAN pending.bin.tmp sudah tidak ada. */
    suspend fun clear(): Boolean
}

// ---------------------------------------------------------------------------
// Enkripsi
// ---------------------------------------------------------------------------

/** Penyedia kunci AES. Implementasi aplikasi: [AndroidKeystoreKeys]. */
interface SnapshotKeyProvider {
    /** Kunci yang sudah ada, atau `null` jika TIDAK ada (bukan karena gangguan). */
    fun existingKey(): SecretKey?

    /** Kunci yang ada, atau dibuat baru. Hanya untuk ENKRIPSI. */
    fun getOrCreateKey(): SecretKey
}

/** Kegagalan enkripsi/dekripsi yang sudah digolongkan. */
sealed class SnapshotCipherException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Keystore bermasalah SEMENTARA. */
    class KeystoreUnavailable(cause: Throwable? = null) : SnapshotCipherException("Keystore tidak tersedia", cause)

    /** Kunci tidak ada / tidak berlaku permanen. */
    class KeyLost(cause: Throwable? = null) : SnapshotCipherException("Kunci tidak dapat dipulihkan", cause)

    /** Tag GCM tidak cocok: isi rusak / diubah / kunci lain. */
    class AuthenticationFailed(cause: Throwable? = null) : SnapshotCipherException("Autentikasi data gagal", cause)

    /** Header / panjang tidak dikenal. */
    class BadFormat : SnapshotCipherException("Format tidak dikenal")
}

/** Enkripsi / dekripsi isi file. Melempar HANYA [SnapshotCipherException]. */
interface SnapshotCipher {
    /** [requireExistingKey] melarang pembuatan kunci baru jika ada snapshot lama. */
    fun encrypt(plain: ByteArray, requireExistingKey: Boolean = false): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray
}

/**
 * AES-256-GCM. Format: `[versi 1 byte][panjang IV 1 byte][IV][ciphertext + tag 16 byte]`.
 * - IV dibuat acak oleh Cipher setiap enkripsi (wajib untuk kunci Keystore).
 * - Tag GCM 128 bit: file yang diubah / dipotong / dibuka dengan kunci lain
 *   GAGAL didekripsi ([SnapshotCipherException.AuthenticationFailed]),
 *   bukan menghasilkan data salah.
 * - AAD [AAD] mengikat data ke kegunaannya.
 * - Dekripsi TIDAK pernah membuat kunci baru: kunci yang hilang dilaporkan
 *   sebagai [SnapshotCipherException.KeyLost].
 */
class AesGcmSnapshotCipher(private val keys: SnapshotKeyProvider) : SnapshotCipher {

    override fun encrypt(plain: ByteArray, requireExistingKey: Boolean): ByteArray = classify {
        val key = if (requireExistingKey) {
            keys.existingKey() ?: throw SnapshotCipherException.KeyLost()
        } else {
            keys.getOrCreateKey()
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(AAD)
        val iv = cipher.iv
        val body = cipher.doFinal(plain)
        byteArrayOf(FORMAT_VERSION, iv.size.toByte()) + iv + body
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        if (sealed.size < 2 || sealed[0] != FORMAT_VERSION) throw SnapshotCipherException.BadFormat()
        val ivLength = sealed[1].toInt() and 0xFF
        if (ivLength !in 12..16 || sealed.size < 2 + ivLength + TAG_BYTES) throw SnapshotCipherException.BadFormat()
        return classify {
            val key = keys.existingKey() ?: throw SnapshotCipherException.KeyLost()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, sealed, 2, ivLength))
            cipher.updateAAD(AAD)
            cipher.doFinal(sealed, 2 + ivLength, sealed.size - 2 - ivLength)
        }
    }

    /** Menggolongkan pengecualian JCA / Keystore. */
    private inline fun classify(block: () -> ByteArray): ByteArray = try {
        block()
    } catch (e: SnapshotCipherException) {
        throw e
    } catch (e: AEADBadTagException) {
        throw SnapshotCipherException.AuthenticationFailed(e)
    } catch (e: GeneralSecurityException) {
        // KeyPermanentlyInvalidatedException (khusus Android) = kunci tidak berlaku permanen.
        if (e.hasPermanentKeyFailure()) throw SnapshotCipherException.KeyLost(e)
        throw SnapshotCipherException.KeystoreUnavailable(e)
    } catch (e: ProviderException) {
        if (e.hasPermanentKeyFailure()) throw SnapshotCipherException.KeyLost(e)
        throw SnapshotCipherException.KeystoreUnavailable(e)
    }

    companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT_VERSION: Byte = 1
        const val TAG_BYTES = 16
        val AAD = "MoneyTracker.GuestTransfer.v1".toByteArray(Charsets.UTF_8)
    }
}

/** Periksa rantai sebab: invalidasi permanen dapat dibungkus ProviderException. */
internal fun Throwable.hasPermanentKeyFailure(): Boolean {
    var cause: Throwable? = this
    var depth = 0
    while (cause != null && depth++ < 12) {
        if (cause.javaClass.simpleName == "KeyPermanentlyInvalidatedException" ||
            cause.javaClass.simpleName == "UnrecoverableKeyException"
        ) return true
        cause = cause.cause
    }
    return false
}

// ---------------------------------------------------------------------------
// File
// ---------------------------------------------------------------------------

/**
 * File terenkripsi di penyimpanan INTERNAL aplikasi (Tahap 8).
 *
 * - Lokasi di aplikasi: `noBackupFilesDir/guest_transfer/pending.bin` —
 *   hanya bisa dibaca aplikasi ini, tidak ikut Auto Backup.
 * - Isi selalu terenkripsi [cipher]; tidak ada versi teks biasa di disk.
 * - Penggantian file (final polish):
 *   1. data dienkripsi DULU di memori;
 *   2. ditulis penuh ke `pending.bin.tmp` di folder YANG SAMA, lalu `fsync`;
 *   3. diganti dengan `Files.move(ATOMIC_MOVE)` (java.nio, API 26 = minSdk):
 *      rename atomik — pembaca melihat file lama ATAU baru, tidak pernah
 *      setengah. File lama TIDAK pernah dihapus lebih dulu;
 *   4. gagal di langkah mana pun -> file sementara dibersihkan, file lama utuh.
 *   Jika sistem file tidak mendukung pemindahan atomik, penyimpanan GAGAL
 *   (file lama tetap) — tidak jatuh ke cara yang tidak aman.
 * - Gangguan sementara dan kegagalan kunci permanen tidak menghapus file.
 *   Salinan rusak pun hanya dihapus setelah persetujuan eksplisit pengguna.
 */
class EncryptedFileTransferStore(
    private val file: File,
    private val cipher: SnapshotCipher,
    /** Seams untuk menguji kegagalan rename atomik; default selalu ATOMIC_MOVE. */
    private val atomicReplace: (File, File) -> Unit = { temp, main ->
        Files.move(temp.toPath(), main.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        Unit
    },
) : PendingTransferStore {

    private val tempFile: File get() = File(file.parentFile, file.name + TEMP_SUFFIX)

    override suspend fun save(record: PendingGuestTransfer): StoreSaveResult = withContext(Dispatchers.IO) {
        val temp = tempFile
        // Jika file utama ATAU sementara masih ada, kunci LAMA wajib dipakai.
        // Tidak pernah membuat kunci baru lalu menimpa snapshot yang tak bisa dibuka.
        val reuseKey = !Files.notExists(file.toPath()) || !Files.notExists(temp.toPath())
        val sealed = try {
            cipher.encrypt(GuestTransferCodec.encode(record), requireExistingKey = reuseKey)
        } catch (e: SnapshotCipherException.KeyLost) {
            return@withContext StoreSaveResult.PermanentFailure(PermanentStoreProblem.KEY_LOST)
        } catch (e: SnapshotCipherException.KeystoreUnavailable) {
            // Enkripsi belum menulis .tmp baru. Jika .tmp dari operasi lama
            // ternyata masih ada, JANGAN klaim telah bersih atau hapus
            // otomatis file yang mungkin masih berguna untuk pemulihan.
            return@withContext StoreSaveResult.Failed(
                TemporaryStoreProblem.KEYSTORE, tempCleaned = Files.notExists(temp.toPath()),
            )
        } catch (e: SnapshotCipherException.AuthenticationFailed) {
            return@withContext StoreSaveResult.PermanentFailure(PermanentStoreProblem.AUTHENTICATION_FAILED)
        } catch (e: SnapshotCipherException.BadFormat) {
            return@withContext StoreSaveResult.PermanentFailure(PermanentStoreProblem.BAD_FORMAT)
        }
        try {
            if (file.parentFile?.isDirectory != true && file.parentFile?.mkdirs() != true) {
                throw IOException("Direktori penyimpanan tidak bisa dibuat")
            }
            FileOutputStream(temp).use { out ->
                out.write(sealed)
                out.flush()
                out.fd.sync()
            }
            atomicReplace(temp, file)
            StoreSaveResult.Saved
        } catch (e: IOException) {
            StoreSaveResult.Failed(TemporaryStoreProblem.IO, tempCleaned = deleteOne(temp))
        } catch (e: SecurityException) {
            StoreSaveResult.Failed(TemporaryStoreProblem.IO, tempCleaned = deleteOne(temp))
        }
    }

    override suspend fun load(): StoreLoadResult = withContext(Dispatchers.IO) {
        // File sementara sendirian bukan bukti transfer sukses / hilang.
        if (Files.notExists(file.toPath())) {
            return@withContext if (Files.notExists(tempFile.toPath())) {
                StoreLoadResult.Missing
            } else {
                StoreLoadResult.StrayTemp
            }
        }
        val bytes = try {
            file.readBytes()
        } catch (e: IOException) {
            return@withContext StoreLoadResult.Unavailable(TemporaryStoreProblem.IO)
        } catch (e: SecurityException) {
            return@withContext StoreLoadResult.Unavailable(TemporaryStoreProblem.IO)
        }
        val plain = try {
            cipher.decrypt(bytes)
        } catch (e: SnapshotCipherException.KeystoreUnavailable) {
            return@withContext StoreLoadResult.Unavailable(TemporaryStoreProblem.KEYSTORE)
        } catch (e: SnapshotCipherException.KeyLost) {
            return@withContext StoreLoadResult.Corrupted(PermanentStoreProblem.KEY_LOST, deleted = false)
        } catch (e: SnapshotCipherException.AuthenticationFailed) {
            return@withContext StoreLoadResult.Corrupted(PermanentStoreProblem.AUTHENTICATION_FAILED, deleted = false)
        } catch (e: SnapshotCipherException.BadFormat) {
            return@withContext StoreLoadResult.Corrupted(PermanentStoreProblem.BAD_FORMAT, deleted = false)
        }
        try {
            StoreLoadResult.Found(GuestTransferCodec.decode(plain))
        } catch (e: IllegalArgumentException) {
            StoreLoadResult.Corrupted(PermanentStoreProblem.BAD_FORMAT, deleted = false)
        }
    }

    override suspend fun clear(): Boolean = withContext(Dispatchers.IO) { deleteBoth() }

    /** Hapus keduanya walaupun penghapusan file yang lain gagal. */
    private fun deleteBoth(): Boolean {
        val mainGone = deleteOne(file)
        val tempGone = deleteOne(tempFile)
        return mainGone && tempGone && Files.notExists(file.toPath()) && Files.notExists(tempFile.toPath())
    }

    /** `notExists` false juga ketika I/O tidak bisa membuktikan file sudah hilang. */
    private fun deleteOne(path: File): Boolean = try {
        Files.deleteIfExists(path.toPath())
        Files.notExists(path.toPath())
    } catch (e: IOException) {
        false
    } catch (e: SecurityException) {
        false
    }

    companion object {
        const val FOLDER = "guest_transfer"
        const val FILE_NAME = "pending.bin"
        const val TEMP_SUFFIX = ".tmp"
    }
}
