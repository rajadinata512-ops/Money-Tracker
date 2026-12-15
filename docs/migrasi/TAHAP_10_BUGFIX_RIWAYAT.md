# Money Tracker — Tahap 10: audit bug dan riwayat bulanan

**Status: PARTIAL / KANDIDAT. JANGAN memasang file pengganti ke branch utama tanpa memeriksa SHA-256 dan melakukan build Android Studio.**

Dokumen ini merupakan laporan keadaan saat paket dibuat, bukan klaim bahwa aplikasi HP atau Firebase sudah lulus pengujian. Tidak ada operasi Git, deploy Rules, penggantian dependency, atau perubahan konfigurasi Firebase.

## 1. Pemeriksaan sumber dan batasan

| Sumber | Ketersediaan | Penggunaan |
|---|---|---|
| Permintaan dan screenshot struk/form | Dapat dibaca | Bukti bahwa total Rp55.000 benar tetapi subtotal/pajak belum muncul di Catatan (opsional) |
| `MoneyTracker_Tahap10_Riwayat_dan_Animasi.patch` | Teks patch dapat diperiksa | Referensi implementasi riwayat dan pemulihan `isCurrentPage`, **bukan** langsung diterapkan |
| `MoneyTracker_Tahap10_FinalFix.zip` yang sudah tersedia dari keluaran sebelumnya | Berhasil dibuka (32 entri) | Baseline **yang terbatas** untuk `HomeScreen.kt`; dibandingkan dengan hasil edit |
| `MoneyTracker_Tahap9_FinalComplete.zip` lama | Berhasil dibuka | Baseline untuk teks `GuestSwitchDialog` pada `AuthDialogs.kt` |
| `MoneyTracker_Native_Kotlin_Tahap10.zip` unggahan terbaru | **Tidak dapat dibuka dari filesystem runtime** | Tidak digunakan; source sebenarnya dari branch belum diverifikasi |
| Dua video MP4 unggahan terbaru | **Tidak dapat dibuka dari filesystem runtime** | Gerakan grafik, email, dan panel diagnostik tidak dinyatakan terverifikasi |
| Model transaksi, parser dan form versi sebenarnya | Tidak tersedia secara langsung | Tidak diubah agar fitur `Catatan (opsional)` dan Firestore aman |

**Keterbatasan besar:** sumber tahap-8/tahap-9 yang tersimpan di File Library dinyatakan sebagai *rekonstruksi*. Tidak dijadikan dasar untuk menimpa model, parser, form, atau grafik pada project aktual. ZIP yang sekarang **belum dapat dipastikan siap timpa** ke `tahap-10-finalisasi` tanpa pemeriksaan file asli.

## 2. Perubahan terarah yang sudah dibuat

### 2.1 Riwayat transaksi per bulan

File yang diubah/ditambahkan:

- `domain/HistoryDateFilter.kt`: pemilahan lokal per `YearMonth` + tanggal opsional, zona perangkat (`ZoneId`) dari waktu transaksi asli (`Instant`); urutan terbaru dengan tie-break ID.
- `ui/home/HistoryDateFilterComponents.kt`: kartu bulan, panah kiri/kanan, dialog pilih tahun/bulan/tanggal, opsi seluruh tanggal, ringkasan Rp0 untuk bulan kosong, empty state per periode. Tombol memakai area minimum 48 dp.
- `ui/home/HomeScreen.kt`: perubahan **hanya** pada `DashboardContent` + impor. Tidak mengubah kamera, callback scan, `TransactionFormSheet`, `TransactionViewModel`, autentikasi, dan kode transaksi.

Satu `LazyColumn` tetap dipakai. Dashboard `BalanceCard` dan `SummaryChartCard` tetap membaca `ready.summary` dan **seluruh** `ready.items`; filter tidak mengubah saldo/grafik. Pemilihan periode menggunakan `ready.monthlyGroups` dari listener yang sudah ada; tidak membuat query baru. Tanggal memakai zona yang sama dengan UI (`zoneId`). Bulan pertama diambil dari `maxByOrNull(yearMonth)` atau bulan sekarang jika data kosong. `rememberSaveable(ready.owner)` memisahkan state per `SessionKey`. Klik kartu untuk edit, tekan lama untuk konfirmasi hapus, ID dokumen dan urutan item stabil.

