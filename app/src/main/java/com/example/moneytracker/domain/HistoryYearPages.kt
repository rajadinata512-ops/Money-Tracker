package com.example.moneytracker.domain

/** Kelompok 12 tahun untuk pemilihan periode; angka 1..9999, tanpa dependensi Android. */
object HistoryYearPages {
    const val PER_PAGE: Int = 12
    const val LAST_PAGE_START: Int = 9988

    /** Basis 2020 menampilkan 2020–2031 pada tahun 2026, seperti contoh UI. */
    fun pageStart(year: Int): Int {
        require(year in 1..9999) { "Tahun di luar kalender" }
        return (2020 + Math.floorDiv(year - 2020, PER_PAGE) * PER_PAGE)
            .coerceIn(1, LAST_PAGE_START)
    }

    fun years(start: Int): List<Int> = (start..(start + PER_PAGE - 1).coerceAtMost(9999))
        .filter { it in 1..9999 }

    fun previous(start: Int): Int = (start - PER_PAGE).coerceAtLeast(1)
    fun next(start: Int): Int = (start + PER_PAGE).coerceAtMost(LAST_PAGE_START)
}
