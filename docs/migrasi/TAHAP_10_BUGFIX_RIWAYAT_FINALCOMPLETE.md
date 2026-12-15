# Money Tracker — Audit kelanjutan riwayat Tahap 10

Tanggal penyusunan: 13 Desember 2026. **Status: KANDIDAT TERBATAS / BELUM TERVERIFIKASI PADA ANDROID STUDIO.**

## Source dan jejak perubahan

- 10 entri ZIP `MoneyTracker_Tahap10_BugFix_dan_Riwayat_Final.zip` berhasil dibaca dan CRC valid; seluruh file tersebut disertakan lagi dalam ZIP ini.
- `MoneyTracker_Tahap10_FinalFix.zip` (32 entri) yang tersedia di workspace dipakai *hanya* sebagai referensi `HomeScreen.kt` yang sudah menjaga callback kamera/galeri dan SessionKey.
- Source asli ZIP `MoneyTracker_Native_Kotlin_Tahap10.zip` yang diunggah pada percakapan sebelumnya **tidak terpasang di filesystem** pada lingkungan pengerjaan sekarang. Arsip ini tidak dibaca. Tidak ada akses ke proyek atau tag lokal Android Studio pengguna.
- Tidak tersedia source Kotlin aktual untuk `DashboardComponents.kt`, `SummaryChartCard.kt`, `ReceiptPrompt.kt`, `ReceiptParser.kt`, `ScannedReceipt.kt`, `ReceiptScannerRepository.kt`, `TransactionFormSheet.kt`, `LoginScreen.kt`, atau source set `debug/release`. Tidak ada file tersebut yang ditimpa dari rekonstruksi versi lama.

## Perubahan kode yang benar-benar diterapkan

| Lokasi | Perubahan | Risiko kompatibilitas |
|---|---|---|
| `domain/HistoryMonthSelection.kt` (baru) | State machine pemilihan bulan: cache kosong/sebagian tidak dianggap akhir; server yang terkonfirmasi bisa memilih bulan transaksi terbaru; pilihan manual mengunci UI | Kecil (kode murni) |
| `ui/home/HomeScreen.kt` | `rememberSaveable` per `SessionKey`, memperbarui bulan awal saat snapshot server datang; pilihan bulan manual tetap; ringkasan/grafik memakai seluruh transaksi; tanggal lengkap di bawah `TransactionTile` lama | **Sedang: file asli branch belum bisa dibandingkan** |
| `domain/HistoryDateTimeLabel.kt` (baru) | Format Indonesia `Senin, 29 Juni 2026, 21.51` memakai `Instant` dan `ZoneId` yang sama dengan filter | Kecil |
| `ui/home/HistoryDateFilterComponents.kt` | **Dikoreksi dalam FinalFix:** tahun memakai dialog terpisah dengan `LazyColumn` terbatas; bulan/hari memakai `DropdownMenuItem` tanpa nested LazyColumn | Sedang: Compose belum dibuild |
| Dua unit test baru | Menguji cache→server, manual selection, rotasi (state serializable secara struktural), label Indonesia dan batas tengah malam | Kecil |

### Status per temuan

1. **Tanggal pada TransactionTile:** label lengkap kini terlihat pada bagian riwayat melalui `HistoryTransactionTile` *wrapper* non-invasif yang memanggil `TransactionTile` asli lalu menambahkan baris tanggal panjang. Ini **bukan** modifikasi langsung `DashboardComponents.kt` karena sumber aktualnya tidak tersedia. Teks tanggal boleh membungkus dan tidak diberi ellipsis. Kategori, nilai, pending writes, dan interaksi dalam `TransactionTile` tetap didelegasikan. Jam singkat yang sebelumnya ada di tile kemungkinan tampil juga; periksa UI nyata sebelum menerima perubahan ini.
2. **Bulan awal:** sebelumnya `remember(ready.owner)` mengunci bulan pada saat Ready pertama, meskipun data saat itu berasal dari cache kosong. Sekarang `HistoryMonthSelection` menunggu snapshot server terkonfirmasi, atau menerima pilihan eksplisit pengguna. Setelah snapshot server pertama valid, perubahan transaksi baru tidak memaksa perpindahan bulan. Kriteria konservatifnya: `!isFromCache && !hasUnconfirmedChanges && !hasUncountedPendingWrites && skipped.isEmpty()`.
3. **Pemilih tahun (koreksi FinalFix):** dialog tahun terpisah memakai LazyColumn dengan batas 320 dp, sedangkan DropdownMenu bulan/hari hanya memakai DropdownMenuItem. Item tahun di-*render* secara *lazy*, dan perubahan ke tanggal tidak sah tetap menonaktifkan filter hari.
4. **BUG-01 rincian pajak/scan:** **BELUM DIINTEGRASIKAN.** Foto struk membuktikan subtotal Rp50.000, pajak Rp5.000 dan grand total Rp55.000. Namun parser/model/form versi aktual tidak dapat diperiksa. Mengganti model dengan versi rekontruksi lama akan berisiko menghapus fitur `Catatan (opsional)`. Diperlukan source aktual untuk penambahan field rincian opsional dan integrasi ke Catatan. Nominal **tetap Rp55.000**; jangan menjumlahkan item Rp22.727+Rp27.272 untuk mengganti subtotal tercetak Rp50.000.
5. **BUG-02 donut Tahap 6.2:** **BELUM DIINTEGRASIKAN.** Kebutuhan `LaunchedEffect(isCurrentPage)` dan guard sebelum `reveal.animateTo(...)` telah diidentifikasi, tetapi `SummaryChartCard.kt` versi aktif tidak tersedia. Jangan mengganti versi aktif karena dapat merusak worm/alpha 0.82f. Lihat instruksi diff terarah di bawah.
6. **Email:** laporan screen recording tidak cukup membuktikan bug input; `LoginScreen.kt` aktif tidak tersedia. Tidak ada perubahan Firebase/Auth.
7. **Dialog transfer Tamu:** wording dari patch sebelumnya dipertahankan. `GuestTransferManager` dan keamanan transfer tidak diubah.
8. **Panel debug/release:** tidak ada source set aktif untuk memverifikasi `BuildConfig.DEBUG` atau pemisahan komponen; tidak diubah.

