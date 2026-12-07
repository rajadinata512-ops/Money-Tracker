package com.example.moneytracker.utils

/**
 * Format rupiah: `Rp150.000`, `-Rp25.000`.
 *
 * Asal format: prompt proyek meminta "Rp150.000" (tanpa spasi). Flutter lama
 * memakai `NumberFormat.currency(locale: 'id_ID', symbol: 'Rp ')` yang
 * menghasilkan "Rp 150.000" (dengan spasi). Pemisah ribuan tetap titik
 * (gaya Indonesia), tanpa angka desimal (`decimalDigits: 0`).
 *
 * Ditulis manual (tanpa NumberFormat/Locale) supaya hasilnya sama di semua
 * HP, tidak bergantung pada data locale perangkat.
 */
object RupiahFormatter {

    fun format(amount: Long): String {
        val sign = if (amount < 0) "-" else ""
        // Digit diambil dari teks angka, bukan dari abs(amount): abs(Long.MIN_VALUE)
        // tidak bisa diwakili Long. Dengan cara ini Long.MIN_VALUE pun tepat:
        // -Rp9.223.372.036.854.775.808.
        val digits = amount.toString().removePrefix("-")
        return sign + "Rp" + groupThousands(digits)
    }

    /** "1500000" -> "1.500.000": sisipkan titik setiap 3 digit dari kanan. */
    private fun groupThousands(digits: String): String {
        val result = StringBuilder()
        digits.forEachIndexed { index, char ->
            val remaining = digits.length - index
            result.append(char)
            if (remaining > 1 && remaining % 3 == 1) result.append('.')
        }
        return result.toString()
    }
}
