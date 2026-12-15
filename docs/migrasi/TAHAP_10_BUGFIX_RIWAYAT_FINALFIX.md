# Money Tracker — Koreksi Final BugFix & Riwayat Tahap 10

Tanggal catatan: 13 Desember 2026. **Status: patch kandidat terbatas; belum teruji pada baseline Android Studio aktual.**

## 1. Inventaris source dan batas validasi

- `MoneyTracker_Tahap10_BugFix_dan_Riwayat_FinalComplete.zip` (19 entri) ditemukan di filesystem, berhasil dibuka, dan diuji CRC. Seluruh 19 entri sebelumnya dipertahankan; perubahan sempit pada UI pemilih tanggal, README, dan catatan status.
- `MoneyTracker_Tahap10_FinalFix.zip` (32 entri) juga tersedia; dua CSV asli yang membentuk 101 skenario Tahap 10 disalin tanpa memodifikasi isinya.
- **`MoneyTracker_Source_Aktual_Tahap10.zip` tidak ada dalam lampiran/lingkungan kerja yang dapat diakses.** File source lengkap tag/branch aktif tidak tersedia, sehingga tidak dapat divalidasi terhadap source Android Studio atau diklaim siap langsung ditimpa.
- Source Kotlin `DashboardComponents.kt`, `ReceiptPrompt.kt`, `ReceiptParser.kt`, `ScannedReceipt.kt`, `ReceiptScannerRepository.kt`, `TransactionFormSheet.kt`, `SummaryChartCard.kt`, `LoginScreen.kt`, dan konfigurasi debug/release **tidak diperoleh dari baseline aktual**. Tidak dibuat substitusi rekonstruksi yang berisiko menghapus kolom Catatan.

## 2. Perubahan nyata — DropdownMenu Material 3

**Temuan:** `HistoryChoice()` menempatkan `LazyColumn` langsung dalam isi `DropdownMenu`. Dokumentasi resmi menyatakan dropdown sudah menggunakan `Column` yang scrollable dan `LazyColumn` di dalamnya tidak didukung.

**Perbaikan pada `HistoryDateFilterComponents.kt`:**

1. Untuk **bulan** (12 nilai) dan **tanggal** (maksimal 32 nilai termasuk Semua tanggal), gunakan `DropdownMenuItem` langsung pada `DropdownMenu` tanpa nested LazyColumn.
2. Untuk **tahun**, tombol Tahun menutup dialog pemilih tanggal sementara dan membuka dialog tahun tersendiri. Di dalam dialog tahun, `LazyColumn` memiliki `heightIn(max = 320.dp)`, item `key` stabil, dan posisi awal mengarah ke tahun terpilih. Setelah memilih/menutup, kembali ke filter dengan state sementara yang sama (`rememberSaveable`).
3. Perubahan tahun/bulan tetap menonaktifkan pilihan hari jika melampaui jumlah hari yang benar. Tidak ada perubahan pada `HistoryDateFilter`, `HistoryMonthSelection`, perhitungan saldo, grafik, database, atau autentikasi.
4. Tetap menggunakan warna `AppColors`, bentuk `AppRadius`, tipografi aplikasi (Roboto), dan target tombol minimum 48 dp. Tidak ada dependency yang diganti.

Referensi resmi: https://developer.android.com/reference/kotlin/androidx/compose/material3/DropdownMenu

## 3. Temuan lain yang belum bisa diubah secara aman

