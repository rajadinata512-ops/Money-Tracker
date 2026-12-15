package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomeUsageTest {
    private fun usage(income: Long, expense: Long, overflow: Boolean = false) =
        IncomeUsage.from(FinancialSummary(income, expense, income - expense, 1, 1, overflow))

    @Test
    fun actualDashboardUsesIncomeAsDenominator() {
        val data = usage(1_122_000, 1_068_100)
        assertEquals("95,2%", data.expensePercentLabel)
        assertEquals("4,8%", data.remainingPercentLabel)
        assertEquals(53_900L, data.balance)
        assertEquals(listOf(1_068_100L, 53_900L), data.ring.slices.map { it.amount })
    }

    @Test
    fun deficitUsesRealPercentAndFullExpenseRing() {
        val data = usage(1_000_000, 1_200_000)
        assertEquals("120%", data.expensePercentLabel)
        assertEquals("0%", data.remainingPercentLabel)
        assertEquals(-200_000L, data.balance)
        assertEquals(listOf(1f, 0f), FinancialChart.fractions(data.ring.slices))
    }

    @Test
    fun comparisonUsesSameNominalScaleAndShowsActualOverspend() {
        val surplus = usage(1_122_000, 1_068_100)
        assertEquals(1_122_000L, surplus.comparisonScale)
        assertEquals(1f, surplus.incomeFraction, 0.00001f)
        assertEquals(1_068_100f / 1_122_000f, surplus.expenseFraction, 0.00001f)
        assertEquals(0L, surplus.excessExpense)
        val deficit = usage(1_000_000, 1_250_000)
        assertEquals(1_250_000L, deficit.comparisonScale)
        assertEquals(0.8f, deficit.incomeFraction, 0.00001f)
        assertEquals(0.8f, deficit.coveredExpenseFraction, 0.00001f)
        assertEquals(1f, deficit.expenseFraction, 0.00001f)
        assertEquals(250_000L, deficit.excessExpense)
        assertEquals("25%", deficit.excessPercentLabel)
        assertEquals("125%", deficit.expensePercentLabel)
        assertEquals(-250_000L, deficit.balance)
    }

    @Test
    fun comparisonHandlesZeroIncomeAndEmptyData() {
        val noIncome = usage(0, 25_000)
        assertEquals(0f, noIncome.incomeFraction, 0f)
        assertEquals(0f, noIncome.coveredExpenseFraction, 0f)
        assertEquals(1f, noIncome.expenseFraction, 0f)
        assertEquals(25_000L, noIncome.excessExpense)
        assertNull(noIncome.excessPercentLabel)
        val empty = usage(0, 0)
        assertEquals(0f, empty.expenseFraction, 0f)
        assertEquals(0f, empty.incomeFraction, 0f)
    }

    @Test
    fun equalIncomeAndExpenseIsExactlyHundredPercent() {
        val data = usage(50_000, 50_000)
        assertEquals("100%", data.expensePercentLabel)
        assertEquals(0L, data.balance)
    }

    @Test
    fun incomeOnlyIsFullRemainingRing() {
        val data = usage(50_000, 0)
        assertEquals("0%", data.expensePercentLabel)
        assertEquals("100%", data.remainingPercentLabel)
        assertEquals(listOf(0f, 1f), FinancialChart.fractions(data.ring.slices))
    }

    @Test
    fun expenseOnlyHasNoPercentageAndNegativeBalance() {
        val data = usage(0, 50_000)
        assertNull(data.expensePercentLabel)
        assertNull(data.remainingPercentLabel)
        assertEquals(-50_000L, data.balance)
        assertEquals(listOf(1f, 0f), FinancialChart.fractions(data.ring.slices))
    }

    @Test
    fun noTransactionsHasEmptyRing() {
        val data = IncomeUsage.from(FinancialSummary.EMPTY)
        assertTrue(data.ring.isEmpty)
        assertNull(data.expensePercentLabel)
    }

    @Test
    fun tinyDeficitIsNotLabeledExactlyHundredPercent() {
        assertEquals(">100%", usage(1_000_000, 1_000_001).expensePercentLabel)
        assertEquals("<100%", usage(1_000_000, 999_999).expensePercentLabel)
        assertEquals("<0,1%", usage(1_000_000, 1).expensePercentLabel)
    }

    @Test
    fun largeValuesDoNotOverflowAndApproximationIsPreserved() {
        val data = usage(1, Long.MAX_VALUE, true)
        assertEquals("922337203685477580700%", data.expensePercentLabel)
        assertEquals(1 - Long.MAX_VALUE, data.balance)
        assertTrue(data.ring.isApproximate)
    }
}
