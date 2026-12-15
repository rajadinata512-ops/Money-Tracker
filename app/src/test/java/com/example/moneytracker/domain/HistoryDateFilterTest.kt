package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class HistoryDateFilterTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")
    private val utc = ZoneId.of("UTC")
    private fun tx(id: String, timestamp: String) =
        TransactionModel(id, id, 1000L, Instant.parse(timestamp), TransactionType.EXPENSE, "Makanan")

    @Test fun decemberStartsAtLocalMidnight() {
        val before = tx("before", "2026-11-30T16:59:59Z")
        val after = tx("after", "2026-11-30T17:00:00Z")
        assertEquals(listOf(after), HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(listOf(after, before), jakarta))
    }

    @Test fun utcAndLocalZoneCanGiveDifferentMonth() {
        val boundary = tx("boundary", "2026-11-30T17:00:00Z")
        assertTrue(HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(listOf(boundary), utc).isEmpty())
        assertEquals(listOf(boundary), HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(listOf(boundary), jakarta))
    }

    @Test fun dayMatchesOnlyChosenMonthAndYear() {
        val correct = tx("correct", "2026-12-05T04:00:00Z")
        val otherMonth = tx("otherMonth", "2026-11-05T04:00:00Z")
        val otherYear = tx("otherYear", "2025-12-05T04:00:00Z")
        val otherDay = tx("otherDay", "2026-12-06T04:00:00Z")
        assertEquals(
            listOf(correct),
            HistoryDateFilter(YearMonth.of(2026, 12), 5)
                .applyTo(listOf(otherDay, correct, otherYear, otherMonth), jakarta),
        )
    }

    @Test fun dayZeroIncludesEntireMonth() {
        val a = tx("a", "2026-12-01T04:00:00Z")
        val b = tx("b", "2026-12-31T16:59:00Z")
        assertEquals(listOf(b, a), HistoryDateFilter(YearMonth.of(2026, 12), 0).applyTo(listOf(a, b), jakarta))
    }

    @Test fun itemsSortedNewestFirst() {
        val a = tx("a", "2026-12-01T04:00:00Z")
        val b = tx("b", "2026-12-02T04:00:00Z")
        val c = tx("c", "2026-12-03T04:00:00Z")
        assertEquals(listOf(c, b, a), HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(listOf(b, a, c), jakarta))
    }

    @Test fun timestampTieBreakUsesStableId() {
        val b = tx("b", "2026-12-02T04:00:00Z")
        val a = tx("a", "2026-12-02T04:00:00Z")
        assertEquals(listOf(a, b), HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(listOf(b, a), jakarta))
    }

    @Test fun noTransactionsForDayReturnsEmpty() {
        val a = tx("a", "2026-12-01T04:00:00Z")
        assertTrue(HistoryDateFilter(YearMonth.of(2026, 12), 2).applyTo(listOf(a), jakarta).isEmpty())
    }

    @Test fun noTransactionsAtAllReturnsEmpty() {
        assertEquals(emptyList<TransactionModel>(), HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(emptyList(), jakarta))
    }

    @Test fun leapFebruary29Accepted() {
        val leap = tx("leap", "2024-02-29T04:00:00Z")
        assertEquals(listOf(leap), HistoryDateFilter(YearMonth.of(2024, 2), 29).applyTo(listOf(leap), jakarta))
    }

    @Test(expected = IllegalArgumentException::class) fun nonLeapFebruary29Rejected() {
        HistoryDateFilter(YearMonth.of(2026, 2), 29)
    }

    @Test(expected = IllegalArgumentException::class) fun february30Rejected() {
        HistoryDateFilter(YearMonth.of(2024, 2), 30)
    }

    @Test(expected = IllegalArgumentException::class) fun april31Rejected() {
        HistoryDateFilter(YearMonth.of(2026, 4), 31)
    }

    @Test(expected = IllegalArgumentException::class) fun negativeDayRejected() {
        HistoryDateFilter(YearMonth.of(2026, 12), -1)
    }

    @Test fun decemberToJanuaryYearBoundary() {
        val december = tx("december", "2026-12-01T04:00:00Z")
        val january = tx("january", "2027-01-01T04:00:00Z")
        val month = YearMonth.of(2026, 12).plusMonths(1)
        assertEquals(YearMonth.of(2027, 1), month)
        assertEquals(listOf(january), HistoryDateFilter(month).applyTo(listOf(december, january), jakarta))
    }

    @Test fun januaryToPreviousDecemberYearBoundary() {
        val december = tx("december", "2026-12-01T04:00:00Z")
        val january = tx("january", "2027-01-01T04:00:00Z")
        val month = YearMonth.of(2027, 1).minusMonths(1)
        assertEquals(YearMonth.of(2026, 12), month)
        assertEquals(listOf(december), HistoryDateFilter(month).applyTo(listOf(december, january), jakarta))
    }

    @Test fun newTransactionInSelectedMonthAppears() {
        val original = tx("old", "2026-12-01T04:00:00Z")
        val added = tx("new", "2026-12-02T04:00:00Z")
        val filter = HistoryDateFilter(YearMonth.of(2026, 12))
        assertEquals(listOf(original), filter.applyTo(listOf(original), jakarta))
        assertEquals(listOf(added, original), filter.applyTo(listOf(original, added), jakarta))
    }

    @Test fun editedTransactionDateMovesOutOfMonth() {
        val original = tx("id-stabil", "2026-12-02T04:00:00Z")
        val edited = original.copy(date = Instant.parse("2027-01-02T04:00:00Z"))
        assertEquals(listOf(original), HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(listOf(original), jakarta))
        assertTrue(HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(listOf(edited), jakarta).isEmpty())
        assertEquals(listOf(edited), HistoryDateFilter(YearMonth.of(2027, 1)).applyTo(listOf(edited), jakarta))
    }

    @Test fun deletedTransactionDisappearsOnNextSnapshot() {
        val gone = tx("gone", "2026-12-02T04:00:00Z")
        val kept = tx("kept", "2026-12-01T04:00:00Z")
        val filter = HistoryDateFilter(YearMonth.of(2026, 12))
        assertEquals(2, filter.applyTo(listOf(gone, kept), jakarta).size)
        assertEquals(listOf(kept), filter.applyTo(listOf(kept), jakarta))
    }

    @Test fun outputDoesNotModifySourceList() {
        val a = tx("a", "2026-12-01T04:00:00Z")
        val b = tx("b", "2026-12-02T04:00:00Z")
        val unsorted = listOf(a, b)
        HistoryDateFilter(YearMonth.of(2026, 12)).applyTo(unsorted, jakarta)
        assertEquals(listOf(a, b), unsorted)
    }

    @Test fun filterDoesNotAffectOtherMonthsOrAccounts() {
        val accountA = listOf(tx("a", "2026-12-01T04:00:00Z"))
        val accountB = listOf(tx("b", "2026-12-02T04:00:00Z"))
        val filter = HistoryDateFilter(YearMonth.of(2026, 12))
        assertEquals(listOf("a"), filter.applyTo(accountA, jakarta).map { it.id })
        assertEquals(listOf("b"), filter.applyTo(accountB, jakarta).map { it.id })
    }
}
