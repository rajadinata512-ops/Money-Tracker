package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.utils.RupiahInput
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Semua isian form, termasuk catatan bebas yang ikut dipulihkan setelah rotasi. */
data class TransactionFormInput(
    val type: TransactionType,
    val title: String,
    val amountDigits: String,
    val selectedCategory: String,
    val customCategory: String,
    val date: Instant,
    val note: String = "",
    /** Set only when the existing document contains an invalid note. */
    val preserveUnreadableNote: Boolean = false,
) : Serializable {
    private companion object { private const val serialVersionUID = 1L }
}

/** Status satu form; tidak membawa isi sensitif dari sesi lain. */
data class TransactionFormDraft(
    val ownerUid: String,
    val targetId: String?,
    val input: TransactionFormInput,
    val reservedTransactionId: String? = null,
    val requestId: String? = null,
    val submitted: Boolean = false,
    val message: String? = null,
    val closing: Boolean = false,
    val fromScan: Boolean = false,
    val scanDateMissing: Boolean = false,
) : Serializable {
    private companion object { private const val serialVersionUID = 1L }
}

data class TransactionFormErrors(
    val title: String? = null,
    val amount: String? = null,
    val category: String? = null,
    val general: String? = null,
) {
    val hasAny: Boolean get() = title != null || amount != null || category != null || general != null
}

/** Logika form lama dengan propagasi note opsional, tanpa autosave scan. */
object TransactionForm {
    const val OTHER_CATEGORY = "Lainnya"

    fun initial(existing: TransactionModel?, now: Instant): TransactionFormInput {
        val type = existing?.type ?: TransactionType.EXPENSE
        val categories = TransactionCategories.forType(type)
        val raw = existing?.category
        val isCustom = raw != null && raw !in categories
        return TransactionFormInput(
            type = type,
            title = existing?.title.orEmpty(),
            amountDigits = existing?.amount?.toString().orEmpty(),
            selectedCategory = if (isCustom) OTHER_CATEGORY else (raw ?: categories.first()),
            customCategory = if (isCustom) raw.orEmpty() else "",
            date = existing?.date ?: now,
            note = existing?.note.orEmpty(),
            preserveUnreadableNote = existing?.hasInvalidNote == true,
        )
    }

    fun fromScan(receipt: ScannedReceipt, now: Instant, zoneId: ZoneId): TransactionFormInput {
        val categories = TransactionCategories.EXPENSE
        val isCustom = receipt.category !in categories
        return TransactionFormInput(
            type = TransactionType.EXPENSE,
            title = receipt.title,
            amountDigits = receipt.amount.takeIf { it > 0 }?.toString().orEmpty(),
            selectedCategory = if (isCustom) OTHER_CATEGORY else receipt.category,
            customCategory = if (isCustom) receipt.category else "",
            date = TransactionDatePolicy.withDate(now, receipt.date, zoneId),
            note = receipt.note,
        )
    }

    fun newScanDraft(ownerUid: String, receipt: ScannedReceipt, now: Instant, zoneId: ZoneId): TransactionFormDraft =
        TransactionFormDraft(
            ownerUid = ownerUid, targetId = null,
            input = fromScan(receipt, now, zoneId),
            fromScan = true, scanDateMissing = !receipt.dateFromReceipt,
        )

    fun changeType(input: TransactionFormInput, type: TransactionType): TransactionFormInput {
        val categories = TransactionCategories.forType(type)
        val category = if (input.selectedCategory in categories) input.selectedCategory else categories.first()
        return input.copy(type = type, selectedCategory = category)
    }

    fun resolvedCategory(input: TransactionFormInput): String {
        val raw = if (input.selectedCategory == OTHER_CATEGORY) input.customCategory else input.selectedCategory
        return TransactionCategories.canonicalName(raw, input.type)
    }

