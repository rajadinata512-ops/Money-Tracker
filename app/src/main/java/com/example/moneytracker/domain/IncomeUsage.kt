package com.example.moneytracker.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pemasukan adalah 100%. Cincin hanya mewakili bagian pemasukan terpakai
 * dan sisanya; rasio pengeluaran yang sebenarnya boleh melebihi 100%.
 * Tidak mengubah FinancialSummary ataupun agregasi kategori.
 */
data class IncomeUsage(
    val income: Long,
    val expense: Long,
    val balance: Long,
    val expensePercentLabel: String?,
    val remainingPercentLabel: String?,
    val ring: ChartData,
) {
    // Satu skala nominal untuk kedua batang, bukan pemasukan + pengeluaran.
    // Persentase tetap menggunakan pemasukan sebagai 100%, termasuk saat defisit.
    val comparisonScale: Long get() = maxOf(income, expense)
    val coveredExpense: Long get() = minOf(income, expense)
    val excessExpense: Long get() = (expense - income).coerceAtLeast(0L)
    val incomeFraction: Float get() = fraction(income)
    val coveredExpenseFraction: Float get() = fraction(coveredExpense)
    val expenseFraction: Float get() = fraction(expense)
    val excessPercentLabel: String? get() = percentageLabel(excessExpense, income)

    private fun fraction(amount: Long): Float =
        if (comparisonScale == 0L) 0f else (amount.toDouble() / comparisonScale.toDouble()).toFloat()

    companion object {
        fun from(summary: FinancialSummary): IncomeUsage {
            val income = summary.totalIncome.coerceAtLeast(0L)
            val expense = summary.totalExpense.coerceAtLeast(0L)
            val balance = income - expense
            val remaining = balance.coerceAtLeast(0L)
            // Tanpa pemasukan, cincin merah penuh menandakan seluruh pengeluaran
            // tidak tertutup pemasukan; persentase tidak terdefinisi.
            val used = if (income == 0L) expense else minOf(expense, income)
            val amounts = listOf(used, remaining)
            val percentages = FinancialChart.percentages(amounts)
            val slices = if (income == 0L && expense == 0L) emptyList() else listOf(
                ChartSlice("Pengeluaran", used, percentages[0]),
                ChartSlice("Sisa pemasukan", remaining, percentages[1]),
            )
            return IncomeUsage(
                income = income,
                expense = expense,
                balance = balance,
                expensePercentLabel = percentageLabel(expense, income),
                remainingPercentLabel = percentageLabel(remaining, income),
                ring = ChartData(slices, isApproximate = summary.hasOverflow),
            )
        }

        private fun percentageLabel(amount: Long, income: Long): String? {
            if (income == 0L) return null
            val percent = BigDecimal.valueOf(amount)
                .multiply(BigDecimal.valueOf(100L))
                .divide(BigDecimal.valueOf(income), 1, RoundingMode.HALF_UP)
            // Jangan menyiratkan nol, impas, atau tepat 100% akibat pembulatan.
            if (amount > 0L && percent.signum() == 0) return "<0,1%"
            if (percent.compareTo(BigDecimal.valueOf(100L)) == 0) {
                if (amount < income) return "<100%"
                if (amount > income) return ">100%"
            }
            return percent.stripTrailingZeros().toPlainString().replace('.', ',') + "%"
        }
    }
}
