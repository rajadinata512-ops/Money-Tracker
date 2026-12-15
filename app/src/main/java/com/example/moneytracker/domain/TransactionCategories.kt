package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionType

/**
 * Daftar kategori bawaan, dipisah per jenis transaksi.
 *
 * Asal-usul: disalin persis (isi dan urutan) dari
 * `lib/utils/transaction_categories.dart` Flutter. "Lainnya" ada di kedua
 * daftar dan juga menjadi kategori pengganti dokumen lama.
 */
object TransactionCategories {

    val EXPENSE: List<String> = listOf(
        "Makanan",
        "Transportasi",
        "Belanja",
        "Tagihan",
        "Hiburan",
        "Kesehatan",
        "Pendidikan",
        "Lainnya",
    )

    val INCOME: List<String> = listOf(
        "Gaji",
        "Bonus",
        "Investasi",
        "Hadiah",
        "Lainnya",
    )

    // Kategori yang sama walaupun beda kapital atau spasi memakai satu nama.
    fun normalizedName(raw: String): String {
        val name = raw.trim().replace(Regex("\\s+"), " ")
        return name.lowercase(java.util.Locale.ROOT).replaceFirstChar { it.titlecase(java.util.Locale.ROOT) }
    }

    fun canonicalName(raw: String, type: TransactionType): String {
        val name = normalizedName(raw)
        return forType(type).firstOrNull { it.equals(name, ignoreCase = true) } ?: name
    }

    fun customNames(type: TransactionType, items: List<com.example.moneytracker.data.model.TransactionModel>): List<String> =
        items.asSequence().filter { it.type == type }
            .map { canonicalName(it.category, type) }
            .filter { it.isNotBlank() && it !in forType(type) }
            .distinct().sorted().toList()

    fun forType(type: TransactionType): List<String> = when (type) {
        TransactionType.INCOME -> INCOME
        TransactionType.EXPENSE -> EXPENSE
    }
}
