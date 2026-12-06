package com.example.moneytracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Radius sudut yang dipakai berulang di source Flutter:
 * - 10dp : ChoiceChip kategori, tombol dialog reset password
 * - 12dp : TextField form transaksi, chip tipe, tombol tanggal
 * - 14dp : tombol utama (Simpan/Login), TextField halaman login
 * - 16dp : tile transaksi, AlertDialog
 * - 20dp : kartu "Ringkasan Keuangan", dialog loading scan
 * - 24dp : kartu saldo dan sudut atas bottom sheet
 */
object AppRadius {
    val Chip = 10.dp
    val Field = 12.dp
    val Button = 14.dp
    val Tile = 16.dp
    val Card = 20.dp
    val Hero = 24.dp
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(AppRadius.Chip),
    small = RoundedCornerShape(AppRadius.Field),
    medium = RoundedCornerShape(AppRadius.Tile),
    large = RoundedCornerShape(AppRadius.Card),
    extraLarge = RoundedCornerShape(AppRadius.Hero),
)