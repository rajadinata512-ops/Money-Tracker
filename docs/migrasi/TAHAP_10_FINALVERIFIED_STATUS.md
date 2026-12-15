# Money Tracker — Verifikasi koreksi BugFix dan Riwayat Tahap 10

**Status: PARSIAL / BUKAN FINALVERIFIED SECARA INTEGRASI.** Nama arsip mengikuti permintaan penamaan, **bukan bukti** build atau pengujian perangkat berhasil. Tanggal pemeriksaan: 13 Desember 2026.

## Baseline yang benar-benar tersedia

- `MoneyTracker_Tahap10_BugFix_dan_Riwayat_FinalFix.zip`: 26/26 berkas berhasil diperiksa CRC dan diekstrak. Semua 26 berkas dari ZIP tersebut dipertahankan **byte-for-byte** dalam paket ini; 34 metode unit test riwayat dan 155 skenario manual tetap ada.
- `MoneyTracker_Tahap10_FinalFix.zip`: 32 berkas tersedia dan terbaca sebagai referensi patch sebelumnya.
- `MoneyTracker_Tahap8_FinalPolish.zip` dan ZIP patch Tahap 8 lainnya tersedia sebagai referensi historis.
- Referensi teks rekonstruksi Kotlin Tahap 8/9 tersedia melalui File Library, tetapi **bukan** source aktif Android Studio.

**Tidak tersedia sebagai source buildable yang terverifikasi:** `MoneyTracker_Native_Kotlin_Tahap10.zip`, `MoneyTracker_Source_Aktual_Tahap10.zip`, source asli lengkap tag tahap-6.2, root project dengan `gradlew`, dan berkas Kotlin berikut dalam baseline aktual:

1. `app/src/main/java/com/example/moneytracker/domain/ReceiptPrompt.kt`
2. `app/src/main/java/com/example/moneytracker/domain/ReceiptParser.kt`
3. `app/src/main/java/com/example/moneytracker/data/model/ScannedReceipt.kt`
4. `app/src/main/java/com/example/moneytracker/data/repository/ReceiptScannerRepository.kt`
5. `app/src/main/java/com/example/moneytracker/viewmodel/ReceiptScanViewModel.kt` (versi patch lama ada, **bukan** baseline aktif)
6. `app/src/main/java/com/example/moneytracker/ui/transaction/TransactionFormSheet.kt`
7. `app/src/main/java/com/example/moneytracker/data/model/TransactionModel.kt` (model Catatan versi aktual belum terbukti)
8. `app/src/main/java/com/example/moneytracker/ui/home/DashboardComponents.kt`
9. `app/src/main/java/com/example/moneytracker/ui/home/SummaryChartCard.kt`
10. `app/src/main/java/com/example/moneytracker/ui/auth/LoginScreen.kt`
11. `app/src/main/java/com/example/moneytracker/ui/home/AccountSheet.kt` (versi historis tersedia, bukan baseline aktif)
12. `app/src/main/java/com/example/moneytracker/viewmodel/AuthViewModel.kt` (versi historis tersedia, bukan baseline aktif)
13. `app/src/debug/java/com/example/moneytracker/ui/diagnostics/TransactionDiagnostics.kt`
14. `app/src/release/java/com/example/moneytracker/ui/diagnostics/TransactionDiagnostics.kt`
15. Konfigurasi build source-set debug/release aktual dan seluruh berkas build Gradle.

Tanpa kode di atas, tidak aman menimpa layar/model aktual dengan hasil rekonstruksi: **kolom Catatan dapat hilang**, kode worm indicator dapat tertimpa, atau signature Composable dapat tidak sesuai. Karena itu **tidak dilakukan** modifikasi file aktual yang tidak tersedia.

## Perubahan SOURCE yang benar-benar dibuat

Dua berkas tambahan, murni Kotlin standar:

- `app/src/main/java/com/example/moneytracker/domain/ReceiptCostBreakdown.kt`: pembacaan field detail struk dari peta JSON yang sudah di-decode dan penyusunan teks Catatan. Mendukung item, jumlah, harga satuan, subtotal tercetak, pajak, PB1, PPN, layanan, administrasi, biaya tambahan, diskon, pembulatan dan Grand Total. Nominal yang disarankan **mengutamakan Grand Total yang tercetak** dan tidak menjumlah ulang komponen. Tidak menciptakan nilai yang absen, tidak mengambil uang dibayar/kembalian sebagai biaya, tidak melakukan penulisan database.
- `app/src/test/java/com/example/moneytracker/domain/ReceiptCostBreakdownTest.kt`: 21 pengujian domain untuk kasus Burger Bangor dan berbagai kondisi biaya/legacy/kesalahan format.

