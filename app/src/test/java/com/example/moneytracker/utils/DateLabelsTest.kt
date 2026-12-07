package com.example.moneytracker.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DateLabelsTest {

    private val jakarta = ZoneId.of("Asia/Jakarta")

    @Test
    fun shortDateTime_matchesFlutterIndonesianFormat() {
        // 21 Sep 2026 16:36 UTC = 23.36 WIB (UTC+7).
        assertEquals("21 Sep 2026, 23.36", DateLabels.shortDateTime(Instant.parse("2026-09-21T16:36:00Z"), jakarta))
        // Jam & menit selalu dua digit.
        assertEquals("1 Agu 2026, 07.05", DateLabels.shortDateTime(Instant.parse("2026-08-01T00:05:00Z"), jakarta))
    }

    @Test
    fun shortDateTime_followsZone() {
        // 30 Nov 17.30 UTC = 1 Des 00.30 WIB.
        assertEquals("1 Des 2026, 00.30", DateLabels.shortDateTime(Instant.parse("2026-11-30T17:30:00Z"), jakarta))
    }

    @Test
    fun longDate_hasIndonesianDayAndMonth() {
        assertEquals("Senin, 7 Desember 2026", DateLabels.longDate(LocalDate.of(2026, 12, 7)))
        assertEquals("Minggu, 13 September 2026", DateLabels.longDate(LocalDate.of(2026, 9, 13)))
    }
}