    fun validate(input: TransactionFormInput): TransactionFormErrors {
        val title = input.title.trim()
        val titleError = when {
            title.isEmpty() -> "Judul tidak boleh kosong"
            title.length > TransactionValidator.MAX_TITLE_LENGTH ->
                "Judul maksimal ${TransactionValidator.MAX_TITLE_LENGTH} karakter"
            title.contains('\n') || title.contains('\r') -> "Judul tidak boleh berisi baris baru"
            else -> null
        }
        val amount = RupiahInput.toAmount(input.amountDigits)
        val amountError = when {
            input.amountDigits.isEmpty() -> "Nominal tidak boleh kosong"
            amount == null || amount <= 0 -> "Nominal tidak valid"
            amount > TransactionValidator.MAX_AMOUNT -> "Nominal maksimum Rp999.999.999.999"
            else -> null
        }
        val category = resolvedCategory(input)
        val categoryError = when {
            input.selectedCategory == OTHER_CATEGORY &&
                (category.isBlank() || category == OTHER_CATEGORY) -> "Isi nama kategori terlebih dahulu"
            category.isBlank() -> "Kategori wajib dipilih"
            category.length > TransactionValidator.MAX_CATEGORY_LENGTH ->
                "Nama kategori maksimal ${TransactionValidator.MAX_CATEGORY_LENGTH} karakter"
            (if (input.selectedCategory == OTHER_CATEGORY) input.customCategory else input.selectedCategory)
                .any { it == '\n' || it == '\r' } -> "Kategori tidak boleh berisi baris baru"
            else -> null
        }
        if (titleError != null || amountError != null || categoryError != null) {
            return TransactionFormErrors(title = titleError, amount = amountError, category = categoryError)
        }
        return TransactionFormErrors(general = TransactionValidator.validate(toDraft(input)))
    }

    fun newDraft(ownerUid: String, existing: TransactionModel?, now: Instant): TransactionFormDraft =
        TransactionFormDraft(ownerUid = ownerUid, targetId = existing?.id, input = initial(existing, now))

    fun restoreDraft(
        saved: TransactionFormDraft?, ownerUid: String, targetId: String?,
        existing: TransactionModel?, now: Instant,
    ): TransactionFormDraft? = when {
        saved != null && saved.ownerUid == ownerUid && saved.targetId == targetId -> saved
        targetId == null -> newDraft(ownerUid, null, now)
        existing != null && existing.id == targetId -> newDraft(ownerUid, existing, now)
        else -> null
    }

    fun draftFor(
        saved: TransactionFormDraft?, ownerUid: String, targetId: String?,
        existing: TransactionModel?, now: Instant,
    ): TransactionFormDraft = restoreDraft(saved, ownerUid, targetId, existing, now)
        ?: TransactionFormDraft(ownerUid = ownerUid, targetId = targetId, input = initial(null, now), closing = true)

    fun isLocked(draft: TransactionFormDraft): Boolean = draft.requestId != null || draft.closing

    fun shouldCloseForMissingTarget(
        draft: TransactionFormDraft, listLoaded: Boolean, targetExists: Boolean,
    ): Boolean = draft.targetId != null && listLoaded && !targetExists &&
        draft.requestId == null && draft.message == null && !draft.closing

    fun toDraft(input: TransactionFormInput): TransactionDraft = TransactionDraft(
        title = input.title.trim(),
        amount = RupiahInput.toAmount(input.amountDigits) ?: 0,
        date = input.date,
        type = input.type,
        category = resolvedCategory(input),
        note = input.note.trim(),
        preserveUnreadableNote = input.preserveUnreadableNote,
    )
}

object TransactionDatePolicy {
    val MIN_PICKABLE: LocalDate = LocalDate.of(2000, 1, 1)
    const val MAX_DAYS_AHEAD = 365L

    fun maxPickable(today: LocalDate): LocalDate = today.plusDays(MAX_DAYS_AHEAD)
    fun isPickable(date: LocalDate, today: LocalDate): Boolean =
        !date.isBefore(MIN_PICKABLE) && !date.isAfter(maxPickable(today))
    fun withDate(current: Instant, picked: LocalDate, zoneId: ZoneId): Instant {
        val time = current.atZone(zoneId)
        return picked.atTime(time.hour, time.minute).atZone(zoneId).toInstant()
    }
    fun initialPickerDate(current: LocalDate, today: LocalDate): LocalDate? =
        current.takeIf { isPickable(it, today) }
    fun pickerMillisToDate(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
    fun dateToPickerMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}