**Belum terintegrasi ke alur aplikasi**: `ReceiptPrompt`, schema Gemini, `ReceiptParser`, `ScannedReceipt`, dan form Catatan aktual belum diubah. Modul baru **tidak otomatis memperbaiki hasil scan pengguna** sampai jalur integrasi tersebut dibuat terhadap source sebenarnya. Sangat penting: jangan menyamakan 21 test formatter dengan bukti bug-01 telah selesai secara end-to-end.

## Permintaan yang dipertahankan, tidak diubah

- `HistoryDateFilter`, `HistoryMonthSelection`, `HistoryDateTimeLabel`, riwayat bulanan, menu bulan/tanggal, dialog tahun (tanpa LazyColumn di dalam DropdownMenu), urutan riwayat dan global dashboard. Kode dari 26 berkas sebelumnya tidak diubah.
- Wording transfer tamu tetap sesuai patch sebelumnya; tidak mengubah autentikasi/Keystore/Firestore/Security Rules.
- Mekanisme kamera, galeri, FileProvider, Gemini, App Check, UI Tahap 9 dan seluruh sumber transaksi tidak ditimpa.

## Prioritas yang belum dapat dinyatakan selesai

| Prioritas | Status | Alasan |
|---|---|---|
| BUG-01 rincian masuk Catatan pada form | **Belum terintegrasi** | Source prompt/schema/parser/model/form aktif tidak tersedia. Ada modul pembangun Catatan + 20 test baru sebagai bagian aman yang dapat dikerjakan. |
| BUG-02 animasi donut `isCurrentPage` | **Belum** | Source `SummaryChartCard.kt` aktual tidak tersedia. Tidak menimpa worm indicator. |
| Tanggal lengkap di dalam `TransactionTile` | **Belum** | Source `DashboardComponents.kt` aktual tidak tersedia. Tidak mengganti wrapper sebelumnya dengan versi rekaan. |
| Input email/recomposition | **Belum terverifikasi** | Source `LoginScreen.kt` aktif dan pengujian UI tidak tersedia. |
| Diagnostik release | **Belum terverifikasi terhadap build** | Source set debug/release aktual dan APK release tidak tersedia. Referensi teks historis menunjukkan pemisahan source set, tetapi bukan bukti versi aktif. |

## Pengujian nyata

- **Kotlin CLI (`kotlinc 1.9.0`, JVM 21)**: 55/55 metode dieksekusi dan lulus, yaitu 34 riwayat lama dan 21 `ReceiptCostBreakdownTest` baru. Pengujian memakai **stub JUnit dan `TransactionModel`** pada test harness di luar ZIP. Bukan `testDebugUnitTest` Gradle dan **tidak** menguji Firebase/Compose/Android.
- **Pemeriksaan arsip**: CRC 26 berkas lama lulus; pada paket baru semua 26 dipertahankan byte-identik.
- **Belum dijalankan**: Android Studio `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleRelease`, `connectedDebugAndroidTest`, Firebase Emulator, maupun uji HP Samsung.
- Semua **155 pengujian manual** tetap **Belum diuji** sesuai CSV sebelumnya.

## Keputusan keamanan

Tidak ada penggantian dependensi, perubahan `Security Rules`, aktivitas Git/GitHub, Firebase deploy, atau penghapusan data. `ReceiptCostBreakdown` merupakan komponen presentasi murni: hasil AI yang belum dipastikan harus tetap diverifikasi pengguna dan tidak boleh disimpan otomatis.

## Integrasi yang dibutuhkan setelah source aktual tersedia

1. Pertahankan model transaksi dan field `Catatan` aktual. Jangan memodifikasinya jika sudah memadai.
2. Tambahkan field rincian opsional ke schema Gemini dan prompt. Pastikan `ReceiptParser` tidak menghitung pajak atau diskon dua kali dan mengirim `ReceiptCostBreakdown.editableNotes()` ke draf Catatan yang sudah ada.
3. Di `SummaryChartCard.kt`, pasang `LaunchedEffect(isCurrentPage)` **dengan konteks state asli**; periksa perubahan halaman. Jangan edit worm indicator.
4. Di `DashboardComponents.kt`, perbaiki format tanggal **di dalam** `TransactionTile` tanpa duplikasi. Pertahankan Catatan, pending writes, edit dan hapus.
5. Audit `LoginScreen.kt` serta implementasi diagnostik source-set release terhadap baseline. Jalankan Gradle dan pengujian Android sebelum menyatakan final.

**Penerapan langsung seluruh ZIP di atas source aktif belum dapat dijamin**, terutama `HomeScreen.kt`/`AuthDialogs.kt` dari 26 berkas lama. Bandingkan versi file pada proyek asli sebelum overlay.
