package com.example.moneytracker.data.remote

import com.example.moneytracker.data.model.SkipReason
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.domain.TransactionValidator
import com.google.firebase.Timestamp
import java.time.Instant
import java.util.Date

sealed interface MapResult {
    data class Valid(val transaction: TransactionModel) : MapResult
    data class Skipped(val reason: SkipReason) : MapResult
}

/** Pemetaan Firestore <-> domain, mempertahankan nominal `Double` bulat Flutter lama. */
object TransactionMapper {
    fun fromFields(id: String, fields: Map<String, Any?>, hasPendingWrites: Boolean = false): MapResult {
        val amount = when (val parsed = parseAmount(fields[FirestorePaths.FIELD_AMOUNT])) {
            is AmountResult.Ok -> parsed.rupiah
            is AmountResult.Invalid -> return MapResult.Skipped(parsed.reason)
        }
        val date = parseDate(fields[FirestorePaths.FIELD_DATE])
            ?: return MapResult.Skipped(SkipReason.DATE_INVALID)
        val type = TransactionType.fromFirestore(fields[FirestorePaths.FIELD_TYPE] as? String)
            ?: return MapResult.Skipped(SkipReason.TYPE_INVALID)
        val title = (fields[FirestorePaths.FIELD_TITLE] as? String).orEmpty()
        val category = (fields[FirestorePaths.FIELD_CATEGORY] as? String)
            ?.takeIf { it.isNotBlank() } ?: FirestorePaths.DEFAULT_CATEGORY
        // Note is OPTIONAL, non-financial metadata. Do not hide a valid transaction
        // (and distort balances) when the server has an unexpected note value.
        // Never log the value; mark the issue so the edit form can warn the user.
        val rawNote = fields[FirestorePaths.FIELD_NOTE]
        val safeNote = (rawNote as? String)?.takeIf {
            it.length <= TransactionValidator.MAX_NOTE_LENGTH
        }
        val invalidNote = rawNote != null && safeNote == null
        return MapResult.Valid(
            TransactionModel(
                id = id,
                title = title,
                amount = amount,
                date = date,
                type = type,
                category = category,
                hasPendingWrites = hasPendingWrites,
                note = safeNote.orEmpty(),
                hasInvalidNote = invalidNote,
            ),
        )
    }

    /** Catatan opsional: transaksi TANPA catatan tetap menggunakan lima field lama. */
    fun toFirestoreMap(draft: TransactionDraft): Map<String, Any> = buildMap {
        put(FirestorePaths.FIELD_TITLE, draft.title.trim())
        put(FirestorePaths.FIELD_AMOUNT, draft.amount)
        put(FirestorePaths.FIELD_DATE, Date.from(draft.date))
        put(FirestorePaths.FIELD_TYPE, draft.type.firestoreValue)
        put(FirestorePaths.FIELD_CATEGORY, draft.category.trim())
        if (draft.note.isNotBlank()) put(FirestorePaths.FIELD_NOTE, draft.note.trim())
    }

    private sealed interface AmountResult {
        data class Ok(val rupiah: Long) : AmountResult
        data class Invalid(val reason: SkipReason) : AmountResult
    }

    private fun parseAmount(value: Any?): AmountResult {
        val number = value as? Number ?: return AmountResult.Invalid(SkipReason.AMOUNT_NOT_NUMBER)
        val rupiah: Long = when (number) {
            is Long, is Int, is Short, is Byte -> number.toLong()
            else -> {
                val asDouble = number.toDouble()
                if (asDouble.isNaN() || asDouble.isInfinite()) {
                    return AmountResult.Invalid(SkipReason.AMOUNT_NOT_FINITE)
                }
                if (asDouble <= 0.0) return AmountResult.Invalid(SkipReason.AMOUNT_NOT_POSITIVE)
                if (asDouble > TransactionValidator.MAX_AMOUNT.toDouble()) {
                    return AmountResult.Invalid(SkipReason.AMOUNT_OVER_LIMIT)
                }
                if (asDouble % 1.0 != 0.0) return AmountResult.Invalid(SkipReason.AMOUNT_FRACTION)
                asDouble.toLong()
            }
        }
        return when {
            rupiah <= 0 -> AmountResult.Invalid(SkipReason.AMOUNT_NOT_POSITIVE)
            rupiah > TransactionValidator.MAX_AMOUNT -> AmountResult.Invalid(SkipReason.AMOUNT_OVER_LIMIT)
            else -> AmountResult.Ok(rupiah)
        }
    }

    private fun parseDate(value: Any?): Instant? = when (value) {
        is Timestamp -> value.toDate().toInstant()
        is Date -> value.toInstant()
        else -> null
    }
}
