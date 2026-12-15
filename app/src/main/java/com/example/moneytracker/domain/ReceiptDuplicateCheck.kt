package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object ReceiptDuplicateCheck {
    const val MESSAGE = "Struk ini sudah tercatat. Silakan periksa kembali riwayat transaksi Anda."

    private fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun sameStore(a: String, b: String): Boolean {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x == y) return true
        val short = if (x.length <= y.length) x else y
        val long = if (x.length <= y.length) y else x
        return short.split(' ').size >= 2 && long.startsWith("$short ")
    }

    private data class Line(val name: String, val quantity: Int?)
    private val itemPattern = Regex("^\\s*[-•–]\\s*(.+)$")
    private val detailsPattern = Regex("\\s*\\((?=[^)]*(?:\\d\\s*[x×]|\\brp\\b|\\brp\\s*\\d|total))[^)]*\\)\\s*$", RegexOption.IGNORE_CASE)
    private val quantityPattern = Regex("(\\d+)\\s*[x×]", RegexOption.IGNORE_CASE)

    private fun lines(note: String): List<Line> = note.lineSequence().mapNotNull { raw ->
        val body = itemPattern.matchEntire(raw)?.groupValues?.get(1) ?: return@mapNotNull null
        val detail = detailsPattern.find(body)
        val name = normalize(if (detail == null) body else body.substring(0, detail.range.first))
        if (name.isEmpty()) return@mapNotNull null
        val qty = detail?.let { quantityPattern.find(it.value)?.groupValues?.get(1)?.toIntOrNull() }
        Line(name, qty)
    }.toList()

    private fun sameItems(a: String, b: String): Boolean {
        val x = lines(a).groupBy { it.name }
        val y = lines(b).groupBy { it.name }
        if (x.isEmpty() || x.keys != y.keys) return false
        return x.all { (name, left) ->
            val right = y.getValue(name)
            left.size == right.size && (left.any { it.quantity == null } || right.any { it.quantity == null } ||
                left.mapNotNull { it.quantity }.sorted() == right.mapNotNull { it.quantity }.sorted())
        }
    }

    private fun matches(
        items: List<TransactionModel>, title: String, amount: Long,
        date: LocalDate, note: String, zone: ZoneId, ignoreId: String?,
    ): TransactionModel? {
        if (normalize(title).isEmpty() || amount <= 0 || note.isBlank()) return null
        return items.firstOrNull { item ->
            item.id != ignoreId && item.type == TransactionType.EXPENSE &&
                !item.hasInvalidNote && item.amount == amount &&
                item.date.atZone(zone).toLocalDate() == date && sameStore(item.title, title) &&
                sameItems(item.note, note)
        }
    }

    fun find(items: List<TransactionModel>, receipt: ScannedReceipt, zone: ZoneId,
             ignoreId: String? = null): TransactionModel? = if (!receipt.dateFromReceipt) null else matches(
        items, receipt.title, receipt.amount, receipt.date, receipt.note, zone, ignoreId,
    )

    fun find(items: List<TransactionModel>, draft: TransactionDraft, zone: ZoneId,
             ignoreId: String? = null): TransactionModel? = if (draft.type != TransactionType.EXPENSE) null else matches(
        items, draft.title, draft.amount, draft.date.atZone(zone).toLocalDate(), draft.note, zone, ignoreId,
    )
}
