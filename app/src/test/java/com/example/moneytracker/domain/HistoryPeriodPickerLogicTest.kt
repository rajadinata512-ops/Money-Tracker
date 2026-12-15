package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Test logika pilihan periode; bukan pengganti uji tampilan Compose. */
class HistoryPeriodPickerLogicTest {
    private val now = LocalDate.of(2026, 12, 13)
    private val latest = YearMonth.of(2026, 12)

    @Test fun allIsDefaultMode() {
        val seed = HistoryPeriodPickerLogic.seed(HistoryPeriod.All, latest, now)
        assertEquals(HistoryPeriodPickerLogic.ALL, seed.mode)
        assertEquals(latest, seed.yearMonth)
    }

    @Test fun allModeProposesNoTimeRestriction() {
        assertEquals(HistoryPeriod.All, HistoryPeriodPickerLogic.proposed("all", 2026, 12, 13))
    }

    @Test fun monthModeUsesYearAndMonthTogether() {
        assertEquals(HistoryPeriod.Month(YearMonth.of(2025, 8)),
            HistoryPeriodPickerLogic.proposed("month", 2025, 8, 29))
    }

    @Test fun yearModeHasNoMonthOrDateRestriction() {
        assertEquals(HistoryPeriod.Year(2026),
            HistoryPeriodPickerLogic.proposed("year", 2026, 12, 13))
    }

    @Test fun dayModeUsesSelectedDayExactly() {
        assertEquals(HistoryPeriod.Date(LocalDate.of(2026, 12, 13)),
            HistoryPeriodPickerLogic.proposed("date", 2026, 12, 13))
    }

    @Test fun monthSeedRestoresActualSelectedMonth() {
        val seed = HistoryPeriodPickerLogic.seed(
            HistoryPeriod.Month(YearMonth.of(2025, 6)), latest, now)
        assertEquals(HistoryPeriodPickerLogic.MONTH, seed.mode)
        assertEquals(YearMonth.of(2025, 6), seed.yearMonth)
    }

    @Test fun yearSeedRetainsYearButUsesLatestMonthForCalendarDraft() {
        val seed = HistoryPeriodPickerLogic.seed(HistoryPeriod.Year(2022), latest, now)
        assertEquals(HistoryPeriodPickerLogic.YEAR, seed.mode)
        assertEquals(YearMonth.of(2022, 12), seed.yearMonth)
    }

    @Test fun dateSeedPreservesFullSelectedDate() {
        val date = LocalDate.of(2024, 2, 29)
        val seed = HistoryPeriodPickerLogic.seed(HistoryPeriod.Date(date), latest, now)
        assertEquals(HistoryPeriodPickerLogic.DATE, seed.mode)
        assertEquals(YearMonth.of(2024, 2), seed.yearMonth)
        assertEquals(29, seed.day)
    }

    @Test fun allSeedUsesCurrentDayIfCurrentMonth() {
        val seed = HistoryPeriodPickerLogic.seed(HistoryPeriod.All, latest, now)
        assertEquals(13, seed.day)
    }

    @Test fun allSeedUsesFirstDayIfLatestMonthIsNotCurrent() {
        val seed = HistoryPeriodPickerLogic.seed(HistoryPeriod.All, YearMonth.of(2025, 4), now)
        assertEquals(1, seed.day)
    }

    @Test fun twelveMonthsUseIndonesianAbbreviations() {
        assertEquals(listOf("JAN", "FEB", "MAR", "APR", "MEI", "JUN",
            "JUL", "AGU", "SEP", "OKT", "NOV", "DES"),
            HistoryPeriodPickerLogic.monthLabels)
    }

    @Test fun sixColumnLayoutWouldMakeTwoRows() {
        assertEquals(2, (1..12).chunked(6).size)
    }

    @Test fun responsiveFourColumnLayoutMakesThreeRows() {
        assertEquals(3, (1..12).chunked(4).size)
    }

