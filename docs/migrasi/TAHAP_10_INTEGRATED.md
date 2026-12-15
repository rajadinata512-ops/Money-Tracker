# MONEY TRACKER — Tahap 10 BugFix dan Riwayat Integrated

**Tanggal catatan:** 13 Desember 2026. **Status:** kandidat source terintegrasi, **belum** teruji pada Gradle/Android/Firebase/perangkat. Tidak ada aktivitas Git/GitHub, deploy Rules, signing, atau perubahan dependency.

## 1. Dasar pemeriksaan

- Baseline yang disebutkan dalam tiga lampiran source TXT aktual: commit `030dff4221f2ae45c58fb6d93fb8975f5e1147f9` (47 + 25 + 52 file teks). Keempat versi source dapat dikonsultasikan melalui pencarian berkas dan potongan lengkap relevan.
- Referensi `SummaryChartCard.kt` Tahap 6.2: commit `19e975c5660b66edb63b4fa8113ed99dcaf6fca8` (1 file).
- Patch kumulatif sebelumnya: 31 file (riwayat, filter, wording, catatan rincian, 55 tes, 155 skenario manual).
- **Keterbatasan material**: ekspor TXT tidak berhasil dipasang sebagai file biasa di runtime, sehingga SHA-256 sumber asli belum dapat dihitung ulang; sebagian file Kotlin lengkap pada paket adalah penulisan ulang berbasis isi/kontrak yang berhasil dibaca, bukan hasil edit byte-ke-byte source aktif. SHA manifest paket hanya membuktikan isi *hasil* ini. Tidak ada file root Gradle/keystore/Rules/asset biner.

## 2. Audit dan tindakan kode

| Prioritas | Source | Tindakan | Batas verifikasi |
|---|---|---|---|
| P1 | `TransactionModel.kt`, `TransactionForm.kt`, `TransactionValidator.kt` | `note` opsional, maksimal 3000 karakter; form edit & hasil scan meneruskan catatan | Uji domain lokal subset; build penuh pending |
| P1 | `FirestorePaths.kt`, `TransactionMapper.kt`, `TransactionRepository.kt` | `note` disimpan bila tidak kosong, dibaca saat edit, `FieldValue.delete()` saat sengaja dikosongkan, tetap membaca amount Double bulat | Uji mapper lokal; **Rules produksi belum tersedia** |
| P1 | `GuestTransferPlan.kt`, `GuestTransferRecord.kt` | Catatan ikut snapshot terenkripsi; codec tetap v2, menerima v1, `attempted/confirmed/conflicts` tetap diikat | Uji sebagian domain; codec serializer lengkap pending |
| P1 | `ReceiptPrompt.kt`, `ReceiptScannerRepository.kt`, `ReceiptCostBreakdown.kt`, `ReceiptCostParserAdapter.kt`, `ScannedReceipt.kt` | Structured response rincian opsional; nama merchant, subtotal, pajak, biaya lain, grand total; catatan diprefill, tak ada autosave | 21 uji cost lama lulus, 5 uji adapter belum dieksekusi terhadap parser aktual |
| P2 | `HomeScreen.kt`, `History*`, `HistoryDateFilterComponents.kt`, `FullDateTransactionTile.kt` | Satu bulan riwayat, tanggal lengkap satu kali, manual date, status pending; saldo/grafik global | 34 uji domain lokal lulus, UI Compose pending |
| P2 | `SummaryChartCard.kt` | Trigger reveal `LaunchedEffect(isCurrentPage)` sesuai Tahap 6.2; `rememberSaveable`, alpha 0.82f; worm algorithm dipertahankan | Uji visual/Compose belum jalan, bukan jaminan byte-identik |
| P3 | `LoginScreen.kt` | `rememberSaveable` email tetap, validasi email setelah blur/submit | Uji UI/IME belum jalan |
| Aman | `AuthDialogs.kt`, `AppCheckSetup`, diagnostik debug/release | Wording dari FinalVerified, kode App Check/diagnostik tidak diubah | Source set release kosong secara statis; APK release belum diperiksa |

### Catatan perbedaan penting dengan permintaan

Instruksi sebelumnya meminta perubahan tanggal **langsung** dalam `DashboardComponents.TransactionTile`. Karena byte source UI aktual tidak dapat dipasangkan langsung dan komponen lama tetap dipakai pada bagian lain aplikasi, paket ini memakai `FullDateTransactionTile` untuk riwayat sebagai **satu kartu mandiri**, bukan baris tanggal di luar `TransactionTile`. `HistoryTransactionTile` wrapper dihapus dari penggunaan riwayat sehingga label tanggal/jam tidak diduplikasi. Ini menjaga file `DashboardComponents.kt` baseline tidak ditimpa, namun visual akhir harus dibandingkan di HP.

### Catatan implementasi scan

