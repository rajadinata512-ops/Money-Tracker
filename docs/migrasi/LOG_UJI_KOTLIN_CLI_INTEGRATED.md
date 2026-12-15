# Catatan eksekusi pengujian lokal Kotlin/JVM — 13 Desember 2026

Pemeriksaan dilakukan pada subset kode Kotlin `app/src/main/java` yang dibuat dalam paket ini. Compiler lokal: `kotlinc` 1.9.0, target JVM 17. Harness JUnit sederhana dan stub minimal untuk beberapa dependency diletakkan **di luar ZIP deliverable**.

**Pengujian A:** 55 metode dari riwayat (`HistoryDateFilterTest`, `HistoryMonthSelectionTest`, `HistoryDateTimeLabelTest`) dan biaya struk (`ReceiptCostBreakdownTest`) lulus: `SUMMARY passed=55 failed=0 total=55`. File log lokal: `.mt10_integrated_work/harness/cli-55.log`.

**Pengujian B:** 64 metode lulus: 55 di atas **diulang** bersama sembilan metode `TransactionNoteIntegrationTest` (form editable, scan note, validasi, guest snapshot). Log `extended.log`: `SUMMARY passed=64 failed=0 total=64`.

**Pengujian C:** enam metode `TransactionNotesMapperTest` diuji dengan `Timestamp` stub: `SUMMARY passed=6 failed=0 total=6`.

**Total unik dieksekusi: 55 + 9 + 6 = 70; lulus 70, gagal 0.** Selain run bertahap di atas, seluruh 70 metode telah dijalankan ulang **dalam satu JAR Kotlin CLI**, hasil `SUMMARY passed=70 failed=0 total=70` tercatat pada `LOG_UJI_KOTLIN_CLI_ALL70.log`. Tidak ada unit test Gradle atau pengujian Android, Firebase, UI Compose, instrumentation, atau HP yang dijalankan.

**Tambahan yang baru ditulis tetapi belum dieksekusi**: 5 `ReceiptCostParserAdapterTest` dan 3 `GuestTransferNoteCodecTest`, perlu `SimpleJson` dan `ReceiptParser` aktual melalui Gradle.

Keberhasilan uji yang memanfaatkan stub **tidak** membuktikan kompatibilitas dengan Firebase maupun aplikasi Android. Tidak ada assertion existing yang dilemahkan pada file test yang dipertahankan.