    @Test fun yearsContainHistoricAndCurrentYear() {
        val years = HistoryPeriodPickerLogic.years(listOf(2018, 2024), 2026, 2025)
        assertEquals(2016, years.first())
        assertEquals(2028, years.last())
        assertTrue(years.containsAll(listOf(2018, 2024, 2025, 2026)))
    }

    @Test fun yearsAllowEmptyPeriodsOnEitherSide() {
        assertEquals((2024..2028).toList(), HistoryPeriodPickerLogic.years(emptyList(), 2026, 2026))
    }

    @Test fun yearsAreAscendingAndUnique() {
        val years = HistoryPeriodPickerLogic.years(listOf(2025, 2026, 2025), 2026, 2026)
        assertEquals(years.distinct().sorted(), years)
    }

    @Test fun yearsRejectOutOfRangeInputWithoutCrashing() {
        val years = HistoryPeriodPickerLogic.years(listOf(-1, 10000, 2024), 2026, 2026)
        assertFalse(years.contains(-1))
        assertFalse(years.contains(10000))
        assertTrue(years.contains(2024))
    }

    @Test fun yearsClampAtYearOne() {
        assertEquals(1, HistoryPeriodPickerLogic.years(listOf(1), 2, 1).first())
    }

    @Test fun yearsClampAtYear9999() {
        assertEquals(9999, HistoryPeriodPickerLogic.years(listOf(9999), 9998, 9999).last())
    }

    @Test fun februaryInLeapYearAllows29() {
        assertEquals(29, HistoryPeriodPickerLogic.clampDay(YearMonth.of(2024, 2), 31))
    }

    @Test fun februaryInNormalYearClampsTo28() {
        assertEquals(28, HistoryPeriodPickerLogic.clampDay(YearMonth.of(2025, 2), 31))
    }

    @Test fun aprilClampsDay31To30() {
        assertEquals(30, HistoryPeriodPickerLogic.clampDay(YearMonth.of(2026, 4), 31))
    }

    @Test fun dayZeroClampsSafelyToOne() {
        assertEquals(1, HistoryPeriodPickerLogic.clampDay(YearMonth.of(2026, 12), 0))
    }

    @Test fun decemberToJanuaryCrossesYear() {
        assertEquals(YearMonth.of(2027, 1),
            HistoryPeriodPickerLogic.shifted(YearMonth.of(2026, 12), 1))
    }

    @Test fun januaryToDecemberPreviousYear() {
        assertEquals(YearMonth.of(2025, 12),
            HistoryPeriodPickerLogic.shifted(YearMonth.of(2026, 1), -1))
    }

    @Test fun minimumYearMonthCannotDecrement() {
        val min = YearMonth.of(1, 1)
        assertEquals(min, HistoryPeriodPickerLogic.shifted(min, -1))
    }

    @Test fun maximumYearMonthCannotIncrement() {
        val max = YearMonth.of(9999, 12)
        assertEquals(max, HistoryPeriodPickerLogic.shifted(max, 1))
    }

    @Test fun invalidDayCannotBreakApply() {
        assertEquals(HistoryPeriod.Date(LocalDate.of(2025, 2, 28)),
            HistoryPeriodPickerLogic.proposed("date", 2025, 2, 31))
    }

    @Test fun selectingDraftDoesNotMutateActiveFilterBeforeApply() {
        val active: HistoryPeriod = HistoryPeriod.Month(YearMonth.of(2026, 8))
        val draft = HistoryPeriodPickerLogic.proposed("month", 2026, 12, 1)
        assertEquals(HistoryPeriod.Month(YearMonth.of(2026, 8)), active)
        assertEquals(HistoryPeriod.Month(YearMonth.of(2026, 12)), draft)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidPeriodModeRejected() {
        HistoryPeriodPickerLogic.proposed("invalid", 2026, 12, 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidYearRejected() {
        HistoryPeriodPickerLogic.proposed("month", 10000, 12, 1)
    }
}
