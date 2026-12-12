package com.example.moneytracker.data.repository

import com.example.moneytracker.data.local.PendingTransferStore
import com.example.moneytracker.data.local.PermanentStoreProblem
import com.example.moneytracker.data.local.StoreLoadResult
import com.example.moneytracker.data.local.StoreSaveResult
import com.example.moneytracker.data.local.TemporaryStoreProblem
import com.example.moneytracker.domain.PendingGuestTransfer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Persiapan dilakukan sebelum Firebase Auth berpindah dari akun tamu. */
sealed interface GuestTransferPrepareResult {
    data class Ready(val record: PendingGuestTransfer) : GuestTransferPrepareResult
    data class Blocked(val otherTargetLabel: String) : GuestTransferPrepareResult
    data class ExistingUnreadable(val problem: TemporaryStoreProblem) : GuestTransferPrepareResult
    /** Snapshot lama tidak boleh ditimpa tanpa konfirmasi penghapusan lokal. */
    data object ExistingUnidentified : GuestTransferPrepareResult
    data class ExistingCorrupted(val problem: PermanentStoreProblem) : GuestTransferPrepareResult
    /** Email/identitas permanen akun tujuan tidak tersedia. Tidak ada snapshot dibuat. */
    data object IdentityUnverifiable : GuestTransferPrepareResult
    data class ReadFailed(val permissionDenied: Boolean) : GuestTransferPrepareResult
    data class StorageFailed(val problem: TemporaryStoreProblem, val tempCleaned: Boolean = true) : GuestTransferPrepareResult
    data class StoragePermanentFailure(val problem: PermanentStoreProblem) : GuestTransferPrepareResult
}

/** UID tujuan harus benar-benar disimpan sebelum satu batch pun dikirim. */
sealed interface GuestTransferBindResult {
    data class Bound(val record: PendingGuestTransfer) : GuestTransferBindResult
    data class SaveFailed(
        val record: PendingGuestTransfer,
        val problem: TemporaryStoreProblem,
        val tempCleaned: Boolean = true,
    ) : GuestTransferBindResult
    data class PermanentFailure(val problem: PermanentStoreProblem) : GuestTransferBindResult
    data class Unavailable(val problem: TemporaryStoreProblem) : GuestTransferBindResult
    data class Corrupted(val problem: PermanentStoreProblem, val deleted: Boolean) : GuestTransferBindResult
    data object IdentityUnverifiable : GuestTransferBindResult
    data object NotForThisAccount : GuestTransferBindResult
}

/** Pencarian yang TIDAK mengungkap isi snapshot kepada akun lain. */
sealed interface PendingTransferLookup {
    data object None : PendingTransferLookup
    data class Found(val record: PendingGuestTransfer) : PendingTransferLookup
    data class Unavailable(val problem: TemporaryStoreProblem) : PendingTransferLookup
    /** Snapshot lama tanpa UID maupun email tujuan, atau hanya file .tmp yang tersisa. */
    data object UnidentifiedLocal : PendingTransferLookup
    /** Sisa persiapan dari tamu yang sama gagal dibersihkan. */
    data object CleanupFailed : PendingTransferLookup
    /** Email sama, tetapi email sesi belum terverifikasi: jangan ikat UID. */
    data object IdentityUnverified : PendingTransferLookup
    /** File rusak/tidak punya kunci; load() tidak boleh menghapus otomatis. */
    data class Corrupted(val problem: PermanentStoreProblem, val deleted: Boolean) : PendingTransferLookup
}

sealed interface GuestTransferOutcome {
    data class Completed(val targetLabel: String, val copied: Int, val skipped: Int, val cleanedUp: Boolean) : GuestTransferOutcome
    data class NotConfirmed(val record: PendingGuestTransfer, val confirmedItems: Int) : GuestTransferOutcome
    data class Incomplete(
        val record: PendingGuestTransfer,
        val confirmedItems: Int,
        val permanent: Boolean,
        val sessionChanged: Boolean = false,
    ) : GuestTransferOutcome
    data class NotBound(val record: PendingGuestTransfer) : GuestTransferOutcome
    data class NeedsReview(
        val record: PendingGuestTransfer, val confirmedItems: Int,
        val existingItems: Int, val uncertainItems: Int,
    ) : GuestTransferOutcome
    data class CheckpointFailed(
        val record: PendingGuestTransfer, val confirmedItems: Int,
        val permanent: Boolean, val tempCleaned: Boolean,
    ) : GuestTransferOutcome
    data class StorageUnavailable(val problem: TemporaryStoreProblem) : GuestTransferOutcome
    data class Unrecoverable(val problem: PermanentStoreProblem, val deleted: Boolean) : GuestTransferOutcome
    data object NothingPending : GuestTransferOutcome
}

