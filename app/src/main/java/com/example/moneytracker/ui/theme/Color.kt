package com.example.moneytracker.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Palet warna resmi Money Tracker.
 *
 * Asal-usul nilai: disalin 1:1 dari `lib/utils/app_colors.dart` (Flutter),
 * yang juga sama dengan daftar warna di prompt proyek (bagian 18).
 * Format `0xFFRRGGBB` -> `FF` = alpha penuh (tidak transparan), lalu
 * 6 digit heksadesimal warna, mis. Dark Navy `#27374D` -> `0xFF27374D`.
 *
 * Satu-satunya sumber warna di aplikasi: layar lain WAJIB memakai objek ini
 * (atau MaterialTheme.colorScheme yang dibentuk dari objek ini di Theme.kt),
 * jangan menulis kode warna baru secara langsung.
 */
object AppColors {
    /** Teks judul, label, teks input, ikon utama di atas latar terang. */
    val DarkNavy = Color(0xFF27374D)

    /** Tombol utama, FAB, aksen, dan warna awal gradient kartu saldo. */
    val SlateBlue = Color(0xFF526D82)

    /** Border TextField normal, ikon sekunder, teks hint/meta. */
    val GreyishBlue = Color(0xFF9DB2BF)

    /** Latar utama layar, dialog, dan bottom sheet. */
    val OffWhite = Color(0xFFDDE6ED)

    /** Kartu/tile di atas latar OffWhite (mis. item transaksi). */
    val CardWhite = Color(0xFFFFFFFF)

    /** Warna status Pemasukan (panah naik, nominal +). */
    val Income = Color(0xFF2E9B6B)

    /** Warna status Pengeluaran dan aksi destruktif (hapus, keluar). */
    val Expense = Color(0xFFD7484D)

    val White = Color(0xFFFFFFFF)

    /** Versi lembut khusus donut chart "Ringkasan Keuangan". */
    val ChartIncomeSoftGreen = Color(0xFF7D9D9C)
    val ChartExpenseSoftCoral = Color(0xFFE08E86)
}