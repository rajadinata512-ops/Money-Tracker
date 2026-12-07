package com.example.moneytracker.domain

/**
 * Ringkasan keuangan sekumpulan transaksi (semua data, satu bulan, dll.).
 *
 * Padanan getter `totalIncome`, `totalExpense`, `balance` di
 * `transaction_provider.dart` dan `MonthlyTotals` di `transaction_grouping.dart`,
 * tetapi memakai `Long` rupiah utuh.
 *
 * @property balance pemasukan − pengeluaran; boleh negatif (pengeluaran lebih besar).
 * @property hasOverflow `true` jika total melampaui batas `Long`
 *   (9.223.372.036.854.775.807). Butuh lebih dari 9,2 juta transaksi
 *   bernominal maksimum, jadi praktis tidak terjadi; jika terjadi, total
 *   ditahan di batas `Long` dan UI wajib memberi tanda, bukan menampilkan
 *   angka yang "melingkar" jadi negatif.
 */
data class FinancialSummary(
    val totalIncome: Long,
    val totalExpense: Long,
    val balance: Long,
    val incomeCount: Int,
    val expenseCount: Int,
    val hasOverflow: Boolean = false,
) {
    val transactionCount: Int get() = incomeCount + expenseCount
    val isEmpty: Boolean get() = transactionCount == 0
    val isNegative: Boolean get() = balance < 0

    companion object {
        val EMPTY = FinancialSummary(
            totalIncome = 0,
            totalExpense = 0,
            balance = 0,
            incomeCount = 0,
            expenseCount = 0,
        )
    }
}