sealed interface GuestTransferDiscardResult {
    data object Discarded : GuestTransferDiscardResult
    data object NotAllowed : GuestTransferDiscardResult
    data class Unavailable(val problem: TemporaryStoreProblem) : GuestTransferDiscardResult
    data object DeleteFailed : GuestTransferDiscardResult
}

/** Hasil pembersihan salinan persiapan bila login GAGAL dan masih sebagai tamu asal. */
sealed interface GuestTransferCleanupResult {
    data object NoAction : GuestTransferCleanupResult
    data object Cleared : GuestTransferCleanupResult
    data object DeleteFailed : GuestTransferCleanupResult
    data class Unavailable(val problem: TemporaryStoreProblem) : GuestTransferCleanupResult
}

/**
 * Satu snapshot lokal terenkripsi. Pengikatan hanya lewat UID yang sudah
 * dikonfirmasi Firebase Auth atau pencocokan email akun yang terautentikasi.
 * Tidak pernah menebak UID dari targetLabel (teks UI).
 *
 * File anonim versi lama tanpa kedua identitas hanya bisa dihapus secara
 * lokal setelah peringatan dan tindakan eksplisit pengguna. Tidak ada API
 * yang membukanya/menyalinnya ke akun yang belum terverifikasi.
 */
class GuestTransferManager(
    private val store: PendingTransferStore,
    private val transfer: GuestTransactionTransfer,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    suspend fun prepare(guestUid: String, targetLabel: String, targetEmail: String?): GuestTransferPrepareResult =
        mutex.withLock {
            val verifiedCandidateEmail = normalizeEmail(targetEmail)
                ?: return@withLock GuestTransferPrepareResult.IdentityUnverifiable
            when (val existing = store.load()) {
                StoreLoadResult.Missing -> Unit
                StoreLoadResult.StrayTemp -> return@withLock GuestTransferPrepareResult.ExistingUnidentified
                is StoreLoadResult.Corrupted -> return@withLock GuestTransferPrepareResult.ExistingCorrupted(existing.problem)
                is StoreLoadResult.Unavailable -> return@withLock GuestTransferPrepareResult.ExistingUnreadable(existing.problem)
                is StoreLoadResult.Found -> {
                    val record = existing.record
                    // Snapshot legacy tanpa pemilik tujuan tidak pernah ditimpa diam-diam.
                    if (record.targetUid == null && normalizeEmail(record.targetEmail) == null) {
                        return@withLock GuestTransferPrepareResult.ExistingUnidentified
                    }
                    // Hanya persiapan milik tamu yang SAMA, belum pernah bound,
                    // yang boleh diperbarui setelah pengguna memilih Masuk & Salin lagi.
                    if (record.guestUid != guestUid) {
                        // Pengguna/akun tamu berbeda tak boleh mengetahui email
                        // atau label akun tujuan pemilik snapshot sebelumnya.
                        return@withLock GuestTransferPrepareResult.Blocked("akun lain")
                    }
                    if (record.targetUid != null || normalizeEmail(record.targetEmail) != verifiedCandidateEmail) {
                        // Bahkan tamu yang sama tidak boleh diam-diam menimpa
                        // persiapan untuk akun tujuan LAIN tanpa persetujuan.
                        return@withLock GuestTransferPrepareResult.Blocked(record.targetLabel)
                    }
                }
            }
            val snapshot = try {
                transfer.readGuestTransactions(guestUid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GuestReadException) {
                return@withLock GuestTransferPrepareResult.ReadFailed(e.permissionDenied)
            } catch (e: Exception) {
                return@withLock GuestTransferPrepareResult.ReadFailed(permissionDenied = false)
            }
            val record = PendingGuestTransfer(
                guestUid = guestUid,
                targetUid = null,
                targetLabel = targetLabel,
                targetEmail = verifiedCandidateEmail,
                createdAtMillis = clock(),
                snapshot = snapshot,
            )
            when (val saved = store.save(record)) {
                StoreSaveResult.Saved -> GuestTransferPrepareResult.Ready(record)
                is StoreSaveResult.Failed -> GuestTransferPrepareResult.StorageFailed(saved.problem, saved.tempCleaned)
                is StoreSaveResult.PermanentFailure -> GuestTransferPrepareResult.StoragePermanentFailure(saved.problem)
            }
        }

    /**
     * Hanya membersihkan snapshot persiapan milik tamu asal jika login gagal.
     * UID yang tidak cocok, target yang sudah bound, dan kegagalan Keystore
     * TIDAK pernah menyebabkan penghapusan. Hasil Boolean clear wajib dicek.
     */
    suspend fun cancelBeforeLogin(currentUid: String?): GuestTransferCleanupResult = mutex.withLock {
        when (val loaded = store.load()) {
            StoreLoadResult.Missing, StoreLoadResult.StrayTemp -> GuestTransferCleanupResult.NoAction
            is StoreLoadResult.Corrupted -> GuestTransferCleanupResult.NoAction // perlu persetujuan eksplisit
            is StoreLoadResult.Unavailable -> GuestTransferCleanupResult.Unavailable(loaded.problem)
            is StoreLoadResult.Found -> {
                val record = loaded.record
                if (record.guestUid != currentUid || record.targetUid != null || record.targetEmail == null) {
                    GuestTransferCleanupResult.NoAction
                } else if (store.clear()) {
                    GuestTransferCleanupResult.Cleared
                } else {
                    GuestTransferCleanupResult.DeleteFailed
                }
            }
        }
    }

    /**
     * [authenticatedEmail] wajib berasal dari sesi Firebase Auth SETELAH login,
     * bukan dari label UI ataupun hanya dari permintaan Google sebelum login.
     * Pengecualian: UID sudah bound sebelumnya; UID itu sendiri merupakan bukti.
     */
    suspend fun bindTarget(
        targetUid: String, expectedGuestUid: String, authenticatedEmail: String?,
        /** True hanya segera setelah signInWithEmail/signInWithCredential berhasil. */
        freshAuthentication: Boolean = true,
        emailVerified: Boolean = false,
    ): GuestTransferBindResult = mutex.withLock {
        bindLocked(targetUid, expectedGuestUid, authenticatedEmail, freshAuthentication, emailVerified)
    }

    private suspend fun bindLocked(
        targetUid: String, expectedGuestUid: String, authenticatedEmail: String?,
        freshAuthentication: Boolean, emailVerified: Boolean,
    ): GuestTransferBindResult =
        when (val loaded = store.load()) {
            StoreLoadResult.Missing, StoreLoadResult.StrayTemp -> GuestTransferBindResult.NotForThisAccount
            is StoreLoadResult.Unavailable -> GuestTransferBindResult.Unavailable(loaded.problem)
            is StoreLoadResult.Corrupted -> GuestTransferBindResult.Corrupted(loaded.problem, loaded.deleted)
            is StoreLoadResult.Found -> {
                val record = loaded.record
                when {
                    record.targetUid == targetUid -> GuestTransferBindResult.Bound(record)
                    // Tidak ada bukti identitas permanen: jangan terima hanya
                    // targetLabel, guestUid, atau UID yang baru login sebagai bukti.
                    record.targetUid == null && normalizeEmail(record.targetEmail) == null ->
                        GuestTransferBindResult.IdentityUnverifiable
                    record.targetUid == null && normalizeEmail(authenticatedEmail) != normalizeEmail(record.targetEmail) ->
                        GuestTransferBindResult.NotForThisAccount
                    // Saat recovery (aplikasi sudah mati), email yang belum
                    // diverifikasi TIDAK cukup sebagai bukti akun tujuan.
                    record.targetUid == null && !freshAuthentication && !emailVerified ->
                        GuestTransferBindResult.IdentityUnverifiable
                    record.targetUid == null && record.guestUid == expectedGuestUid && record.guestUid != targetUid -> {
                        val bound = record.copy(targetUid = targetUid)
                        when (val saved = store.save(bound)) {
                            StoreSaveResult.Saved -> GuestTransferBindResult.Bound(bound)
                            is StoreSaveResult.Failed -> GuestTransferBindResult.SaveFailed(record, saved.problem, saved.tempCleaned)
                            is StoreSaveResult.PermanentFailure -> GuestTransferBindResult.PermanentFailure(saved.problem)
                        }
                    }
                    else -> GuestTransferBindResult.NotForThisAccount
                }
            }
        }

    /**
     * Pencarian untuk sesi yang sudah terautentikasi. Snapshot lama tanpa
     * identitas tidak pernah diberikan kepada siapa pun; hanya status generik
     * bahwa ada file lokal yang memerlukan keputusan pengguna.
     */
    suspend fun pendingFor(
        currentUid: String, currentEmail: String?, emailVerified: Boolean = false,
    ): PendingTransferLookup = mutex.withLock {
        when (val loaded = store.load()) {
            StoreLoadResult.Missing -> PendingTransferLookup.None
            StoreLoadResult.StrayTemp -> PendingTransferLookup.UnidentifiedLocal
            is StoreLoadResult.Unavailable -> PendingTransferLookup.Unavailable(loaded.problem)
            is StoreLoadResult.Corrupted -> PendingTransferLookup.Corrupted(loaded.problem, loaded.deleted)
            is StoreLoadResult.Found -> {
                val record = loaded.record
                val email = normalizeEmail(currentEmail)
                when {
                    record.targetUid == currentUid -> PendingTransferLookup.Found(record)
                    record.targetUid != null -> PendingTransferLookup.None // target berbeda, jangan hapus
                    normalizeEmail(record.targetEmail) == null -> PendingTransferLookup.UnidentifiedLocal
                    record.guestUid == currentUid -> {
                        // Login belum terjadi dan data asli masih di akun tamu.
                        // Kegagalan clear dilaporkan agar dapat dicoba lagi.
                        if (store.clear()) PendingTransferLookup.None else PendingTransferLookup.CleanupFailed
                    }
                    email != null && email == normalizeEmail(record.targetEmail) && !emailVerified ->
                        PendingTransferLookup.IdentityUnverified
                    email != null && email == normalizeEmail(record.targetEmail) ->
                        when (val bound = bindLocked(
                            currentUid, record.guestUid, currentEmail,
                            freshAuthentication = false, emailVerified = true,
                        )) {
                            is GuestTransferBindResult.Bound -> PendingTransferLookup.Found(bound.record)
                            is GuestTransferBindResult.SaveFailed -> PendingTransferLookup.Unavailable(bound.problem)
                            is GuestTransferBindResult.PermanentFailure -> PendingTransferLookup.Corrupted(bound.problem, deleted = false)
                            is GuestTransferBindResult.Unavailable -> PendingTransferLookup.Unavailable(bound.problem)
                            is GuestTransferBindResult.Corrupted -> PendingTransferLookup.Corrupted(bound.problem, bound.deleted)
                            GuestTransferBindResult.IdentityUnverifiable -> PendingTransferLookup.UnidentifiedLocal
                            GuestTransferBindResult.NotForThisAccount -> PendingTransferLookup.None
                        }
                    else -> PendingTransferLookup.None
                }
            }
        }
    }

    /** Tulis hanya jika UID yang tersimpan DI FILE cocok dengan sesi tujuan. */
    suspend fun resume(currentUid: String): GuestTransferOutcome = mutex.withLock {
        val record = when (val loaded = store.load()) {
            StoreLoadResult.Missing, StoreLoadResult.StrayTemp -> return@withLock GuestTransferOutcome.NothingPending
            is StoreLoadResult.Unavailable -> return@withLock GuestTransferOutcome.StorageUnavailable(loaded.problem)
            is StoreLoadResult.Corrupted -> return@withLock GuestTransferOutcome.Unrecoverable(loaded.problem, loaded.deleted)
            is StoreLoadResult.Found -> loaded.record
        }
        // Data dari file tidak boleh dilepas ke UID lain, termasuk saat UID null.
        if (record.targetUid != currentUid) return@withLock GuestTransferOutcome.NothingPending
        if (record.snapshot.isEmpty) {
            return@withLock GuestTransferOutcome.Completed(record.targetLabel, 0, record.snapshot.skippedCount, store.clear())
        }
        var durableRecord = record
        val result = try {
            transfer.writeSafely(currentUid, record) { updated ->
                // Tidak boleh membelokkan snapshot ke UID lain lewat callback.
                if (updated.guestUid != record.guestUid || updated.targetUid != currentUid ||
                    updated.snapshot != record.snapshot
                ) {
                    StoreSaveResult.PermanentFailure(PermanentStoreProblem.BAD_FORMAT)
                } else {
                    val saved = store.save(updated)
                    if (saved == StoreSaveResult.Saved) durableRecord = updated
                    saved
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Progres dari batch yang checkpoint-nya tersimpan tetap valid.
            GuestWriteResult.Failed(durableRecord.progress.confirmedIds.size, record.count, permanent = false)
        }
        when (result) {
            GuestWriteResult.Confirmed -> GuestTransferOutcome.Completed(
                record.targetLabel, record.count, record.snapshot.skippedCount, store.clear(),
            )
            is GuestWriteResult.NotConfirmed -> GuestTransferOutcome.NotConfirmed(durableRecord, result.confirmedItems)
            is GuestWriteResult.Failed -> GuestTransferOutcome.Incomplete(
                durableRecord, result.confirmedItems, result.permanent,
            )
            is GuestWriteResult.SessionChanged -> GuestTransferOutcome.Incomplete(
                durableRecord, result.confirmedItems, permanent = false, sessionChanged = true,
            )
            is GuestWriteResult.NeedsReview -> GuestTransferOutcome.NeedsReview(
                durableRecord, result.confirmedItems, result.existingItems, result.uncertainItems,
            )
            is GuestWriteResult.CheckpointFailed -> GuestTransferOutcome.CheckpointFailed(
                durableRecord, result.confirmedItems, result.permanent, result.tempCleaned,
            )
        }
    }

    /** Buang snapshot UID yang cocok, SETELAH pengguna menyetujui dialog kedua. */
    suspend fun discard(currentUid: String): GuestTransferDiscardResult = mutex.withLock {
        when (val loaded = store.load()) {
            StoreLoadResult.Missing -> GuestTransferDiscardResult.NotAllowed
            StoreLoadResult.StrayTemp -> clearLocked()
            is StoreLoadResult.Unavailable -> GuestTransferDiscardResult.Unavailable(loaded.problem)
            is StoreLoadResult.Corrupted -> GuestTransferDiscardResult.NotAllowed // gunakan dialog file tidak dapat dibaca
            is StoreLoadResult.Found -> if (loaded.record.targetUid == currentUid) {
                clearLocked()
            } else {
                GuestTransferDiscardResult.NotAllowed
            }
        }
    }

    /**
     * Penghapusan LOKAL setelah peringatan eksplisit untuk file yang tidak
     * dapat diatribusikan ke UID (legacy/tanpa email, .tmp saja, atau rusak).
     * Tidak mengembalikan record, tidak membaca Firestore, tidak pernah
     * menghapus snapshot yang diketahui terikat ke UID lain.
     *
     * `currentUid` harus UID sesi terautentikasi (bukan hasil perkiraan).
     */
    suspend fun discardUnidentifiedLocal(currentUid: String): GuestTransferDiscardResult = mutex.withLock {
        if (currentUid.isBlank()) return@withLock GuestTransferDiscardResult.NotAllowed
        when (val loaded = store.load()) {
            StoreLoadResult.Missing -> GuestTransferDiscardResult.NotAllowed
            StoreLoadResult.StrayTemp -> clearLocked()
            is StoreLoadResult.Unavailable -> GuestTransferDiscardResult.Unavailable(loaded.problem)
            is StoreLoadResult.Corrupted -> clearLocked() // persetujuan eksplisit, tidak ada identitas yang bisa dibaca
            is StoreLoadResult.Found -> {
                val record = loaded.record
                if (record.targetUid == null &&
                    (normalizeEmail(record.targetEmail) == null || record.guestUid == currentUid)
                ) clearLocked() else GuestTransferDiscardResult.NotAllowed
            }
        }
    }

    private suspend fun clearLocked(): GuestTransferDiscardResult =
        if (store.clear()) GuestTransferDiscardResult.Discarded else GuestTransferDiscardResult.DeleteFailed

    private fun normalizeEmail(email: String?): String? = email?.trim()?.lowercase()?.takeIf(String::isNotEmpty)
}
