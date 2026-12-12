package com.example.moneytracker.data.repository

import com.example.moneytracker.data.local.StoreSaveResult
import com.example.moneytracker.domain.GuestTransferItem
import com.example.moneytracker.domain.GuestTransferPlan
import com.example.moneytracker.domain.PendingGuestTransfer
import kotlinx.coroutines.CancellationException

/** Hasil transaction server untuk dokumen yang belum pernah dicoba. */
data class ConditionalCreateReport(val createdIds: Set<String>, val existingIds: Set<String>)

/**
 * Koordinator penyalinan aman, terpisah dari SDK Firebase agar bisa diuji.
 *
 * WAR: simpan `attempted` SEBELUM pemanggilan server. Jika aplikasi mati setelah
 * commit tetapi sebelum checkpoint `confirmed`, dokumen itu dianggap tidak
 * pasti dan tidak pernah di-create ulang otomatis. Tanpa tombstone/server
 * journal (yang memerlukan perubahan Rules/schema), tidak mungkin membedakan
 * commit sukses-lalu-dihapus dari commit yang tidak pernah terjadi.
 */
object GuestSafeWriteCoordinator {
    suspend fun transfer(
        initial: PendingGuestTransfer,
        requireSession: () -> Unit,
        checkpoint: suspend (PendingGuestTransfer) -> StoreSaveResult,
        createIfAbsent: suspend (List<GuestTransferItem>) -> ConditionalCreateReport?,
        permanentFailure: (Exception) -> Boolean,
    ): GuestWriteResult {
        val total = initial.count
        var record = initial
        fun count() = record.progress.confirmedIds.size

        // Jangan lanjut jika snapshot/record bukan dari keadaan valid.
        try {
            requireSession()
        } catch (_: SessionChangedException) {
            return GuestWriteResult.SessionChanged(count(), total)
        }

        // Hanya ID yang BELUM pernah dikirim. Yang sudah dikonfirmasi, diedit,
        // dihapus, atau tidak pasti sama sekali tidak dikirim ulang.
        val notAttempted = initial.snapshot.items.filter { it.id !in initial.progress.attemptedIds }
        for (batch in GuestTransferPlan.batches(notAttempted)) {
            try {
                requireSession()
                val attempted = record.copy(progress = record.progress.copy(
                    attemptedIds = record.progress.attemptedIds + batch.map { it.id },
                ))
                when (val saved = checkpoint(attempted)) {
                    StoreSaveResult.Saved -> record = attempted
                    is StoreSaveResult.Failed -> return GuestWriteResult.CheckpointFailed(
                        count(), total, permanent = false, tempCleaned = saved.tempCleaned,
                    )
                    is StoreSaveResult.PermanentFailure -> return GuestWriteResult.CheckpointFailed(
                        count(), total, permanent = true,
                    )
                }
                requireSession()
                // Null = timeout. Task Firebase mungkin masih berjalan di
                // belakang; ID pre-marked tidak boleh dikirim ulang.
                val report = createIfAbsent(batch) ?: return GuestWriteResult.NotConfirmed(count(), total)
                val ids = batch.map { it.id }.toSet()
                require(report.createdIds.intersect(report.existingIds).isEmpty() &&
                    report.createdIds + report.existingIds == ids) {
                    "Laporan transaksi bersyarat tidak konsisten"
                }
                val finished = record.copy(progress = record.progress.copy(
                    confirmedIds = record.progress.confirmedIds + report.createdIds,
                    conflictIds = record.progress.conflictIds + report.existingIds,
                ))
                // Bila server sudah commit tetapi checkpoint baru gagal, WAL
                // `attempted` tetap aman di disk; jangan replay dokumen itu.
                when (val saved = checkpoint(finished)) {
                    StoreSaveResult.Saved -> record = finished
                    is StoreSaveResult.Failed -> return GuestWriteResult.CheckpointFailed(
                        count(), total, permanent = false, tempCleaned = saved.tempCleaned,
                    )
                    is StoreSaveResult.PermanentFailure -> return GuestWriteResult.CheckpointFailed(
                        count(), total, permanent = true,
                    )
                }
                requireSession()
            } catch (e: CancellationException) {
                throw e
            } catch (_: SessionChangedException) {
                return GuestWriteResult.SessionChanged(count(), total)
            } catch (e: Exception) {
                try { requireSession() } catch (_: SessionChangedException) {
                    return GuestWriteResult.SessionChanged(count(), total)
                }
                return GuestWriteResult.Failed(count(), total, permanentFailure(e))
            }
        }
        val progress = record.progress
        return if (progress.confirmedIds.size == total) {
            GuestWriteResult.Confirmed
        } else {
            GuestWriteResult.NeedsReview(
                confirmedItems = count(), total = total,
                existingItems = progress.conflictIds.size,
                uncertainItems = progress.uncertainIds.size,
            )
        }
    }
}