Kompatibilitas respons JSON lama dipertahankan pada `ReceiptParser.parse`. `ReceiptCostParserAdapter` hanya memproses detail setelah parser utama menyatakan sukses; field opsional yang tidak ada diabaikan. Reader tidak menjumlah ulang item untuk mengganti subtotal dan tidak menambahkan pajak ke grand total. Contoh Burger Bangor: item Rp22.727 dan Rp27.272, subtotal Rp50.000, pajak Rp5.000, Grand Total Rp55.000 → nominal **Rp55.000**. Pengguna tetap wajib menekan Simpan sendiri setelah memeriksa Catatan. Jenis data yang tidak valid dilewati secara defensif.

### Catatan keamanan transfer

Checkpoint `attemptedIds/confirmedIds/conflictIds`, status `REVIEW_REQUIRED`, verifikasi UID, penulisan bersyarat, dan enkripsi AES-GCM/Android Keystore di modul non-patch tetap seperti sebelumnya. `GuestTransferCodec` menyertakan note sebagai nilai opsional pada record v2 dan membaca v1 dengan note kosong. Transaksi yang disalin hanya boleh disimpan oleh pengelola transfer sesuai mekanisme lama; tidak ada penyalinan otomatis tambahan.

## 3. Hasil pengujian yang benar-benar terjadi

| Jenis | Ditemukan/dijalankan | Lulus | Gagal | Keterangan |
|---|---:|---:|---:|---|
| Kotlin CLI domain riwayat dan cost | 55 | 55 | 0 | `kotlinc` 1.9.0 + harness JUnit minimal + stub domain tertentu |
| Kotlin CLI form/notes/guest transfer | 9 | 9 | 0 | Real model/form/validator/GuestTransferPlan, komponen pendukung test-only |
| Kotlin CLI mapper | 6 | 6 | 0 | Real mapper dengan stub Firebase Timestamp hanya pada test harness |
| **Kotlin CLI total** | **70** | **70** | **0** | Sebagian 55 diuji ulang di subset 64; jumlah unik teruji adalah 70, bukan 125 |
| Test adapter parser baru | 5 disediakan | — | — | **Belum dieksekusi** terhadap `SimpleJson` dan `ReceiptParser` aktual |
| Test guest codec baru | 3 disediakan | — | — | **Belum dieksekusi** terhadap `SimpleJson` aktual |
| `testDebugUnitTest` Gradle | — | — | — | **Tidak dijalankan**; root Gradle/source lengkap tidak tersedia |
| `assembleDebug`, `assembleRelease`, `lintDebug` | — | — | — | **Tidak dijalankan** |
| Instrumentation, Firebase Emulator, HP Samsung | — | — | — | **Tidak dijalankan** |
| Pemeriksaan ZIP/hash final | dilakukan | lihat manifest | — | Mengesahkan arsip, **bukan** keberhasilan Android |

*Pengujian Kotlin CLI dengan stub tidak menguji Firebase, Compose, lifecycle atau seluruh modul produksi.* Unit test lama pada project asli tidak dihapus, tetapi tidak dapat dibuktikan semuanya lulus dari runtime ini.

## 4. Keterbatasan yang harus diselesaikan sebelum pemasangan produksi

1. **Risiko tinggi—Firestore Rules**: bila rules `hasOnly()` saat ini hanya lima field, dokumen ber-note akan ditolak. Perlu persetujuan & uji Emulator pada usulan `docs/usulan/FIRESTORE_RULES_CATATAN_OPTIONAL.md`, tanpa melonggarkan validasi UID dan nominal.
2. **Risiko tinggi—kompatibilitas source**: sejumlah file lengkap adalah rekonstruksi berdasarkan API/struktur aktual yang terbaca secara terindeks; verifikasi merge/diff lokal serta build Gradle wajib.
3. **Risiko sedang—User interface**: form transaksi dan chart berisi implementasi lengkap, bukan edit minimal byte terhadap UI aktif. Pastikan fitur Catatan, seluruh gesture edit/hapus, profil, scanner, status pending, worm, dan visual asli tetap sama pada HP.
4. **Risiko sedang—transfer**: uji encode/decode format lama (v1/v2) memakai kode codec lengkap, keystore nyata, checkpoint dan commit server sebelum dipakai dengan data penting. Tidak ada penghapusan otomatis baru.
5. **Risiko sedang—model Gemini**: schema structured-output opsional harus diverifikasi dengan versi Firebase AI Logic yang dipasang di project asli; backend online belum dijalankan.
6. **Risiko rendah—aset biner**: tidak disertakan; tetap milik project asli.

## 5. Checklist akseptansi

Periksa seluruh skenario pada `docs/manual/UJI_TAHAP10_INTEGRASI.csv` bersama 155 skenario lama. Jangan menandai PASS sebelum pengujian nyata; gunakan akun uji, server Emulator, koneksi offline, pergantian UID/sesi, add/edit/delete, dan struk contoh.

**Kesimpulan:** file kode Kotlin dan integrasi antarbagian *tersedia sebagai kandidat*, 70 pengujian lokal telah lulus. Status **belum** layak disebut build-verified/production-ready sampai proyek asli bisa dibuild dan Security Rules/Emulator/HP diperiksa.
