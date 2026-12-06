package com.example.moneytracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.moneytracker.R

/**
 * Font Roboto yang DIBUNDEL di `res/font/`.
 *
 * Kenapa dibundel, bukan FontFamily.Default? Di sebagian HP (mis. Samsung
 * One UI, Xiaomi HyperOS) font sistem bawaannya bukan Roboto, sehingga
 * tampilan bisa berbeda dari aplikasi Flutter lama (`fontFamily: 'Roboto'`).
 *
 * File yang tersedia: Regular (400), Medium (500), Bold (700) — Roboto
 * versi 2.138 berlisensi Apache 2.0. Roboto v2 tidak punya file SemiBold
 * (600), padahal Flutter lama banyak memakai `FontWeight.w600`; berat 600
 * dipetakan ke file Medium supaya teks tidak tampil setebal Bold.
 */
val Roboto = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal),
    Font(R.font.roboto_medium, FontWeight.Medium),
    Font(R.font.roboto_medium, FontWeight.SemiBold),
    Font(R.font.roboto_bold, FontWeight.Bold),
)

/** Gaya teks bawaan Material 3 (ukuran & jarak baris standar M3). */
private val Material3Defaults = Typography()

/**
 * Semua 15 gaya teks Material 3 memakai ukuran bawaannya, hanya
 * font-nya yang diganti ke Roboto. Ukuran khusus mengikuti Flutter
 * (mis. saldo 30sp, judul AppBar 18sp) diatur langsung di komponen.
 */
val AppTypography = Typography(
    displayLarge = Material3Defaults.displayLarge.copy(fontFamily = Roboto),
    displayMedium = Material3Defaults.displayMedium.copy(fontFamily = Roboto),
    displaySmall = Material3Defaults.displaySmall.copy(fontFamily = Roboto),
    headlineLarge = Material3Defaults.headlineLarge.copy(fontFamily = Roboto),
    headlineMedium = Material3Defaults.headlineMedium.copy(fontFamily = Roboto),
    headlineSmall = Material3Defaults.headlineSmall.copy(fontFamily = Roboto),
    titleLarge = Material3Defaults.titleLarge.copy(fontFamily = Roboto),
    titleMedium = Material3Defaults.titleMedium.copy(fontFamily = Roboto),
    titleSmall = Material3Defaults.titleSmall.copy(fontFamily = Roboto),
    bodyLarge = Material3Defaults.bodyLarge.copy(fontFamily = Roboto),
    bodyMedium = Material3Defaults.bodyMedium.copy(fontFamily = Roboto),
    bodySmall = Material3Defaults.bodySmall.copy(fontFamily = Roboto),
    labelLarge = Material3Defaults.labelLarge.copy(fontFamily = Roboto),
    labelMedium = Material3Defaults.labelMedium.copy(fontFamily = Roboto),
    labelSmall = Material3Defaults.labelSmall.copy(fontFamily = Roboto),
)