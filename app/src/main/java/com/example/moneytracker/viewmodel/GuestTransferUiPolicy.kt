package com.example.moneytracker.viewmodel

import com.example.moneytracker.data.local.PermanentStoreProblem
import com.example.moneytracker.data.repository.GuestTransferBindResult
import com.example.moneytracker.data.repository.GuestTransferDiscardResult
import com.example.moneytracker.data.repository.GuestTransferOutcome
import com.example.moneytracker.data.repository.PendingTransferLookup
import com.example.moneytracker.domain.GuestTransferPlan
import com.example.moneytracker.domain.PendingGuestTransfer
import com.example.moneytracker.domain.PendingTransferStatus

sealed interface PendingDialogChange {
    data object Keep : PendingDialogChange
    data object Close : PendingDialogChange
    data class Show(val ui: PendingTransferUi) : PendingDialogChange
}

data class TransferUiEffect(val dialog: PendingDialogChange, val message: UiMessage? = null)

/** Aturan UI tidak pernah membeberkan record legacy kepada akun tak dikenal. */
object GuestTransferUiPolicy {
    const val MSG_STORAGE_UNAVAILABLE =
        "Salinan transaksi tamu belum bisa dibaca karena gangguan I/O atau keamanan HP. " +
            "Tidak ada yang dihapus. Coba lagi setelah gangguan teratasi."
    const val MSG_DISCARD_FAILED =
        "Salinan pemulihan belum bisa dihapus seluruhnya: pending.bin atau pending.bin.tmp masih ada di HP. Coba lagi."
    const val MSG_TEMP_NOT_CLEANED =
        "Penulisan salinan gagal dan pending.bin.tmp belum berhasil dibersihkan. Jangan hapus file secara manual; coba pembersihan setelah gangguan I/O teratasi."

    fun msgUnrecoverable(deleted: Boolean) =
        if (deleted) {
            "File pemulihan sudah dihapus setelah pembersihan yang dikonfirmasi."
        } else {
            "File pemulihan tidak dapat didekripsi. Tidak ada file yang dihapus otomatis; " +
                "penghapusan lokal hanya dapat dilakukan setelah membaca peringatan."
        }

    private fun localCleanupUi(uid: String, status: PendingTransferStatus) = PendingTransferUi(
        targetUid = uid, targetLabel = "salinan lama di perangkat ini", total = 0,
        confirmedItems = 0, status = status,
    )

    /** Pesan berhasil Buang HANYA ketika clear() memastikan dua file hilang. */
    fun afterDiscard(result: GuestTransferDiscardResult, shown: PendingTransferUi): TransferUiEffect = when (result) {
        GuestTransferDiscardResult.Discarded -> TransferUiEffect(
            PendingDialogChange.Close,
            UiMessage(
                if (shown.isLocalCleanup) "File pemulihan lokal berhasil dibersihkan dari HP ini."
                else "Salinan pemulihan ${shown.total} transaksi tamu dihapus dari HP ini.",
                MessageKind.INFO,
            ),
        )
        GuestTransferDiscardResult.DeleteFailed -> TransferUiEffect(
            PendingDialogChange.Keep, UiMessage(MSG_DISCARD_FAILED, MessageKind.ERROR),
        )
        is GuestTransferDiscardResult.Unavailable -> TransferUiEffect(
            PendingDialogChange.Keep, UiMessage(MSG_STORAGE_UNAVAILABLE, MessageKind.ERROR),
        )
        GuestTransferDiscardResult.NotAllowed -> TransferUiEffect(
            PendingDialogChange.Close,
            UiMessage("Salinan ini tidak dapat dihapus dalam sesi akun yang sekarang.", MessageKind.ERROR),
        )
    }

