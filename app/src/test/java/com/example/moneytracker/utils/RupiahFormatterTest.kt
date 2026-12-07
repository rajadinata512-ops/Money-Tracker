package com.example.moneytracker.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/** Format "Rp150.000" (tanpa spasi, titik ribuan) sesuai prompt proyek. */
class RupiahFormatterTest {

    @Test
    fun formatsWithDotSeparators_noSpace() {
        assertEquals("Rp0", RupiahFormatter.format(0))
        assertEquals("Rp500", RupiahFormatter.format(500))
        assertEquals("Rp1.000", RupiahFormatter.format(1_000))
        assertEquals("Rp150.000", RupiahFormatter.format(150_000))
        assertEquals("Rp1.500.000", RupiahFormatter.format(1_500_000))
        assertEquals("Rp999.999.999.999", RupiahFormatter.format(999_999_999_999))
    }

    @Test
    fun negativeAmount_hasMinusBeforeRp() {
        assertEquals("-Rp25.000", RupiahFormatter.format(-25_000))
        assertEquals("-Rp1", RupiahFormatter.format(-1))
    }

    @Test
    fun extremeLongValues_areExact() {
        assertEquals("Rp9.223.372.036.854.775.807", RupiahFormatter.format(Long.MAX_VALUE))
        // Dulu salah 1 rupiah (…807); sekarang tepat (…808).
        assertEquals("-Rp9.223.372.036.854.775.808", RupiahFormatter.format(Long.MIN_VALUE))
    }
}