| ID | Status | Penjelasan dan source aktual yang dibutuhkan |
|---|---|---|
| R-02 tanggal transaksi dalam tile | **Belum** | Butuh `ui/home/DashboardComponents.kt` aktif untuk mengubah `TransactionTile` langsung, tidak menduplikasi tanggal/jam, dan tetap menjaga catatan/pending writes/edit/hapus. Wrapper dari paket sebelumnya dipertahankan sampai audit pada source asli. |
| BUG-01 rincian struk | **Belum** | Butuh `ReceiptPrompt.kt`, response schema, `ReceiptParser.kt`, `ScannedReceipt.kt`, `ReceiptScannerRepository.kt`, `ReceiptScanViewModel.kt`, model transaksi yang memiliki Catatan, dan `TransactionFormSheet.kt` aktif. Jangan mengganti model atau menambah field yang tidak dibuktikan. Contoh pengujian: subtotal Rp50.000, pajak Rp5.000, grand total Rp55.000; nominal final tetap Rp55.000. |
| BUG-02 animasi donut | **Belum** | Butuh `SummaryChartCard.kt` versi aktif dan referensi diff Tahap 6.2 untuk memasang `isCurrentPage`/`LaunchedEffect(isCurrentPage)`. `rememberSaveable`, kontras 0.82f, dan seluruh worm indicator wajib tetap. |
| Email | **Belum terkonfirmasi** | Butuh `LoginScreen.kt` dan state email di `AuthViewModel.kt`. Rekaman bukan bukti input terhapus sendiri. |
| Diagnostik debug/release | **Belum terverifikasi** | Butuh implementasi panel `AccountSheet.kt`, `BuildConfig.DEBUG` dan file source-set debug/release, serta build release. |
| Dialog transfer tamu | **Dipertahankan** | Wording dari `AuthDialogs.kt` patch sebelumnya dipertahankan; `GuestTransferManager` tidak diubah. |

## 4. Kumulatif dan dokumentasi

- Kode dari paket 19 file sebelumnya disertakan lengkap tanpa menghapus satu pun file.
- 34 metode JUnit domain riwayat (20 filter, 11 pemilihan bulan, 3 format tanggal) dipertahankan.
- 147 skenario pengujian manual sebelumnya **terbagi dalam empat CSV**: 75 (`TEST_MATRIX_TAHAP10.csv`), 26 (`TEST_TAMBAHAN_TAHAP10.csv`), 30 (`UJI_TAMBAHAN_BUGFIX_RIWAYAT.csv`), dan 16 (`UJI_FINALCOMPLETE_TAMBAHAN.csv`). Tidak ada skenario yang dihapus.
- 8 skenario tambahan koreksi UI ditambahkan ke `UJI_FINALFIX_DROPDOWN.csv`, sehingga total **155**, seluruhnya tetap **Belum diuji**.

## 5. Pengujian yang benar-benar dijalankan

- **Kotlin CLI + stub model dan JUnit minimal:** 34/34 lulus. Hanya menguji fungsi domain (`HistoryDateFilter`, `HistoryMonthSelection`, `HistoryDateTimeLabel`), **tidak** mengeksekusi Composable `HistoryDateFilterDialog`.
- **Pemeriksaan statis struktur source:** lulus; `HistoryChoice` tidak mengandung `LazyColumn`, pilihan tahun di `HistoryYearPickerDialog` memakai LazyColumn dengan tinggi terbatas dan key stabil.
- **CRC arsip baru dan perbandingan konten kode yang dipertahankan:** dijalankan; lihat log.
- **Belum dijalankan:** Android Studio/Gradle `assembleDebug`, `testDebugUnitTest`, `lintDebug`, instrumentation/Compose UI, Firebase Emulator, HP Samsung, atau build release.

**Keterbatasan:** pengecekan statis tidak membuktikan tidak ada crash pada perangkat. Jalankan `assembleDebug`, `testDebugUnitTest --rerun-tasks`, `lintDebug` serta uji FFX-01 hingga FFX-08 pada perangkat sebelum memasang patch ke aplikasi utama. `HomeScreen.kt` paket sebelumnya tidak memiliki jaminan identik dengan file aktual branch `tahap-10-finalisasi`.

## 6. Kesimpulan

Masalah struktural `LazyColumn` di `DropdownMenu` diperbaiki pada kode yang tersedia. Pekerjaan lain belum boleh disebut selesai sampai source aktual dan uji Android tersedia. Tidak ada akses Git/GitHub, commit, push, deploy, perubahan Security Rules, Gemini, App Check, Keystore, atau transfer tamu.
