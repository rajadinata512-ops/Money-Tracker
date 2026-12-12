package com.example.moneytracker.data.repository

import com.example.moneytracker.domain.GuestTransferSnapshot
import com.example.moneytracker.domain.GuestTransferItem
import com.example.moneytracker.domain.GuestTransferPlan
import kotlinx.coroutines.CancellationException
import com.example.moneytracker.domain.PendingGuestTransfer
import com.example.moneytracker.data.local.StoreSaveResult

/**
 * Menyalin transaksi akun tamu ke akun yang sudah terdaftar (Tahap 8, B05).
 * Antarmuka supaya alurnya bisa diganti/diuji tanpa Firebase.
 */
interface GuestTransactionTransfer {
    /**
     * Baca semua transaksi [guestUid]. Harus dipanggil SAAT MASIH login sebagai tamu.
     * @throws SessionChangedException jika yang login bukan [guestUid].
     */
    suspend fun readGuestTransactions(guestUid: String): GuestTransferSnapshot

    /**
     * Tulis [snapshot] ke [targetUid] dengan ID dokumen lama (idempoten).
     * Harus dipanggil SETELAH login ke akun tujuan. Tidak melempar untuk
     * kegagalan tulis; hasilnya dibedakan lewat [GuestWriteResult].
     * @throws SessionChangedException jika yang login bukan [targetUid].
     */
    suspend fun writeToAccount(targetUid: String, snapshot: GuestTransferSnapshot): GuestWriteResult

    /**
     * Implementasi bawaan menolak transfer (fail-closed). Implementasi
     * Firestore HARUS override untuk menggunakan conditional create + WAL.
     * Adapter unit test lama boleh override dengan simulasi sendiri.
     */
    suspend fun writeSafely(
        targetUid: String,
        record: PendingGuestTransfer,
        checkpoint: suspend (PendingGuestTransfer) -> StoreSaveResult,
    ): GuestWriteResult = GuestWriteResult.Failed(
        confirmedItems = record.progress.confirmedIds.size, total = record.count, permanent = true,
    )
}

/** Hasil menulis transaksi tamu ke akun tujuan (Tahap 8 final fix). */
sealed interface GuestWriteResult {
    /** SEMUA batch sudah dikonfirmasi server. Satu-satunya hasil yang boleh disebut "berhasil". */
    data object Confirmed : GuestWriteResult

    /**
     * Batas waktu habis pada satu transaction Firestore. Tugas server mungkin
     * masih berjalan, tetapi konfirmasi belum diterima. ID sudah tercatat
     * attempted dalam WAL agar tidak dibuat lagi setelah edit/hapus pengguna.
     * Batch sesudahnya tidak dikirim dan status ini bukan sukses.
     * @property confirmedItems transaksi yang SUDAH dikonfirmasi server.
     */
    data class NotConfirmed(val confirmedItems: Int, val total: Int) : GuestWriteResult

    /**
     * Server menolak salah satu batch. Batch sebelumnya mungkin sudah tersalin.
     * @property permanent `true` = bukan masalah jaringan (mis. izin ditolak).
     */
    data class Failed(val confirmedItems: Int, val total: Int, val permanent: Boolean) : GuestWriteResult

    /** ID bentrok atau write ambigu; perlu peninjauan, tidak diklaim selesai. */
    data class NeedsReview(
        val confirmedItems: Int, val total: Int, val existingItems: Int, val uncertainItems: Int,
    ) : GuestWriteResult

    /** WAL / checkpoint gagal disimpan, operasi tidak diulang secara destruktif. */
    data class CheckpointFailed(
        val confirmedItems: Int, val total: Int, val permanent: Boolean,
        val tempCleaned: Boolean = true,
    ) : GuestWriteResult

    /** Sesi berganti; jumlah batch SEBELUM perubahan tetap dipertahankan. */
    data class SessionChanged(val confirmedItems: Int, val total: Int) : GuestWriteResult
}

/**
 * Koordinator murni Kotlin, dipakai repository Firestore sungguhan dan unit
 * test. Semua langkah yang bisa gagal (validasi sesi, membuat batch, commit,
 * konfirmasi) berada DI DALAM penanganan per-batch.
 */
object GuestWriteBatchCoordinator {
    suspend fun write(
        items: List<GuestTransferItem>,
        requireSession: () -> Unit,
        writeBatch: suspend (List<GuestTransferItem>) -> Boolean,
        isPermanentFailure: (Exception) -> Boolean,
    ): GuestWriteResult {
        val total = items.size
        var confirmedItems = 0
        try {
            requireSession()
        } catch (e: SessionChangedException) {
            return GuestWriteResult.SessionChanged(0, total)
        }
        for (batchItems in GuestTransferPlan.batches(items)) {
            try {
                requireSession()
                // false = timeout: commit mungkin masih antre di Firestore,
                // tetapi belum ada konfirmasi untuk batch INI.
                if (!writeBatch(batchItems)) {
                    // Timeout bisa bersamaan dengan perubahan akun. Pastikan
                    // status sesi tetap akurat tanpa mengubah jumlah konfirmasi.
                    requireSession()
                    return GuestWriteResult.NotConfirmed(confirmedItems, total)
                }
                // await commit sudah selesai: batch INI benar-benar dikonfirmasi.
                confirmedItems += batchItems.size
                // Setelah konfirmasi terakhir tetap periksa apakah akun berubah.
                requireSession()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SessionChangedException) {
                return GuestWriteResult.SessionChanged(confirmedItems, total)
            } catch (e: Exception) {
                // Jika kegagalan Firestore terjadi karena sesi berganti,
                // jangan samakan dengan penolakan data permanen.
                try {
                    requireSession()
                } catch (_: SessionChangedException) {
                    return GuestWriteResult.SessionChanged(confirmedItems, total)
                }
                return GuestWriteResult.Failed(confirmedItems, total, isPermanentFailure(e))
            }
        }
        return GuestWriteResult.Confirmed
    }
}

/**
 * Gagal membaca transaksi tamu. Pindah akun DIBATALKAN.
 * @property permissionDenied izin ditolak / belum login (bukan masalah jaringan).
 */
class GuestReadException(val permissionDenied: Boolean, cause: Throwable? = null) :
    Exception("Gagal membaca transaksi tamu", cause)
