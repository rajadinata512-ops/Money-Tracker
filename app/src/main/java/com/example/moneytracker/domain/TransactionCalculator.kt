package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType

/**
 * Perhitungan total keuangan — padanan `totalIncome`, `totalExpense`,
 * `balance` (`transaction_provider.dart`) dan `calculateMonthlyTotals`
 * (`transaction_grouping.dart`).
 *
 * Fungsi murni: dipakai ulang oleh dashboard (Tahap 5), grafik (Tahap 6),
 * dan halaman diagnostik.
 */
object TransactionCalculator {

    fun summarize(transactions: List<TransactionModel>): FinancialSummary {
        if (transactions.isEmpty()) return FinancialSummary.EMPTY

        var income = 0L
        var expense = 0L
        var incomeCount = 0
        var expenseCount = 0
        var overflow = false

        for (transaction in transactions) {
            when (transaction.type) {
                TransactionType.INCOME -> {
                    incomeCount++
                    val sum = addOrNull(income, transaction.amount)
                    if (sum == null) overflow = true
                    income = sum ?: Long.MAX_VALUE
                }
                TransactionType.EXPENSE -> {
                    expenseCount++
                    val sum = addOrNull(expense, transaction.amount)
                    if (sum == null) overflow = true
                    expense = sum ?: Long.MAX_VALUE
                }
            }
        }

        // income dan expense sama-sama >= 0, jadi selisihnya selalu berada di
        // rentang Long (-MAX..MAX) dan tidak mungkin overflow.
        return FinancialSummary(
            totalIncome = income,
            totalExpense = expense,
            balance = income - expense,
            incomeCount = incomeCount,
            expenseCount = expenseCount,
            hasOverflow = overflow,
        )
    }

    /** Penjumlahan dengan deteksi overflow (`Math.addExact`). */
    private fun addOrNull(a: Long, b: Long): Long? = try {
        Math.addExact(a, b)
    } catch (e: ArithmeticException) {
        null
    }
}
