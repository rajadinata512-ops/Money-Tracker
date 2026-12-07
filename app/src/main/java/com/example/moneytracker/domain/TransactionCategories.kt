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

    fun forType(type: TransactionType): List<String> = when (type) {
        TransactionType.INCOME -> INCOME
        TransactionType.EXPENSE -> EXPENSE
    }
}
