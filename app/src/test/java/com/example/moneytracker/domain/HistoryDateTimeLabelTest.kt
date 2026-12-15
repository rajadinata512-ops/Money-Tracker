package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class HistoryDateTimeLabelTest {
    private val jakarta = ZoneId.of("Asia/Jakarta")

    @Test fun burgerBangorDateAndTimeIndonesian() {
        val instant = Instant.parse("2026-06-29T14:51:00Z")
        assertEquals("Senin, 29 Juni 2026, 21.51", HistoryDateTimeLabel.format(instant, jakarta))
    }

    @Test fun midnightBoundaryRespectsLocalZone() {
        assertEquals(
            "Selasa, 1 Desember 2026, 00.00",
            HistoryDateTimeLabel.format(Instant.parse("2026-11-30T17:00:00Z"), jakarta),
        )
    }

    @Test fun utcUsesUtcOnlyWhenRequested() {
        assertEquals(
            "Senin, 30 November 2026, 17.00",
            HistoryDateTimeLabel.format(Instant.parse("2026-11-30T17:00:00Z"), ZoneId.of("UTC")),
        )
    }
}
