package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import java.util.Locale

internal object HistoryCategoryFilter {
    private val spaces = Regex("\\s+")
    fun key(raw: String): String = raw.trim().replace(spaces, " ").lowercase(Locale.ROOT)
    fun label(key: String): String = key.ifBlank { "Tanpa kategori" }
        .replaceFirstChar { it.titlecase(Locale.ROOT) }
    fun options(items: List<TransactionModel>): List<Pair<String, Int>> = items
        .groupingBy { key(it.category) }.eachCount().toList()
        .sortedBy { label(it.first).lowercase(Locale.ROOT) }
    fun matches(item: TransactionModel, selected: String?): Boolean =
        selected == null || key(item.category) == selected
}
