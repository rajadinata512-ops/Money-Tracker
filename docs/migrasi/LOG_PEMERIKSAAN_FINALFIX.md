# Bukti pemeriksaan terarah — FinalFix riwayat

Waktu: 13 Desember 2026, lokal pengembangan (tanpa project Gradle asli).

## Pemeriksaan statis (kode asli patch FinalComplete + perubahan UI)

```text
PASS HistoryChoice tidak memakai LazyColumn
PASS HistoryChoice memakai DropdownMenuItem langsung
PASS Dialog tahun terpisah
PASS Dialog tahun memakai LazyColumn dengan heightIn 320 dp
PASS State filter menggunakan rememberSaveable
PASS Validasi jumlah hari ketika tahun berubah
PASS Validasi jumlah hari ketika bulan berubah
PASS Pilihan tahun mempunyai stable key
PASS Tombol tahun dan pilihan tahun minimal 48 dp
PASS Seluruh 16 file lama yang tidak ditargetkan tetap byte-identik
PASS Kedua CSV 75+26 dari Tahap 10 FinalFix byte-identik
PASS Jumlah skenario 155 (147 lama + 8 tambahan)
PASS ID skenario tidak duplikat
PASS 8 skenario baru belum diuji
SUMMARY pass=14 fail=0 total=14
```

Pemeriksaan di atas membaca source `.kt` dan isi kedua ZIP sebelumnya, **bukan** merender Composable.

## Pengujian Kotlin CLI

Perintah (dalam harness lokal, tidak diikutkan ZIP):

```bash
kotlinc [stub TransactionModel + stub org.junit.Test/Assert] \
  HistoryDateFilter.kt HistoryDateTimeLabel.kt HistoryMonthSelection.kt \
  HistoryDateFilterTest.kt HistoryDateTimeLabelTest.kt HistoryMonthSelectionTest.kt \
  RunAll.kt -include-runtime -d history-unit-tests.jar
java -jar history-unit-tests.jar
```

Hasil `SUMMARY passed=34 failed=0 total=34` tercatat dalam `LOG_UJI_KOTLIN_CLI_FINALFIX.log`. Metode domain sebelumnya tidak diubah.

## Yang TIDAK dijalankan

- Gradle: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `connectedDebugAndroidTest`.
- Compiler Kotlin terhadap UI Compose, rendering dialog, Android SDK dan build release.
- Firebase Emulator, pengujian HP, manual test 155 skenario.
- Integrasi langsung dengan source aktual `MoneyTracker_Source_Aktual_Tahap10.zip` (arsip tidak ditemukan).

Kesesuaian Kotlin/Compose UI **belum dibuktikan** oleh 34 test tersebut. Semua hasil manual dibiarkan `Belum diuji`.