Jumlah di `HistoryHeader` adalah **jumlah transaksi setelah filter**, sementara `MonthHeader` adalah **total pemasukan/pengeluaran bulan utuh** walaupun satu hari dipilih. Untuk bulan dengan nol transaksi, ditampilkan ringkasan Rp0. Empty state tidak menyesatkan jika masih ada transaksi pada bulan lain.

### 2.2 Pesan transfer Tamu (teks UI saja)

`AuthDialogs.kt` yang tersedia pada patch UI Tahap 9 diperbaiki hanya pada `countText` menjadi label yang tidak mengklaim bahwa angka 0 berarti seluruh transaksi server kosong. Tombol dan logika server-side, checkbox serta mekanisme transfer sama seperti baseline sumber file tersebut. Ini **bukan** perubahan ke GuestTransferManager, aturan keamanan, atau transaksi.

### 2.3 Yang sengaja belum diubah

| Area | Audit awal | Status dan alasan |
|---|---|---|
| **BUG-01: Rincian subtotal/pajak scan** | Dari screenshot, dua item berjumlah Rp22.727 + Rp27.272 = Rp49.999, subtotal tercetak Rp50.000, pajak Rp5.000, grand total Rp55.000. Tampilan sekarang mencantumkan item dan total Rp55.000 tetapi tidak subtotal/pajak pada catatan. | **BELUM DIPERBAIKI.** Source versi aktif `ReceiptPrompt`, `ReceiptParser`, response schema, `ScannedReceipt`, `TransactionFormSheet` tidak tersedia untuk dibaca. Mengubah model dari rekonstruksi berisiko menghilangkan field `Catatan (opsional)`. Jangan mengarang selisih Rp1 atau pajak. |
| **BUG-02: Donut 0°–360° saat halaman aktif** | Diff teks menunjukkan kemungkinan `LaunchedEffect(Unit)` yang seharusnya `LaunchedEffect(isCurrentPage)` dengan guard. | **BELUM DITERAPKAN** karena `SummaryChartCard.kt` versi aktif tidak tersedia. Worm dan alpha empty chart 0.82f sengaja tidak ditimpa. Lihat §3. |
| **BUG-03: Email terlihat terhapus** | Video tidak dapat dibuka; belum bisa membedakan tindakan pengguna atau efek samping UI. | **BELUM TERVERIFIKASI**; tidak mengubah AuthViewModel/Firebase Auth. |
| **SEC-01: Diagnostik debug** | Perlu membandingkan `src/debug`, `src/release` dan versi aktif kode panel. | **BELUM TERVERIFIKASI**, tidak mengubah panel. |
| Detail hari pada tile riwayat | Patch teks usulan mengubah `DashboardComponents.TransactionTile`, tetapi sumber terbaru tidak tersedia. | Existing `TransactionTile` dipertahankan (sudah memiliki timestamp singkat), penambahan nama hari menunggu inspeksi file aktif. |

## 3. Integrasi penting yang masih harus dilakukan pada source asli

**Donut chart — perubahan sempit, jangan ubah worm:**

1. Di `HorizontalPager`, hitung `val isCurrent = pagerState.currentPage == page`.
2. Teruskan `isCurrentPage = isCurrent` ke masing-masing `DonutPage`.
3. Teruskan `isCurrentPage` ke `AnimatedDonut`.
4. Gunakan kode berikut menggantikan `LaunchedEffect(Unit)` *hanya setelah* tanda tangan fungsi/struktur sumber aktif diverifikasi:

```kotlin
LaunchedEffect(isCurrentPage) {
    if (!isCurrentPage) return@LaunchedEffect
    if (reveal.value < 1f) reveal.animateTo(1f, tween(REVEAL_MS))
    onRevealed()
}
```

Pertahankan `rememberSaveable` animasi yang ada, `WormPageIndicator`, `WORM_DOT_SIZE`, `WORM_STRETCH_SPLIT`, `WORM_EASING` dan opacity teks kosong 0.82f. Jangan melakukan substitusi file grafik dari source referensi yang mungkin lebih tua.

**Receipt scan — ketentuan implementasi untuk sumber terverifikasi:**