## Panduan integrasi terarah ketika baseline tersedia

**Untuk `SummaryChartCard.kt` yang sudah terbukti cocok**, pada `HorizontalPager` hitung `val isCurrent = pagerState.currentPage == page`, teruskan `isCurrentPage` ke `DonutPage` dan `AnimatedDonut`, dan di dalam `AnimatedDonut` ganti efek menjadi:

```kotlin
LaunchedEffect(isCurrentPage) {
    if (!isCurrentPage) return@LaunchedEffect
    if (reveal.value < 1f) reveal.animateTo(1f, tween(REVEAL_MS))
    onRevealed()
}
```

Tetap pertahankan `rememberSaveable`, alpha kosong 0.82f, serta SEMUA fungsi/konstanta worm. Jangan mengubah kode grafik sebelum source asli diperiksa.

**Untuk scan**: field subtotal/pajak/diskon/biaya/grand total dalam JSON harus opsional dan tidak boleh dianggap ada bila tidak dicetak. Grand total tercetak memegang nominal transaksi. Catatan lama tetap editable; perubahan model/prompt/schema/parser perlu diterapkan bersama-sama pada source sebenarnya. Hindari membuat field Firestore baru jika `Catatan` yang sudah ada cukup.

## Test yang benar-benar dijalankan

- Kotlin CLI `kotlinc` + JUnit dan TransactionModel minimal *stub*: **34 test lolos, 0 gagal**; terdiri dari **20** test `HistoryDateFilterTest` yang dipertahankan, **11** `HistoryMonthSelectionTest` yang baru, dan **3** `HistoryDateTimeLabelTest` yang baru.
- Lulus pada domain murni saja. Hasil **bukan** Gradle JUnit Android, bukan pengujian Compose, bukan Firebase Emulator, dan bukan bukti perangkat Samsung.
- Integritas ZIP final diperiksa memakai `ZipFile.testzip()`.
- Tidak dijalankan: Gradle, assemble, lint, instrumentation, Firebase Emulator, rekaman layar, HP fisik, unit test lain yang berada di project asli.

## Pengujian manual yang harus dilakukan

Seluruh 30 skenario manual patch sebelumnya dipertahankan; seluruh checklist Tahap 10 dari baseline sebelumnya (101 skenario) tidak ditimpa. Skenario lanjutan ada di `docs/manual/UJI_FINALCOMPLETE_TAMBAHAN.csv`, semuanya `Belum diuji`.

## Keputusan keamanan dan kesiapan

- Tidak ada perubahan Flutter, database, model transaksi, `TransactionValidator`, Gemini, auth, Firestore, Security Rules, Android Keystore, AES-256-GCM, checkpoint, callback kamera/galeri, worm indicator, atau dependency.
- Perubahan UI `HomeScreen.kt` *harus di-diff* dengan source asli agar fitur Catatan, diagnostics, dan kamera yang mungkin baru ditambahkan di branch tidak tertimpa.
- **Tidak dapat menyatakan paket siap langsung ditimpa ke branch** tanpa sumber asli dan build Android. Jangan menafsirkan nama `FinalComplete` sebagai bukti kompatibilitas atau hasil build.

> Koreksi 13 Desember 2026: versi sebelum FinalFix memang menempatkan `LazyColumn` di dalam `DropdownMenu` (tidak didukung Compose Material3). Perubahan FinalFix memisahkan dialog tahun. Lihat `TAHAP_10_BUGFIX_RIWAYAT_FINALFIX.md`.
