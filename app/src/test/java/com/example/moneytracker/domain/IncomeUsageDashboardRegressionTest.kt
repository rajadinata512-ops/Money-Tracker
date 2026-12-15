package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.utils.RupiahFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Test sumber data grafis: ring mengikuti pengeluaran terhadap pemasukan, bukan dua nilai setara. */
class IncomeUsageDashboardRegressionTest {
    private fun transaction(id: String, type: TransactionType, amount: Long) = TransactionModel(
        id = id,
        title = id,
        amount = amount,
        date = Instant.parse("2026-12-15T00:00:00Z"),
        type = type,
        category = if (type == TransactionType.INCOME) "Gaji" else "Makanan",
    )

    private fun usage(income: Long?, expense: Long?): IncomeUsage {
        val items = listOfNotNull(
            income?.let { transaction("income", TransactionType.INCOME, it) },
            expense?.let { transaction("expense", TransactionType.EXPENSE, it) },
        )
        return IncomeUsage.from(TransactionCalculator.summarize(items))
    }

    @Test fun screenshotIncomeAndExpenseHaveCorrectRemainingBalance() {
        val result = usage(1_122_000L, 1_068_100L)
        assertEquals(1_122_000L, result.income)
        assertEquals(1_068_100L, result.expense)
        assertEquals(53_900L, result.balance)
        assertEquals("95,2%", result.expensePercentLabel)
        assertEquals(listOf(1_068_100L, 53_900L), result.ring.slices.map { it.amount })
    }

    @Test fun overspendingUsesNegativeBalanceNotNegativeRingArc() {
        val result = usage(1_000_000L, 1_200_000L)
        assertEquals("120%", result.expensePercentLabel)
        assertEquals(-200_000L, result.balance)
        assertEquals("-Rp200.000", RupiahFormatter.format(result.balance))
        assertEquals(listOf(1_000_000L, 0L), result.ring.slices.map { it.amount })
        assertEquals(listOf(1f, 0f), FinancialChart.fractions(result.ring.slices))
    }

    @Test fun withoutIncomeRatioIsUndefinedButDeficitIsStillShown() {
        val result = usage(null, 55_000L)
        assertNull(result.expensePercentLabel)
        assertEquals(-55_000L, result.balance)
        assertEquals(listOf(55_000L, 0L), result.ring.slices.map { it.amount })
    }

    @Test fun incomeWithoutExpensesLeavesFullGreenRemainder() {
        val result = usage(100_000L, null)
        assertEquals("0%", result.expensePercentLabel)
        assertEquals(100_000L, result.balance)
        assertEquals(listOf(0L, 100_000L), result.ring.slices.map { it.amount })
    }

    @Test fun exactBreakEvenHasNoDeficit() {
        val result = usage(70_000L, 70_000L)
        assertEquals("100%", result.expensePercentLabel)
        assertEquals(0L, result.balance)
    }

    @Test fun noTransactionsHasEmptyRing() {
        val result = usage(null, null)
        assertTrue(result.ring.isEmpty)
        assertEquals(0L, result.balance)
    }
}