- Tambahkan field detail JSON *opsional* untuk subtotal, pajak/PB1/PPN, diskon, service charge, admin fee, biaya lain, pembulatan, grand total. Field lama `nominal`, `items`, `judul`, `kategori`, `tanggal`, `adalahStruk` tetap didukung.
- Nominal utama tetap grand total tercetak jika valid; bukan subtotal+tax yang dihitung ulang. Abaikan field yang absen, jangan membuat nominal negatif atau biaya fiktif. Penanganan diskon jangan terbalik.
- Nota Burger Bangor: catatan seharusnya memuat 2 item, `Subtotal: Rp50.000`, `Pajak: Rp5.000`, `Grand Total: Rp55.000`. Selisih pembulatan daftar item Rp1 **bukan** alasan mengubah subtotal yang tercetak.
- Gunakan **field catatan yang sudah aktif** pada model/form sebenarnya; scan hanya mengisi form, tidak menyimpan langsung.
- Tambahkan test parser saat source terverifikasi. Jangan mengklaim tes scanner sudah dijalankan dari paket ini.

## 4. Pengujian yang benar-benar dilakukan

- `HistoryDateFilter.kt` dan `HistoryDateFilterTest.kt` dikompilasi dengan `kotlinc` dan diuji di JVM menggunakan **stub model transaksi dan stub JUnit minimal**. Hasil **20 lulus, 0 gagal**. Ini **bukan** test Gradle/JUnit Android dan tidak menguji Compose, Firebase atau emulator.
- Pemeriksaan statis diferensial untuk memastikan bagian kamera-sesi di `HomeScreen` tidak berubah dan hanya UI guest checkbox label yang berubah: lihat `BUKTI_PERBANDINGAN.md`.
- Validitas ZIP (`ZipFile.testzip()`) diverifikasi. Tidak ada rahasia, cache/build, token atau `.idea` dalam ZIP.
- **Belum dijalankan:** `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `connectedDebugAndroidTest`, Firebase Emulator, HP Samsung SM-A805F, maupun dua video yang tidak dapat dibaca.
- Seluruh **101 skenario manual** dari arsip FinalFix sebelumnya dipertahankan di project tujuan (paket ini tidak menimpanya). Skenario tambahan berada di `docs/manual/UJI_TAMBAHAN_BUGFIX_RIWAYAT.csv`, semuanya `Belum diuji`.

## 5. Preflight sebelum pemasangan di Android Studio

1. Cadangkan branch lokal tanpa mengubah GitHub. **Jangan timpa dulu:** periksa isi `README_PENERAPAN.md` dan SHA sumber di `BUKTI_PERBANDINGAN.md`.
2. Pastikan `HomeScreen.kt` aktif mengandung `beginCameraLaunch`, `completeCameraLaunch`, `beginGalleryLaunch`, `completeGalleryLaunch`, `TransactionFormSheet` dengan `scanned`, dan struktur `DashboardContent` yang cocok; bandingkan diff sebelum mengganti.
3. Pastikan `AuthDialogs.kt` punya parameter transfer dan server-check sesuai baseline yang digunakan; jika file berbeda, terapkan hanya teks UI secara manual.
4. Pastikan `HistoryDateFilter` dan `HistoryDateFilterComponents` belum ada agar tidak menimpa kustomisasi lain.
5. Gunakan Android Studio `Build > Make Project` lalu `gradlew.bat assembleDebug`, `testDebugUnitTest --rerun-tasks`, `lintDebug` dan uji HP; catat hasil aktual.
6. Untuk penanganan subtotal/pajak dan animasi donut, buka source **saat ini** terlebih dahulu; kedua perbaikan tidak boleh dianggap selesai hanya karena ZIP terpasang.

## 6. Kesimpulan

Tampilan riwayat bulanan dan wording transfer telah dibuat terhadap **baseline arsip patch sebelumnya**, tetapi tidak dapat disertifikasi cocok dengan ZIP Native Kotlin Tahap 10 terbaru. Perbaikan detail scanner, animasi donut, email serta diagnostik release **belum selesai**, dengan alasan sumber sebenarnya tidak dapat diakses. Status keseluruhan: **PEKERJAAN TERBATAS, BELUM FINAL/PRODUCTION READY**.
