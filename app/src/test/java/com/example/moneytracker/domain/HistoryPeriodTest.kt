package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryPeriodTest {
    private val zone = ZoneId.of("Asia/Jakarta")
    private fun tx(id: String, whenUtc: String): TransactionModel = TransactionModel(
        id = id, title = "Uji $id", amount = 10_000L, date = Instant.parse(whenUtc),
        type = TransactionType.EXPENSE, category = "Makanan",
    )
    private val data = listOf(
        tx("june", "2026-06-29T14:51:00Z"),
        tx("dec", "2026-12-12T23:30:00Z"),
        tx("prev", "2025-12-15T09:10:00Z"),
    )

    @Test fun defaultAllShowsEveryMonth() {
        assertEquals(3, HistoryPeriodLogic.filter(data, HistoryPeriod.All, zone).size)
    }
    @Test fun sortsNewestFirst() {
        assertEquals(listOf("dec", "june", "prev"), HistoryPeriodLogic.filter(data, HistoryPeriod.All, zone).map { it.id })
    }
    @Test fun yearFilterUsesLocalDate() {
        assertEquals(listOf("dec", "june"), HistoryPeriodLogic.filter(data, HistoryPeriod.Year(2026), zone).map { it.id })
    }
    @Test fun monthFilterIncludesOnlySelectedMonth() {
        assertEquals(listOf("june"), HistoryPeriodLogic.filter(data, HistoryPeriod.Month(YearMonth.of(2026,6)), zone).map { it.id })
    }
    @Test fun dateFilterDoesNotShiftAcrossUtc() {
        val period = HistoryPeriod.Date(LocalDate.of(2026,12,13))
        assertEquals(listOf("dec"), HistoryPeriodLogic.filter(data, period, zone).map { it.id })
    }
    @Test fun emptyDateDoesNotSuggestAccountEmpty() {
        assertTrue(HistoryPeriodLogic.filter(data, HistoryPeriod.Date(LocalDate.of(2024,2,29)), zone).isEmpty())
    }
    @Test fun monthIncludesOnlyMatchingYear() {
        assertTrue(HistoryPeriodLogic.includesMonth(HistoryPeriod.Month(YearMonth.of(2026,12)), YearMonth.of(2026,12)))
        assertFalse(HistoryPeriodLogic.includesMonth(HistoryPeriod.Month(YearMonth.of(2026,12)), YearMonth.of(2025,12)))
    }
    @Test fun yearIncludesOnlyMatchingYear() {
        assertTrue(HistoryPeriodLogic.includesMonth(HistoryPeriod.Year(2026), YearMonth.of(2026,1)))
        assertFalse(HistoryPeriodLogic.includesMonth(HistoryPeriod.Year(2026), YearMonth.of(2025,12)))
    }
    @Test fun decemberToJanuaryAndBack() {
        val month = YearMonth.of(2026,12)
        assertEquals(YearMonth.of(2027,1), month.plusMonths(1))
        assertEquals(YearMonth.of(2026,12), month.plusMonths(1).minusMonths(1))
    }
    @Test fun calendarStartsOnMonday() {
        val rows = HistoryCalendarGrid.rows(YearMonth.of(2026,6))
        assertEquals(1, rows.first().first())
        assertEquals(7, rows.first().last())
    }
    @Test fun calendarLeapFebruary() {
        assertEquals(29, HistoryCalendarGrid.rows(YearMonth.of(2028,2)).flatten().filterNotNull().size)
    }
    @Test fun calendarNonLeapFebruary() {
        assertEquals(28, HistoryCalendarGrid.rows(YearMonth.of(2027,2)).flatten().filterNotNull().size)
    }
    @Test fun aprilHasNo31() {
        assertFalse(HistoryCalendarGrid.rows(YearMonth.of(2026,4)).flatten().contains(31))
    }
    @Test fun clampedDayForNewMonth() {
        assertEquals(28, HistoryCalendarGrid.clampedDay(YearMonth.of(2027,2), 31))
    }
    @Test fun codecKeepsAll() {
        assertEquals(HistoryPeriod.All, HistoryPeriodCodec.decode(HistoryPeriodCodec.encode(HistoryPeriod.All)))
    }
    @Test fun codecKeepsYear() {
        val period = HistoryPeriod.Year(2026)
        assertEquals(period, HistoryPeriodCodec.decode(HistoryPeriodCodec.encode(period)))
    }
    @Test fun codecKeepsMonth() {
        val period = HistoryPeriod.Month(YearMonth.of(2026,12))
        assertEquals(period, HistoryPeriodCodec.decode(HistoryPeriodCodec.encode(period)))
    }
    @Test fun codecKeepsDate() {
        val period = HistoryPeriod.Date(LocalDate.of(2026,6,29))
        assertEquals(period, HistoryPeriodCodec.decode(HistoryPeriodCodec.encode(period)))
    }
    @Test fun invalidCodecDoesNotCrash() {
        assertNull(HistoryPeriodCodec.decode(listOf("date","not-a-date")))
    }
    @Test fun allDoesNotMutateOriginalOrderOrList() {
        val original = data.toList()
        HistoryPeriodLogic.filter(data, HistoryPeriod.All, zone)
        assertEquals(original, data)
    }
    @Test fun returningToAllRestoresEntireSet() {
        assertEquals(1, HistoryPeriodLogic.filter(data, HistoryPeriod.Month(YearMonth.of(2026,6)), zone).size)
        assertEquals(3, HistoryPeriodLogic.filter(data, HistoryPeriod.All, zone).size)
    }
}
