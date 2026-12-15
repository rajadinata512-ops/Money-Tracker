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
import com.google.firebase.firestore.FieldValue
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

/** Firestore transactions, isolated by current Firebase UID and listener lifecycle. */
class TransactionRepository(
    private val firestore: FirebaseFirestore,
    private val currentUid: () -> String?,
) : TransactionStore {
    override fun observeTransactions(uid: String): Flow<TransactionSnapshot> = callbackFlow {
        val registration = collection(uid)
            .orderBy(FirestorePaths.FIELD_DATE, Query.Direction.DESCENDING)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                val items = mutableListOf<TransactionModel>()
                val skipped = mutableListOf<SkippedDocument>()
                for (document in snapshot.documents) {
                    when (val result = TransactionMapper.fromFields(
                        id = document.id,
                        fields = document.data.orEmpty(),
                        hasPendingWrites = document.metadata.hasPendingWrites(),
                    )) {
                        is MapResult.Valid -> items.add(result.transaction)
                        is MapResult.Skipped -> skipped.add(SkippedDocument(document.id, result.reason))
                    }
                }
                trySend(TransactionSnapshot(
                    uid = uid,
                    items = items,
                    skipped = skipped,
                    isFromCache = snapshot.metadata.isFromCache,
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                ))
            }
        awaitClose { registration.remove() }
    }

    override fun newTransactionId(uid: String): String = collection(uid).document().id

    override fun submitAdd(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*> {
        requireActiveSession(uid)
        TransactionValidator.requireValidDocumentId(transactionId)
        TransactionValidator.requireValid(draft)
        return collection(uid).document(transactionId).set(TransactionMapper.toFirestoreMap(draft)).asDeferred()
    }

    override fun submitUpdate(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*> {
        requireActiveSession(uid)
        TransactionValidator.requireValidDocumentId(transactionId)
        TransactionValidator.requireValid(draft)
        val fields = TransactionMapper.toFirestoreMap(draft).toMutableMap()
        // Catatan yang dibersihkan pengguna jangan muncul lagi saat form dibuka.
        // Existing malformed note is deliberately LEFT UNTOUCHED when the
        // user edits other fields. Only an explicit note edit clears the flag.
        if (draft.note.isBlank() && !draft.preserveUnreadableNote) {
            fields[FirestorePaths.FIELD_NOTE] = FieldValue.delete()
        }
        return collection(uid).document(transactionId).update(fields).asDeferred()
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

    override suspend fun waitForPendingWrites(timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            firestore.waitForPendingWrites().await()
            true
        } ?: false
}
