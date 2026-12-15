package com.example.moneytracker.domain

import java.time.LocalDate
import java.time.YearMonth

/**
 * Aturan pilihan sementara bottom sheet. Murni Kotlin/JVM, tidak mengakses
 * Firestore, saldo, maupun state UI. [HistoryPeriod] tetap sumber filter tunggal.
 */
object HistoryPeriodPickerLogic {
    const val ALL = "all"
    const val DATE = "date"
    const val MONTH = "month"
    const val YEAR = "year"

    val monthLabels = listOf(
        "JAN", "FEB", "MAR", "APR", "MEI", "JUN",
        "JUL", "AGU", "SEP", "OKT", "NOV", "DES",
    )

    data class Seed(val mode: String, val yearMonth: YearMonth, val day: Int)

    fun seed(initial: HistoryPeriod, latestMonth: YearMonth, today: LocalDate): Seed {
        val proposed = when (initial) {
            HistoryPeriod.All -> latestMonth
            is HistoryPeriod.Year -> YearMonth.of(initial.value, latestMonth.monthValue)
            is HistoryPeriod.Month -> initial.value
            is HistoryPeriod.Date -> YearMonth.from(initial.value)
        }
        // Picker Android hanya menampilkan tahun 1..9999. Perlindungan defensif
        // bila tanggal eksternal berada di luar rentang form yang didukung.
        val safeMonth = YearMonth.of(proposed.year.coerceIn(1, 9999), proposed.monthValue)
        val initialDay = (initial as? HistoryPeriod.Date)?.value?.dayOfMonth
            ?: if (safeMonth == YearMonth.from(today)) today.dayOfMonth else 1
        val mode = when (initial) {
            HistoryPeriod.All -> ALL
            is HistoryPeriod.Year -> YEAR
            is HistoryPeriod.Month -> MONTH
            is HistoryPeriod.Date -> DATE
        }
        return Seed(mode, safeMonth, clampDay(safeMonth, initialDay))
    }

    /**
     * Tahun lama dan terbaru milik pengguna selalu ikut; tambahan 2 tahun kiri
     * dan kanan agar periode kosong bisa dipilih. UI merendernya secara lazy.
     */
    fun years(availableYears: List<Int>, currentYear: Int, chosenYear: Int): List<Int> {
        val anchors = (availableYears + currentYear + chosenYear).filter { it in 1..9999 }
        val min = (anchors.minOrNull() ?: currentYear.coerceIn(1, 9999))
        val max = (anchors.maxOrNull() ?: currentYear.coerceIn(1, 9999))
        val start = (min - 2).coerceAtLeast(1)
        val end = (max + 2).coerceAtMost(9999)
        return (start..end).toList()
    }

    fun clampDay(month: YearMonth, day: Int): Int = day.coerceIn(1, month.lengthOfMonth())

    fun shifted(month: YearMonth, delta: Long): YearMonth {
        if (delta < 0 && month == YearMonth.of(1, 1)) return month
        if (delta > 0 && month == YearMonth.of(9999, 12)) return month
        val shifted = month.plusMonths(delta)
        return if (shifted.year in 1..9999) shifted else month
    }

    fun proposed(mode: String, year: Int, month: Int, day: Int): HistoryPeriod {
        if (mode == ALL) return HistoryPeriod.All
        require(year in 1..9999 && month in 1..12)
        val ym = YearMonth.of(year, month)
        return when (mode) {
            YEAR -> HistoryPeriod.Year(year)
            MONTH -> HistoryPeriod.Month(ym)
            DATE -> HistoryPeriod.Date(ym.atDay(clampDay(ym, day)))
            else -> throw IllegalArgumentException("Mode periode tidak dikenal")
        }
    }
}
