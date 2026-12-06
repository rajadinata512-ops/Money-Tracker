package com.example.moneytracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * Skema warna Material 3 yang dibentuk dari [AppColors].
 *
 * Perbedaan dari template Android Studio (sengaja):
 * 1. Tidak ada dynamic color (Material You). Template lama memakai
 *    `dynamicColor = true`, yang di Android 12+ MENGGANTI warna aplikasi
 *    dengan warna wallpaper HP — identitas Slate Blue/Dark Navy hilang.
 * 2. Tidak ada tema gelap. Flutter lama memakai `Brightness.light` saja;
 *    template lama ikut mode gelap sistem sehingga latar jadi hitam.
 *
 * Peran warna yang dipakai komponen Material 3:
 * - primary        -> tombol utama, FAB, indikator loading, fokus TextField
 * - secondary      -> elemen sekunder (sama dengan `secondary` di Flutter)
 * - background/surface -> latar layar (OffWhite, sama dengan Flutter)
 * - surfaceContainer*  -> latar kartu, menu, dialog, date picker
 * - outline        -> border TextField/kartu
 * - error          -> pesan kesalahan validasi
 */
private val MoneyTrackerLightColors = lightColorScheme(
    primary = AppColors.SlateBlue,
    onPrimary = AppColors.White,
    primaryContainer = AppColors.OffWhite,
    onPrimaryContainer = AppColors.DarkNavy,
    secondary = AppColors.GreyishBlue,
    onSecondary = AppColors.DarkNavy,
    secondaryContainer = AppColors.OffWhite,
    onSecondaryContainer = AppColors.DarkNavy,
    tertiary = AppColors.Income,
    onTertiary = AppColors.White,
    background = AppColors.OffWhite,
    onBackground = AppColors.DarkNavy,
    surface = AppColors.OffWhite,
    onSurface = AppColors.DarkNavy,
    surfaceVariant = AppColors.CardWhite,
    onSurfaceVariant = AppColors.DarkNavy,
    surfaceContainerLowest = AppColors.CardWhite,
    surfaceContainerLow = AppColors.CardWhite,
    surfaceContainer = AppColors.CardWhite,
    surfaceContainerHigh = AppColors.CardWhite,
    surfaceContainerHighest = AppColors.CardWhite,
    outline = AppColors.GreyishBlue,
    outlineVariant = AppColors.GreyishBlue,
    error = AppColors.Expense,
    onError = AppColors.White,
)

@Composable
fun MoneyTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MoneyTrackerLightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
