package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/** Padanan groupTransactionsByMonth / monthYearLabel Flutter. */
class TransactionGroupingTest {

    private val jakarta = ZoneId.of("Asia/Jakarta")

    private fun tx(id: String, isoDate: String, amount: Long = 10_000, type: TransactionType = TransactionType.EXPENSE) =
        TransactionModel(id, "t$id", amount, Instant.parse(isoDate), type, "Lainnya")

    @Test
    fun emptyList_givesNoGroups() {
        assertTrue(TransactionGrouping.groupByMonth(emptyList(), jakarta).isEmpty())
    }

    @Test
    fun indonesianLabels() {
        assertEquals("Januari 2026", TransactionGrouping.monthYearLabel(YearMonth.of(2026, 1)))
        assertEquals("Agustus 2026", TransactionGrouping.monthYearLabel(YearMonth.of(2026, 8)))
        assertEquals("Desember 2026", TransactionGrouping.monthYearLabel(YearMonth.of(2026, 12)))
    }

    @Test
    fun newestMonthFirst_andNewestTransactionFirstInsideMonth_evenIfInputUnsorted() {
        val groups = TransactionGrouping.groupByMonth(
            listOf(
                tx("a", "2026-11-05T02:00:00Z"),
                tx("b", "2026-12-07T02:00:00Z"),
                tx("c", "2026-12-01T02:00:00Z"),
                tx("d", "2025-12-31T02:00:00Z"),
            ),
            jakarta,
        )
        assertEquals(listOf("Desember 2026", "November 2026", "Desember 2025"), groups.map { it.label })
        assertEquals(listOf("b", "c"), groups[0].transactions.map { it.id })
    }

    @Test
    fun monthBoundary_followsGivenTimezone() {
        // 30 Nov 2026 17:30 UTC = 1 Des 2026 00:30 WIB (UTC+7).
        val item = tx("x", "2026-11-30T17:30:00Z")
        assertEquals("Desember 2026", TransactionGrouping.groupByMonth(listOf(item), jakarta).single().label)
        assertEquals("November 2026", TransactionGrouping.groupByMonth(listOf(item), ZoneOffset.UTC).single().label)
    }

    @Test
    fun yearBoundary_newYearInJakarta() {
        // 31 Des 2026 17:00 UTC = 1 Jan 2027 00:00 WIB.
        val group = TransactionGrouping.groupByMonth(listOf(tx("y", "2026-12-31T17:00:00Z")), jakarta).single()
        assertEquals(YearMonth.of(2027, 1), group.yearMonth)
        assertEquals("Januari 2027", group.label)
    }

    @Test
    fun monthlySummary_isPerGroup() {
        val groups = TransactionGrouping.groupByMonth(
            listOf(
                tx("1", "2026-12-02T02:00:00Z", 150_000, TransactionType.INCOME),
                tx("2", "2026-12-03T02:00:00Z", 25_000, TransactionType.EXPENSE),
                tx("3", "2026-11-03T02:00:00Z", 5_000, TransactionType.EXPENSE),
            ),
            jakarta,
        )
        assertEquals(125_000L, groups[0].summary.balance)
        assertEquals(-5_000L, groups[1].summary.balance)
    }
}
