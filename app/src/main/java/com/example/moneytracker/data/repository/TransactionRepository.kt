package com.example.moneytracker.data.repository

import com.example.moneytracker.data.model.SkippedDocument
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionSnapshot
import com.example.moneytracker.data.remote.FirestorePaths
import com.example.moneytracker.data.remote.MapResult
import com.example.moneytracker.data.remote.TransactionMapper
import com.example.moneytracker.domain.TransactionValidator
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.asDeferred
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Satu-satunya pintu ke koleksi `users/{uid}/transactions` (Firestore).
 *
 * Padanan bagian transaksi di `firestore_service.dart`:
 * - [observeTransactions] = `getTransactionsStream` (urut `date` terbaru dulu)
 * - [submitAdd]           = `addTransaction`
 * - [submitUpdate]        = `updateTransaction`
 * - [submitDelete]        = `deleteTransaction`
 *
 * Pengaman:
 * - Setiap operasi memeriksa bahwa [uid] masih sama dengan pengguna yang
 *   sedang login ([currentUid]); jika tidak, [SessionChangedException].
 * - Fungsi tulis TIDAK menunggu server; mereka mengembalikan Deferred hasil
 *   server. Batas waktu & pelacakan "menunggu server" ada di ViewModel.
 * - Data dan ID divalidasi dengan [TransactionValidator] sebelum ditulis.
 * - ID transaksi baru dibuat sekali ([newTransactionId]) lalu dipakai ulang
 *   saat retry, sehingga `set()` yang diulang menimpa dokumen yang sama.
 *
 * @param currentUid UID pengguna yang sedang login saat ini (dari Firebase Auth).
 */
class TransactionRepository(
    private val firestore: FirebaseFirestore,
    private val currentUid: () -> String?,
) : TransactionStore {

    /**
     * Listener real-time dengan `MetadataChanges.INCLUDE`: listener juga
     * terpanggil saat HANYA metadata yang berubah, misalnya ketika penulisan
     * lokal akhirnya dikonfirmasi server (`hasPendingWrites` berubah jadi
     * false) atau saat koneksi pulih (`isFromCache` jadi false).
     *
     * Listener dilepas (`registration.remove()`) saat Flow berhenti
     * dikumpulkan, misalnya UID berganti atau logout.
     */
    override fun observeTransactions(uid: String): Flow<TransactionSnapshot> = callbackFlow {
        val registration = collection(uid)
            .orderBy(FirestorePaths.FIELD_DATE, Query.Direction.DESCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                val items = ArrayList<TransactionModel>(snapshot.size())
                val skipped = ArrayList<SkippedDocument>()
                for (document in snapshot.documents) {
                    when (
                        val result = TransactionMapper.fromFields(
                            id = document.id,
                            fields = document.data.orEmpty(),
                            hasPendingWrites = document.metadata.hasPendingWrites(),
                        )
                    ) {
                        is MapResult.Valid -> items.add(result.transaction)
                        is MapResult.Skipped -> skipped.add(SkippedDocument(document.id, result.reason))
                    }
                }
                trySend(
                    TransactionSnapshot(
                        uid = uid,
                        items = items,
                        skipped = skipped,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    ),
                )
            }
        awaitClose { registration.remove() }
    }

    override fun newTransactionId(uid: String): String = collection(uid).document().id

    override fun submitAdd(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*> {
        requireActiveSession(uid)
        TransactionValidator.requireValidDocumentId(transactionId)
        TransactionValidator.requireValid(draft)
        // set() pada ID yang sama bersifat idempoten: retry menimpa dokumen
        // yang sama, tidak membuat transaksi kedua.
        return collection(uid).document(transactionId).set(TransactionMapper.toFirestoreMap(draft)).asDeferred()
    }

    /**
     * Menimpa kelima field transaksi yang sudah ada. Memakai `update` (sama
     * dengan Flutter), sehingga gagal jika dokumennya sudah terhapus, bukan
     * diam-diam membuat dokumen baru.
     */
    override fun submitUpdate(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*> {
        requireActiveSession(uid)
        TransactionValidator.requireValidDocumentId(transactionId)
        TransactionValidator.requireValid(draft)
        return collection(uid).document(transactionId).update(TransactionMapper.toFirestoreMap(draft)).asDeferred()
    }

    override fun submitDelete(uid: String, transactionId: String): Deferred<*> {
        requireActiveSession(uid)
        TransactionValidator.requireValidDocumentId(transactionId)
        return collection(uid).document(transactionId).delete().asDeferred()
    }

    private fun collection(uid: String): CollectionReference =
        firestore.collection(FirestorePaths.transactionsPath(uid))

    private fun requireActiveSession(uid: String) {
        if (currentUid() != uid) throw SessionChangedException()
    }

    /**
     * `true` = server sudah MEMPROSES semua penulisan tertunda (termasuk yang
     * ditolak). Bukan bukti semuanya berhasil; lihat [TransactionStore.waitForPendingWrites].
     */
    override suspend fun waitForPendingWrites(timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            firestore.waitForPendingWrites().await()
            true
        } ?: false
}
