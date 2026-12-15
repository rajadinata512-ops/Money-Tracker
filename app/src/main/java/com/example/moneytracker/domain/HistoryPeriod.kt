package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Filter lokal untuk SATU sesi; tidak mengubah listener Firestore atau saldo dashboard. */
sealed interface HistoryPeriod {
    data object All : HistoryPeriod
    data class Year(val value: Int) : HistoryPeriod {
        init { require(value in 1..9999) }
    }
    data class Month(val value: YearMonth) : HistoryPeriod
    data class Date(val value: LocalDate) : HistoryPeriod
}

/** Operasi deterministik, waktu lokal mengikuti cara aplikasi mengelompokkan transaksi. */
object HistoryPeriodLogic {
    private val monthFormat = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.forLanguageTag("id-ID"))
    private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM uuuu", Locale.forLanguageTag("id-ID"))

    fun label(period: HistoryPeriod): String = when (period) {
        HistoryPeriod.All -> "Semua transaksi"
        is HistoryPeriod.Year -> "Tahun ${period.value}"
        is HistoryPeriod.Month -> monthFormat.format(period.value.atDay(1))
        is HistoryPeriod.Date -> dateFormat.format(period.value)
    }

    fun includesMonth(period: HistoryPeriod, month: YearMonth): Boolean = when (period) {
        HistoryPeriod.All -> true
        is HistoryPeriod.Year -> month.year == period.value
        is HistoryPeriod.Month -> month == period.value
        is HistoryPeriod.Date -> month == YearMonth.from(period.value)
    }

    fun matches(period: HistoryPeriod, instant: Instant, zoneId: ZoneId): Boolean {
        if (period == HistoryPeriod.All) return true
        val date = instant.atZone(zoneId).toLocalDate()
        return when (period) {
            HistoryPeriod.All -> true
            is HistoryPeriod.Year -> date.year == period.value
            is HistoryPeriod.Month -> YearMonth.from(date) == period.value
            is HistoryPeriod.Date -> date == period.value
        }
    }

    fun filter(items: List<TransactionModel>, period: HistoryPeriod, zoneId: ZoneId): List<TransactionModel> =
        items.asSequence()
            .filter { matches(period, it.date, zoneId) }
            .sortedWith(compareByDescending<TransactionModel> { it.date }.thenBy { it.id })
            .toList()
}

/** Representasi aman untuk rememberSaveable: tidak menyimpan transaksi atau identitas pengguna. */
object HistoryPeriodCodec {
    fun encode(period: HistoryPeriod): List<String> = when (period) {
        HistoryPeriod.All -> listOf("all")
        is HistoryPeriod.Year -> listOf("year", period.value.toString())
        is HistoryPeriod.Month -> listOf("month", period.value.toString())
        is HistoryPeriod.Date -> listOf("date", period.value.toString())
    }

    fun decode(parts: List<String>): HistoryPeriod? = try {
        when (parts.firstOrNull()) {
            "all" -> HistoryPeriod.All
            "year" -> HistoryPeriod.Year(parts[1].toInt())
            "month" -> HistoryPeriod.Month(YearMonth.parse(parts[1]))
            "date" -> HistoryPeriod.Date(LocalDate.parse(parts[1]))
            else -> null
        }
    } catch (_: java.time.DateTimeException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    }
}

/** Grid kalender Senin–Minggu; null adalah sel kosong sebelum/sesudah bulan. */
object HistoryCalendarGrid {
    fun rows(month: YearMonth): List<List<Int?>> {
        val leading = month.atDay(1).dayOfWeek.value - 1 // Senin = 1
        val cells = MutableList<Int?>(leading) { null }
        (1..month.lengthOfMonth()).forEach { cells += it }
        while (cells.size % 7 != 0) cells += null
        return cells.chunked(7)
    }

    fun clampedDay(month: YearMonth, requestedDay: Int): Int =
        requestedDay.coerceIn(1, month.lengthOfMonth())
}
