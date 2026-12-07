package com.example.moneytracker.utils

import com.example.moneytracker.domain.TransactionGrouping
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Teks tanggal Bahasa Indonesia untuk dashboard dan form.
 *
 * Asal format (Flutter, `intl` locale `id_ID`):
 * - Tile riwayat : `DateFormat('d MMM yyyy, HH:mm', 'id_ID')` -> "21 Sep 2026, 23.36"
 *   (locale Indonesia memakai titik sebagai pemisah jam, terlihat juga di HP saat uji Tahap 4).
 * - Tombol tanggal form : `DateFormat('EEEE, d MMMM yyyy', 'id_ID')` -> "Senin, 7 Desember 2026".
 *
 * Ditulis manual (tanpa data locale HP), sama seperti RupiahFormatter,
 * supaya hasilnya sama di semua HP dan bisa diuji.
 */
object DateLabels {

    private val SHORT_MONTHS = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
    )

    private val DAY_NAMES = mapOf(
        DayOfWeek.MONDAY to "Senin",
        DayOfWeek.TUESDAY to "Selasa",
        DayOfWeek.WEDNESDAY to "Rabu",
        DayOfWeek.THURSDAY to "Kamis",
        DayOfWeek.FRIDAY to "Jumat",
        DayOfWeek.SATURDAY to "Sabtu",
        DayOfWeek.SUNDAY to "Minggu",
    )

    /** "21 Sep 2026, 23.36" pada zona [zoneId]. */
    fun shortDateTime(instant: Instant, zoneId: ZoneId): String {
        val time = instant.atZone(zoneId)
        val hour = time.hour.toString().padStart(2, '0')
        val minute = time.minute.toString().padStart(2, '0')
        return "${time.dayOfMonth} ${SHORT_MONTHS[time.monthValue - 1]} ${time.year}, $hour.$minute"
    }

    /** "Senin, 7 Desember 2026". Nama bulan dari [TransactionGrouping] supaya satu sumber. */
    fun longDate(date: LocalDate): String =
        "${DAY_NAMES.getValue(date.dayOfWeek)}, ${date.dayOfMonth} " +
            TransactionGrouping.monthYearLabel(YearMonth.from(date))
}
