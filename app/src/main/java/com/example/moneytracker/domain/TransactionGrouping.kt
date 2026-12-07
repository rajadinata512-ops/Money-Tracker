package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import java.time.YearMonth
import java.time.ZoneId

/**
 * Pengelompokan transaksi per bulan — padanan `groupTransactionsByMonth`
 * dan `monthYearLabel` di `transaction_grouping.dart`.
 *
 * Sama dengan Flutter:
 * - Daftar diurutkan ulang di sini (tidak bergantung urutan query).
 * - Bulan terbaru di atas, transaksi terbaru di atas dalam tiap bulan.
 * - Label "Desember 2026" (huruf awal kapital, Bahasa Indonesia).
 *
 * Perbedaan: bulan ditentukan dengan [ZoneId] yang EKSPLISIT (default zona
 * HP). Transaksi 1 Desember 00.30 WIB = 30 November 17.30 UTC; dengan zona
 * WIB ia masuk Desember, sesuai yang dilihat pengguna. Zona bisa diganti
 * di unit test supaya hasilnya pasti.
 */
object TransactionGrouping {

    /** Nama bulan Indonesia, sama dengan `DateFormat('MMMM', 'id_ID')`. */
    private val MONTH_NAMES = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    fun monthYearLabel(yearMonth: YearMonth): String =
        "${MONTH_NAMES[yearMonth.monthValue - 1]} ${yearMonth.year}"

    fun groupByMonth(
        transactions: List<TransactionModel>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<MonthlyTransactionGroup> {
        if (transactions.isEmpty()) return emptyList()
        // Terbaru dulu; jika waktunya sama persis, urut ID supaya hasilnya stabil.
        val sorted = transactions.sortedWith(
            compareByDescending<TransactionModel> { it.date }.thenBy { it.id },
        )
        // groupBy mempertahankan urutan kemunculan pertama -> bulan terbaru dulu.
        return sorted
            .groupBy { YearMonth.from(it.date.atZone(zoneId)) }
            .map { (yearMonth, items) ->
                MonthlyTransactionGroup(
                    yearMonth = yearMonth,
                    label = monthYearLabel(yearMonth),
                    transactions = items,
                    summary = TransactionCalculator.summarize(items),
                )
            }
    }
}
