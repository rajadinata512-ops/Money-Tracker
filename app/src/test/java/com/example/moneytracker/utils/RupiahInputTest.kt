package com.example.moneytracker.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RupiahInputTest {

    @Test
    fun format_insertsDotEveryThreeDigitsFromRight() {
        assertEquals("", RupiahInput.format(""))
        assertEquals("5", RupiahInput.format("5"))
        assertEquals("150", RupiahInput.format("150"))
        assertEquals("1.500", RupiahInput.format("1500"))
        assertEquals("150.000", RupiahInput.format("150000"))
        assertEquals("999.999.999.999", RupiahInput.format("999999999999"))
    }

    @Test
    fun accept_keepsDigitsOnly_andDropsLeadingZeros() {
        assertEquals("15000", RupiahInput.accept("", "Rp 15.000"))
        assertEquals("7", RupiahInput.accept("", "007"))
        assertEquals("", RupiahInput.accept("", "0"))
    }

    @Test
    fun accept_rejectsMoreThanTwelveDigits_keepsOldValue() {
        val twelve = "999999999999"
        assertEquals(twelve, RupiahInput.accept(twelve, twelve + "9"))
    }

    /** Bug B16: backspace setelah titik menghapus satu DIGIT, bukan macet. */
    @Test
    fun backspace_removesDigit_notSeparator() {
        // "1.500" -> digit mentah "1500"; menghapus digit pertama -> "500".
        assertEquals("500", RupiahInput.accept("1500", "500"))
        assertEquals("500", RupiahInput.format("500"))
    }

    @Test
    fun offsetMapping_roundTrips() {
        val digits = "1500000" // tampil "1.500.000"
        assertEquals(0, RupiahInput.toTransformedOffset(digits, 0))
        assertEquals(2, RupiahInput.toTransformedOffset(digits, 1)) // setelah "1."
        assertEquals(9, RupiahInput.toTransformedOffset(digits, 7)) // ujung
        for (offset in 0..digits.length) {
            val transformed = RupiahInput.toTransformedOffset(digits, offset)
            assertEquals(offset, RupiahInput.toOriginalOffset(digits, transformed))
        }
        // Kursor tepat SEBELUM titik ("1|.500.000") -> tetap setelah digit "1".
        assertEquals(1, RupiahInput.toOriginalOffset(digits, 1))
    }

    @Test
    fun toAmount() {
        assertNull(RupiahInput.toAmount(""))
        assertEquals(150_000L, RupiahInput.toAmount("150000"))
        assertEquals(999_999_999_999L, RupiahInput.toAmount("999999999999"))
    }
}
