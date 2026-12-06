package com.example.moneytracker.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Memastikan palet Kotlin identik dengan palet Flutter lama
 * (`lib/utils/app_colors.dart`). Kalau suatu saat ada yang mengubah warna
 * secara tidak sengaja, test ini akan gagal.
 *
 * Cara baca angka: 0xFF27374D -> FF = alpha penuh, 27 = merah, 37 = hijau,
 * 4D = biru. `toArgb()` mengembalikan Int bertanda, jadi dikonversi ke Long
 * tanpa tanda (and 0xFFFFFFFF) agar bisa dibandingkan dengan literal hex.
 */
class AppColorsTest {

    private fun Color.argbHex(): Long = toArgb().toLong() and 0xFFFFFFFFL

    @Test
    fun mainPalette_matchesFlutterSource() {
        assertEquals(0xFF27374DL, AppColors.DarkNavy.argbHex())
        assertEquals(0xFF526D82L, AppColors.SlateBlue.argbHex())
        assertEquals(0xFF9DB2BFL, AppColors.GreyishBlue.argbHex())
        assertEquals(0xFFDDE6EDL, AppColors.OffWhite.argbHex())
        assertEquals(0xFFFFFFFFL, AppColors.CardWhite.argbHex())
    }

    @Test
    fun statusAndChartColors_matchFlutterSource() {
        assertEquals(0xFF2E9B6BL, AppColors.Income.argbHex())
        assertEquals(0xFFD7484DL, AppColors.Expense.argbHex())
        assertEquals(0xFF7D9D9CL, AppColors.ChartIncomeSoftGreen.argbHex())
        assertEquals(0xFFE08E86L, AppColors.ChartExpenseSoftCoral.argbHex())
    }
}
