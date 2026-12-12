package com.example.moneytracker.data.repository

import com.example.moneytracker.data.local.StoreSaveResult
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.remote.FirestorePaths
import com.example.moneytracker.data.remote.MapResult
import com.example.moneytracker.data.remote.TransactionMapper
import com.example.moneytracker.domain.FirestoreFailurePolicy
import com.example.moneytracker.domain.GuestTransferPlan
import com.example.moneytracker.domain.GuestTransferSnapshot
import com.example.moneytracker.domain.PendingGuestTransfer
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Transfer Stage 8: baca HANYA snapshot server yang tanpa pending writes.
 * Cache dapat kosong/sebagian, sehingga tidak boleh menjadi dasar keputusan
 * meninggalkan UID anonymous. Pengguna tetap boleh memilih Masuk TANPA Salin.
 *
 * Penulisan memakai transaksi Firestore online, cek existing ID sebelum set.
 * Tidak ada batch.set biasa yang dapat menimpa dokumen pada retry.
 */
class GuestTransferRepository(
    private val firestore: FirebaseFirestore,
    private val currentUid: () -> String?,
) : GuestTransactionTransfer {

    override suspend fun readGuestTransactions(guestUid: String): GuestTransferSnapshot {
        requireActiveSession(guestUid)
        val collection = firestore.collection(FirestorePaths.transactionsPath(guestUid))
        val snapshot = try {
            // Metadata query saja belum cukup untuk mengetahui semua operasi
            // offline yang pernah ditulis pada akun tamu. Tunggu hingga semua
            // penulisan yang sudah antre SEBELUM baca diakui server dahulu.
            // Timeout => tetap di akun Tamu, tanpa menggunakan cache.
            val allPriorWritesSynced = withTimeoutOrNull(READ_SERVER_TIMEOUT_MS) {
                firestore.waitForPendingWrites().await() // Task<Void> mengembalikan null meskipun sukses.
                true
            } ?: false
            if (!allPriorWritesSynced) throw GuestReadException(permissionDenied = false)
            requireActiveSession(guestUid)
            withTimeoutOrNull(READ_SERVER_TIMEOUT_MS) { collection.get(Source.SERVER).await() }
                ?: throw GuestReadException(permissionDenied = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GuestReadException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            throw GuestReadException(FirestoreFailurePolicy.isPermissionProblem(e.code.name), e)
        } catch (e: IOException) {
            throw GuestReadException(permissionDenied = false, cause = e)
        } catch (e: Exception) {
            throw GuestReadException(permissionDenied = false, cause = e)
        }
        requireActiveSession(guestUid)
        if (!GuestSnapshotReadPolicy.isSafe(
                fromCache = snapshot.metadata.isFromCache,
                hasPendingWrites = snapshot.metadata.hasPendingWrites(),
            )) {
            throw GuestReadException(permissionDenied = false)
        }
        val transactions = ArrayList<TransactionModel>(snapshot.size())
        var unreadable = 0
        for (document in snapshot.documents) {
            when (val result = TransactionMapper.fromFields(document.id, document.data.orEmpty())) {
                is MapResult.Valid -> transactions += result.transaction
                is MapResult.Skipped -> unreadable++
            }
        }
        return GuestTransferPlan.prepare(guestUid, transactions, unreadable)
    }

    /** API lama sengaja fail-closed agar tidak bisa dipakai tanpa WAL. */
    override suspend fun writeToAccount(targetUid: String, snapshot: GuestTransferSnapshot): GuestWriteResult =
        GuestWriteResult.Failed(confirmedItems = 0, total = snapshot.items.size, permanent = true)

    /**
     * Secara atomik `get` semua dokumen target lalu `set` HANYA ID yang tidak
     * ada. Firestore transaction berjalan online dan mengulang precondition
     * jika dokumen diubah bersamaan, sehingga tidak menimpa edit pengguna.
     *
     * WAL attempted disimpan SEBELUM task dibuat. Pada timeout Task mungkin
     * masih berjalan: batch berikutnya dihentikan dan ID yang telah dicoba
     * tidak pernah dibuat ulang secara otomatis.
     */
    override suspend fun writeSafely(
        targetUid: String,
        record: PendingGuestTransfer,
        checkpoint: suspend (PendingGuestTransfer) -> StoreSaveResult,
    ): GuestWriteResult = GuestSafeWriteCoordinator.transfer(
        initial = record,
        requireSession = { requireActiveSession(targetUid) },
        checkpoint = checkpoint,
        createIfAbsent = { items ->
            requireActiveSession(targetUid)
            val collection = firestore.collection(FirestorePaths.transactionsPath(targetUid))
            val references = items.map { item -> item to collection.document(item.id) }
            val task = firestore.runTransaction { transaction ->
                requireActiveSession(targetUid)
                // Semua READ harus sebelum WRITE menurut kontrak transaksi.
                val existing = references.filter { (_, ref) -> transaction.get(ref).exists() }
                    .map { (item, _) -> item.id }.toSet()
                for ((item, ref) in references) {
                    if (item.id !in existing) transaction.set(ref, TransactionMapper.toFirestoreMap(item.draft))
                }
                ConditionalCreateReport(items.map { it.id }.toSet() - existing, existing)
            }
            withTimeoutOrNull(WRITE_CONFIRM_TIMEOUT_MS) { task.await() }
        },
        permanentFailure = { error ->
            when (error) {
                is FirebaseFirestoreException -> !FirestoreFailurePolicy.isTransient(error.code.name)
                is IOException -> false
                else -> true
            }
        },
    )

    private fun requireActiveSession(uid: String) {
        if (currentUid() != uid) throw SessionChangedException()
    }

    companion object {
        const val READ_SERVER_TIMEOUT_MS = 10_000L
        const val WRITE_CONFIRM_TIMEOUT_MS = 15_000L
    }
}