    /** `null` = bound (UID sudah disimpan). Selain itu jangan tulis Firestore. */
    fun afterBind(result: GuestTransferBindResult, targetUid: String, targetLabel: String): TransferUiEffect? =
        when (result) {
            is GuestTransferBindResult.Bound -> null
            is GuestTransferBindResult.SaveFailed -> TransferUiEffect(
                PendingDialogChange.Show(ui(result.record, targetUid, PendingTransferStatus.BIND_FAILED)),
                if (result.tempCleaned) null else UiMessage(MSG_TEMP_NOT_CLEANED, MessageKind.ERROR),
            )
            is GuestTransferBindResult.PermanentFailure -> TransferUiEffect(
                PendingDialogChange.Show(localCleanupUi(targetUid, PendingTransferStatus.LOCAL_UNRECOVERABLE)),
                UiMessage("Kunci lama tidak dapat digunakan. File lama dipertahankan dan tidak ditimpa.", MessageKind.ERROR),
            )
            is GuestTransferBindResult.Unavailable -> TransferUiEffect(
                PendingDialogChange.Show(localCleanupUi(targetUid, PendingTransferStatus.STORAGE_UNAVAILABLE)),
                UiMessage(MSG_STORAGE_UNAVAILABLE, MessageKind.ERROR),
            )
            is GuestTransferBindResult.Corrupted -> TransferUiEffect(
                PendingDialogChange.Show(localCleanupUi(targetUid, PendingTransferStatus.LOCAL_UNRECOVERABLE)),
                UiMessage(msgUnrecoverable(result.deleted), MessageKind.ERROR),
            )
            GuestTransferBindResult.IdentityUnverifiable -> TransferUiEffect(
                PendingDialogChange.Show(localCleanupUi(targetUid, PendingTransferStatus.LEGACY_UNIDENTIFIED)),
                UiMessage("Identitas akun tujuan tidak dapat diverifikasi. Tidak ada transaksi yang disalin.", MessageKind.ERROR),
            )
            GuestTransferBindResult.NotForThisAccount -> TransferUiEffect(
                PendingDialogChange.Close,
                UiMessage("Masuk ke $targetLabel, tetapi tidak ada salinan yang dapat diikat ke akun ini.", MessageKind.ERROR),
            )
        }

    fun afterOutcome(outcome: GuestTransferOutcome, targetUid: String, fallbackLabel: String): TransferUiEffect =
        when (outcome) {
            is GuestTransferOutcome.Completed -> TransferUiEffect(
                PendingDialogChange.Close,
                UiMessage(
                    GuestTransferPlan.completedMessage(outcome.targetLabel, outcome.copied, outcome.skipped, outcome.cleanedUp),
                    MessageKind.SUCCESS,
                ),
            )
            is GuestTransferOutcome.NotConfirmed -> TransferUiEffect(
                PendingDialogChange.Show(ui(outcome.record, targetUid, PendingTransferStatus.NOT_CONFIRMED, outcome.confirmedItems)),
            )
            is GuestTransferOutcome.Incomplete -> TransferUiEffect(
                PendingDialogChange.Show(
                    ui(
                        outcome.record, targetUid,
                        when {
                            outcome.sessionChanged -> PendingTransferStatus.SESSION_CHANGED
                            outcome.permanent -> PendingTransferStatus.REJECTED
                            else -> PendingTransferStatus.INCOMPLETE
                        },
                        outcome.confirmedItems,
                    ),
                ),
            )
            is GuestTransferOutcome.NeedsReview -> TransferUiEffect(
                PendingDialogChange.Show(
                    ui(outcome.record, targetUid, PendingTransferStatus.REVIEW_REQUIRED, outcome.confirmedItems),
                ),
            )
            is GuestTransferOutcome.CheckpointFailed -> TransferUiEffect(
                PendingDialogChange.Show(
                    ui(outcome.record, targetUid, PendingTransferStatus.CHECKPOINT_FAILED, outcome.confirmedItems),
                ),
                if (outcome.tempCleaned) UiMessage(
                    if (outcome.permanent) "Checkpoint gagal permanen, file lama dipertahankan."
                    else "Checkpoint gagal disimpan di HP. Tidak ada operasi yang dianggap selesai.",
                    MessageKind.ERROR,
                ) else UiMessage(MSG_TEMP_NOT_CLEANED, MessageKind.ERROR),
            )
            is GuestTransferOutcome.NotBound -> TransferUiEffect(
                PendingDialogChange.Show(ui(outcome.record, targetUid, PendingTransferStatus.BIND_FAILED)),
            )
            is GuestTransferOutcome.StorageUnavailable -> TransferUiEffect(
                PendingDialogChange.Show(PendingTransferUi(
                    targetUid = targetUid, targetLabel = fallbackLabel, total = 0,
                    confirmedItems = 0, status = PendingTransferStatus.STORAGE_UNAVAILABLE,
                )),
                UiMessage(MSG_STORAGE_UNAVAILABLE, MessageKind.ERROR),
            )
            is GuestTransferOutcome.Unrecoverable -> TransferUiEffect(
                PendingDialogChange.Show(localCleanupUi(targetUid, PendingTransferStatus.LOCAL_UNRECOVERABLE)),
                UiMessage(msgUnrecoverable(outcome.deleted), MessageKind.ERROR),
            )
            GuestTransferOutcome.NothingPending -> TransferUiEffect(
                PendingDialogChange.Close,
                UiMessage("Tidak ada salinan transaksi tamu milik akun ini.", MessageKind.ERROR),
            )
        }

