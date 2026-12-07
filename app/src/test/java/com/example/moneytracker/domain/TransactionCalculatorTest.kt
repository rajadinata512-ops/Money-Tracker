package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Padanan totalIncome / totalExpense / balance Flutter, dengan Long. */
class TransactionCalculatorTest {

    private fun tx(id: String, amount: Long, type: TransactionType) =
        TransactionModel(id, "t$id", amount, Instant.parse("2026-12-07T00:00:00Z"), type, "Lainnya")

    @Test
    fun emptyList_givesZeroSummary() {
        val summary = TransactionCalculator.summarize(emptyList())
        assertEquals(FinancialSummary.EMPTY, summary)
        assertTrue(summary.isEmpty)
        assertEquals(0L, summary.balance)
    }

    @Test
    fun totals_andBalance() {
        val summary = TransactionCalculator.summarize(
            listOf(
                tx("1", 150_000, TransactionType.INCOME),
                tx("2", 25_000, TransactionType.EXPENSE),
                tx("3", 50_000, TransactionType.INCOME),
                tx("4", 10_000, TransactionType.EXPENSE),
            ),
        )
        assertEquals(200_000L, summary.totalIncome)
        assertEquals(35_000L, summary.totalExpense)
        // 200.000 - 35.000 = 165.000
        assertEquals(165_000L, summary.balance)
        assertEquals(2, summary.incomeCount)
        assertEquals(2, summary.expenseCount)
        assertEquals(4, summary.transactionCount)
        assertFalse(summary.isNegative)
        assertFalse(summary.hasOverflow)
    }

    @Test
    fun negativeBalance_whenExpenseIsLarger() {
        val summary = TransactionCalculator.summarize(
            listOf(tx("1", 10_000, TransactionType.INCOME), tx("2", 25_000, TransactionType.EXPENSE)),
        )
        assertEquals(-15_000L, summary.balance)
        assertTrue(summary.isNegative)
    }

    @Test
    fun onlyExpenses_givesNegativeBalance_andZeroIncome() {
        val summary = TransactionCalculator.summarize(listOf(tx("1", 999_999_999_999, TransactionType.EXPENSE)))
        assertEquals(0L, summary.totalIncome)
        assertEquals(-999_999_999_999L, summary.balance)
    }

    @Test
    fun overflow_isDetected_andCapped() {
        val huge = TransactionCalculator.summarize(
            listOf(tx("1", Long.MAX_VALUE, TransactionType.INCOME), tx("2", 1, TransactionType.INCOME)),
        )
        assertTrue(huge.hasOverflow)
        assertEquals(Long.MAX_VALUE, huge.totalIncome)
        assertEquals(Long.MAX_VALUE, huge.balance)
    }
}
