package com.example.moneytracker.data.remote

import com.example.moneytracker.data.model.SkipReason
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.domain.TransactionValidator
import com.google.firebase.Timestamp
import java.time.Instant
import java.util.Date

/** Hasil membaca satu dokumen. */
sealed interface MapResult {
    data class Valid(val transaction: TransactionModel) : MapResult
    data class Skipped(val reason: SkipReason) : MapResult
}

/**
 * Mengubah isi dokumen Firestore <-> [TransactionModel].
 *
 * Padanan `fromMap` / `toMap` di `transaction_model.dart`. Dibuat sebagai
 * fungsi murni (input Map biasa) supaya bisa diuji tanpa Firebase.
 */
object TransactionMapper {

    /**
     * Membaca satu dokumen.
     *
     * Kompatibel dengan data Flutter lama:
     * - `amount` Double bernilai bulat (Flutter menyimpan `double`, mis.
     *   150000.0) dibaca tepat sebagai Long 150000.
     * - `category` kosong/tidak ada -> "Lainnya" (sama dengan Flutter).
     * - `title` tidak ada -> "" (sama dengan Flutter).
     *
     * Berbeda dari Flutter (disengaja): dokumen yang nominal, tanggal, atau
     * jenisnya tidak valid DILEWATI dengan alasan ([SkipReason]), tidak
     * diisi nilai palsu dan TIDAK dibulatkan. Dokumen itu tidak diubah atau
     * ditulis ulang; ia tetap utuh di Firestore.
     */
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
            ?.takeIf { it.isNotBlank() }
            ?: FirestorePaths.DEFAULT_CATEGORY
        return MapResult.Valid(
            TransactionModel(
                id = id,
                title = title,
                amount = amount,
                date = date,
                type = type,
                category = category,
                hasPendingWrites = hasPendingWrites,
            ),
        )
    }

    /**
     * Isi dokumen untuk ditulis. Tepat 5 field (sesuai `hasOnly` dan
     * `hasAll` di Security Rules). Tanggal ditulis sebagai `java.util.Date`;
     * SDK Firestore menyimpannya sebagai tipe Timestamp (sama dengan Flutter).
     * Nominal ditulis sebagai bilangan bulat; Flutter membacanya sebagai `num`.
     */
    fun toFirestoreMap(draft: TransactionDraft): Map<String, Any> = mapOf(
        FirestorePaths.FIELD_TITLE to draft.title.trim(),
        FirestorePaths.FIELD_AMOUNT to draft.amount,
        FirestorePaths.FIELD_DATE to Date.from(draft.date),
        FirestorePaths.FIELD_TYPE to draft.type.firestoreValue,
        FirestorePaths.FIELD_CATEGORY to draft.category.trim(),
    )

    private sealed interface AmountResult {
        data class Ok(val rupiah: Long) : AmountResult
        data class Invalid(val reason: SkipReason) : AmountResult
    }

    /**
     * Aturan nominal:
     * - Long/Int: dipakai langsung.
     * - Double/Float: harus berhingga dan bulat (tanpa pecahan). Semua nilai
     *   bulat <= 999.999.999.999 terwakili TEPAT oleh Double (batas presisi
     *   Double 2^53 ≈ 9 kuadriliun), jadi konversi ke Long tidak mengubah nilai.
     * - Harus > 0 dan <= [TransactionValidator.MAX_AMOUNT].
     */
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
