package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryYearPagesTest {
    @Test fun year2026Shows2020Through2031() {
        assertEquals(2020, HistoryYearPages.pageStart(2026))
        assertEquals((2020..2031).toList(), HistoryYearPages.years(2020))
    }
    @Test fun year2019StillPresent() {
        val year = 2019
        assertTrue(year in HistoryYearPages.years(HistoryYearPages.pageStart(year)))
    }
    @Test fun year2044StillPresent() {
        val year = 2044
        assertTrue(year in HistoryYearPages.years(HistoryYearPages.pageStart(year)))
    }
    @Test fun yearOneNeverUnderflows() {
        assertEquals(1, HistoryYearPages.pageStart(1))
        assertEquals(1, HistoryYearPages.previous(1))
    }
    @Test fun year9999RemainsSelectable() {
        assertTrue(9999 in HistoryYearPages.years(HistoryYearPages.pageStart(9999)))
    }
    @Test fun finalYearPageStopsAt9999() {
        assertEquals(9999, HistoryYearPages.years(9988).last())
        assertEquals(9988, HistoryYearPages.next(9988))
    }
    @Test fun nextAndPreviousPagesWork() {
        assertEquals(2032, HistoryYearPages.next(2020))
        assertEquals(2020, HistoryYearPages.previous(2032))
    }
}
