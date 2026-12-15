package com.example.moneytracker.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Label lengkap untuk riwayat, memakai zona sama dengan filter & dashboard. */
object HistoryDateTimeLabel {
    private val formatter = DateTimeFormatter.ofPattern(
        "EEEE, d MMMM uuuu, HH.mm",
        Locale.forLanguageTag("id-ID"),
    )

    fun format(instant: Instant, zoneId: ZoneId): String =
        formatter.format(instant.atZone(zoneId))
}