    /** Tidak menampilkan record lain; status lokal hanya berisi pesan generik. */
    fun afterLookup(lookup: PendingTransferLookup, currentUid: String, isGuest: Boolean): TransferUiEffect = when (lookup) {
        PendingTransferLookup.IdentityUnverified -> TransferUiEffect(
            PendingDialogChange.Show(PendingTransferUi(
                targetUid = currentUid, targetLabel = "akun ini", total = 0,
                confirmedItems = 0, status = PendingTransferStatus.IDENTITY_UNVERIFIED,
            )),
        )
        PendingTransferLookup.UnidentifiedLocal -> TransferUiEffect(
            PendingDialogChange.Show(localCleanupUi(currentUid, PendingTransferStatus.LEGACY_UNIDENTIFIED)),
        )
        PendingTransferLookup.CleanupFailed -> TransferUiEffect(
            PendingDialogChange.Show(localCleanupUi(currentUid, PendingTransferStatus.CLEANUP_PENDING)),
            UiMessage(MSG_DISCARD_FAILED, MessageKind.ERROR),
        )
        is PendingTransferLookup.Corrupted -> TransferUiEffect(
            PendingDialogChange.Show(localCleanupUi(currentUid, PendingTransferStatus.LOCAL_UNRECOVERABLE)),
            UiMessage(msgUnrecoverable(lookup.deleted), MessageKind.ERROR),
        )
        is PendingTransferLookup.Unavailable -> if (isGuest) {
            // Tamu belum punya sesi tujuan; tombol Coba Lagi khusus akun
            // non-tamu tidak dapat mengikat UID tamu ke dirinya sendiri.
            TransferUiEffect(PendingDialogChange.Keep, UiMessage(MSG_STORAGE_UNAVAILABLE, MessageKind.ERROR))
        } else TransferUiEffect(
            // Jangan hilangkan jalur Coba Lagi pada akun yang sudah login.
            // Tidak tampilkan label, jumlah, atau isi file yang belum terverifikasi.
            PendingDialogChange.Show(PendingTransferUi(
                targetUid = currentUid, targetLabel = "salinan pemulihan di perangkat ini",
                total = 0, confirmedItems = 0, status = PendingTransferStatus.STORAGE_UNAVAILABLE,
            )),
            UiMessage(MSG_STORAGE_UNAVAILABLE, MessageKind.ERROR),
        )
        PendingTransferLookup.None -> TransferUiEffect(PendingDialogChange.Keep)
        is PendingTransferLookup.Found -> if (isGuest) {
            TransferUiEffect(PendingDialogChange.Keep)
        } else {
            TransferUiEffect(PendingDialogChange.Show(ui(
                lookup.record, currentUid,
                if (lookup.record.progress.conflictIds.isNotEmpty() ||
                    lookup.record.progress.uncertainIds.isNotEmpty()
                ) PendingTransferStatus.REVIEW_REQUIRED else PendingTransferStatus.RESUMABLE,
                lookup.record.progress.confirmedIds.size,
            )))
        }
    }

    private fun ui(record: PendingGuestTransfer, uid: String, status: PendingTransferStatus, confirmed: Int = 0) =
        PendingTransferUi(uid, record.targetLabel, record.count, confirmed, status)

    fun describe(problem: PermanentStoreProblem): String = when (problem) {
        PermanentStoreProblem.AUTHENTICATION_FAILED -> "autentikasi data gagal"
        PermanentStoreProblem.BAD_FORMAT -> "format data rusak"
        PermanentStoreProblem.KEY_LOST -> "kunci enkripsi tidak tersedia permanen"
    }
}
