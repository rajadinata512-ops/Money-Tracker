package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import java.time.YearMonth

/**
 * Transaksi dalam satu bulan kalender (zona waktu HP), untuk "Riwayat
 * Transaksi" per bulan di Tahap 5 dan grafik di Tahap 6.
 *
 * @property label mis. "Desember 2026" (padanan `monthYearLabel` Flutter).
 * @property transactions terbaru di atas.
 * @property summary total pemasukan/pengeluaran bulan ini
 *   (padanan `calculateMonthlyTotals` Flutter).
 */
data class MonthlyTransactionGroup(
    val yearMonth: YearMonth,
    val label: String,
    val transactions: List<TransactionModel>,
    val summary: FinancialSummary,
)
