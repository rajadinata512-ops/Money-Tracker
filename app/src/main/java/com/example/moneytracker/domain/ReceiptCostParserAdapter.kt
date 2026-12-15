package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.utils.JsonParseException
import com.example.moneytracker.utils.RupiahFormatter
import com.example.moneytracker.utils.SimpleJson
import java.time.LocalDate

/**
 * Lapisan kompatibilitas terhadap ReceiptParser Tahap 7 (tetap utuh).
 * ReceiptParser masih memeriksa bukan-struk, tanggal, kategori, dan nominal.
 * Setelah BERHASIL, nilai biaya tercetak digunakan hanya untuk mengisi Catatan.
 * Tidak ada penghitungan pajak, diskon, subtotal, maupun perubahan Firestore.
 */
object ReceiptCostParserAdapter {
    fun parse(raw: String?, today: LocalDate): ReceiptParseResult {
        val original = ReceiptParser.parse(raw, today)
        if (original !is ReceiptParseResult.Success) return original
        val map = parseRoot(raw) ?: return original // respons lama tetap aman
        val breakdown = ReceiptCostBreakdownReader.read(map)
        // Same normalization as ReceiptParser.cleanText: line breaks, tabs and
        // repeated whitespace must NEVER enter TransactionForm's one-line title.
        val safeTitle = (map[ReceiptFields.TITLE] as? String)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("bukan struk belanja", ignoreCase = true) }
            ?.take(TransactionValidator.MAX_TITLE_LENGTH)
        // Do not truncate an oversized note silently. The form will show a
        // visible length error and require the user to review/shorten it.
        val total = breakdown.suggestedAmount ?: original.receipt.amount
        val note = breakdown.editableNotes()
        // The mandatory nominal already represents the final payable amount.
        // Do not label it as an independently extracted printed grand total.
        val completeNote = if (breakdown.printedGrandTotal == null) {
            listOf(note, "Total akhir (hasil scan): ${RupiahFormatter.format(total)}")
                .filter { it.isNotBlank() }
                .joinToString("\n")
        } else {
            note
        }
        return ReceiptParseResult.Success(
            original.receipt.copy(
                title = safeTitle ?: original.receipt.title,
                amount = total,
                note = completeNote,
            ),
        )
    }

    private fun parseRoot(raw: String?): Map<String, Any?>? {
        if (raw.isNullOrBlank()) return null
        // Keep one canonical code-fence handling path. ReceiptParser has already
        // validated the response and uses this same function.
        val decoded = try {
            SimpleJson.parse(ReceiptParser.stripCodeFence(raw))
        } catch (_: JsonParseException) {
            return null
        }
        val result = decoded as? Map<*, *> ?: return null
        return result.entries.mapNotNull { (key, value) ->
            (key as? String)?.let { it to value }
        }.toMap()
    }

}
