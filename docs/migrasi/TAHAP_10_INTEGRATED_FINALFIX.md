# Money Tracker — Koreksi Akhir Integrated Tahap 10

**Tanggal:** 13 Desember 2026.  
**Status:** patch kumulatif untuk pengujian Android Studio, **belum terbukti lulus build/perangkat/Firebase**.  
**Dasar:** `MoneyTracker_Tahap10_BugFix_dan_Riwayat_Integrated.zip` (57 file) dan perbandingan sumber Android Studio commit `030dff4` yang tersedia sebagai ekspor teks. Semua file Integrated lama ditahan; sembilan file Kotlin/test yang membutuhkan koreksi diperbarui. Desain asli dipakai sebagai acuan dan tidak dibuat installer.

## Koreksi nyata

| File | Koreksi |
|---|---|
| `ui/transaction/TransactionFormSheet.kt` | Mengembalikan desain asli `TypeChip`, kategori dengan `FilterChip`, `formFieldColors()`, `ScanPrefillBanner`, pemilih tanggal rentang aman, pesan kesalahan kategori, `rememberModalBottomSheetState(confirmValueChange)` yang menolak sheet ditutup selama request, dan spinner pada tombol Simpan. Tetap mempertahankan sesi asal, stable transaction ID, hasil request, anti-duplikasi, rotasi, Catatan opsional, prefill scan, dan validasi maksimal 3000 karakter yang jelas di UI. |
| `ui/auth/LoginScreen.kt` | Memulihkan `SecondaryButton` dengan `isLoading`, spinner BusyAction.GOOGLE / GUEST, border dan padding asli. Validasi email tetap hanya setelah blur atau submit; field login dan layout tetap berpalet sama. |
| `data/remote/TransactionMapper.kt` | `note` adalah metadata opsional. Jika salah tipe atau terlalu panjang, transaksi **tetap dihitung dalam saldo**; tampilan menggunakan `note=""` dan flag `hasInvalidNote=true`. Tidak pernah mencatat nilai ke Logcat. Pemeriksaan angka, tanggal, jenis tetap ketat. |
| `data/model/TransactionModel.kt` | Menambah flag lokal `hasInvalidNote` dan flag edit `preserveUnreadableNote` dengan default untuk kompatibilitas konstruktor lama; kedua flag **tidak ditulis ke Firestore**. |
| `domain/TransactionForm.kt` | Mengalirkan flag preservasi dari transaksi ke form/draft ketika catatan salah format. Edit kolom lain tidak dengan sendirinya menghapus field note lama. |
| `data/repository/TransactionRepository.kt` | `FieldValue.delete()` pada note kosong **hanya** jika bukan kasus catatan rusak yang belum disentuh pengguna. Aksi edit lain tidak menghapus isi note server tanpa izin. |
| `domain/ReceiptCostParserAdapter.kt` | Menggunakan `ReceiptParser.stripCodeFence()` asli, mengganti whitespace termasuk CR/LF/tab pada nama merchant, dan mempertahankan seluruh rincian scan dalam note walaupun lebih panjang dari batas. Form menampilkan error dan meminta peninjauan, tanpa memotong diam-diam. |
| `test/.../TransactionNotesMapperTest.kt` | Menambah assertions transaksi dengan catatan salah tipe tetap valid dan tetap memengaruhi saldo, fallback catatan panjang, serta preservasi/edit eksplisit. |
| `test/.../ReceiptCostParserAdapterTest.kt` | Menambah kasus code fence `JSON`, nama merchant multiline, serta catatan scan panjang yang diblokir validasi dengan pesan jelas. |

## Risiko yang sengaja **tidak** diubah

- **Firestore Rules:** usulan lama `docs/usulan/FIRESTORE_RULES_CATATAN_OPTIONAL.md` tetap terpisah: `note` opsional, string, maksimal **3000 karakter**. Production Rules tidak dibaca/ditulis/deploy. Di Firebase Emulator wajib memverifikasi add/edit/clear note, transaksi lama lima field, isolasi UID, dan perilaku data note salah tipe. Dokumen dengan note salah tipe mungkin harus diperbaiki secara eksplisit oleh pengguna bila Rules baru memvalidasi seluruh dokumen pada update; aplikasi tidak mengubahnya otomatis.
- **Worm indicator, donut, grafik/saldo, riwayat, filter/tahun, transfer tamu terenkripsi/Keystore/codec, kamera/FileProvider, Gemini/App Check, SessionKey, debug-only diagnostics, font/warna/dependency**: tidak diubah pada koreksi ini. Sumber file aslinya tetap berupa patch Integrated sebelumnya, sehingga tidak ada bukti diff byte penuh terhadap semua source commit.
- Bila `note` lama rusak, transaksi **tetap ditampilkan dan dihitung**. Teks catatan disembunyikan; form menampilkan peringatan. Jika pengguna mengubah catatan dengan sengaja, nilai baru dikirim. Jika tidak menyentuh catatan, patch tidak menghapus atau menimpa note yang tidak terbaca.

## Inventaris dan batas bukti

- **78 metode unit test lama** dari ZIP Integrated tetap disertakan; **6 metode tambahan** dibentuk dari modifikasi dua berkas test → **84 metode @Test** dalam ZIP.
- **179 skenario manual lama** tersimpan tanpa perubahan byte pada enam CSV kumulatif; daftar pengecekan FinalFix ditambahkan sebagai panduan terpisah dan belum ditandai lulus.
- CLI lokal 13 Des 2026: **64/64** pengujian subset Kotlin lulus; hasil nyata dicatat dalam `LOG_UJI_KOTLIN_CLI_INTEGRATED_FINALFIX_64.log`. Pengujian dijalankan dengan stub JUnit dan seam Android/Firebase, tetapi mencakup implementasi sesungguhnya pada mapper, model, form, validasi dan cost breakdown. Kalkulasi `TransactionCalculator.summarize` disalin dari source TXT untuk harness dan dipakai pada uji saldo. **20 metode lain belum dijalankan pada tahap koreksi ini.**
- **`assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `lintDebug`, `connectedDebugAndroidTest`, Firebase Emulator, dan pengujian HP: BELUM DIJALANKAN**. Root Gradle, SDK/emulator dan konfigurasi Firebase penuh tidak ada di runtime pembuatan paket.
- Lima file TXT lama terbaca melalui pencarian dokumen, tetapi tidak dapat di-mount sebagai berkas fisik untuk verifikasi keseluruhan SHA sumber 124+ file. Paket ini adalah patch yang dibuat dengan merujuk source asli secara tekstual, **bukan kepastian lulus compile terhadap semua file proyek pengguna**.
- Tidak dilakukan akses GitHub, branch, commit, push/merge, atau deploy.

## Langkah penerapan setelah ZIP diunduh

1. Cadangkan project Android Studio sebelum menyalin patch. Cocokkan file yang berubah dengan sumber kerja saat ini karena pengguna mungkin sudah mempunyai revisi lokal.
2. Ekstrak ZIP pada root project. Aset biner termasuk kucing dan Roboto harus tetap dari project asli. ZIP ini **patch**, bukan aplikasi mandiri atau root project lengkap; jangan menghapus file lain.
3. Uji `./gradlew testDebugUnitTest --rerun-tasks`, `./gradlew assembleDebug`, `./gradlew lintDebug`, dan tes build release/debug sesuai kebijakan proyek.
4. Uji pembukaan/penutupan form sewaktu simpan, spinner, rotasi dan stable-ID; tes spinner Google/tamu, email blur/submit, scan Gemini dengan Catatan lebih dari 3000 karakter, transaksi dengan note salah tipe tanpa hilang dari saldo, dan tes Firebase Emulator atas usulan Rules.
5. Lanjutkan checklist `docs/manual/CHECKLIST_INTEGRATED_FINALFIX.md`. Jangan gunakan akun keuangan pribadi untuk uji awal. Tidak ada perubahan Rules production tanpa persetujuan pengguna.

**Dokumen ini adalah status terbaru.** Laporan Integrated dan tahap sebelumnya tetap ada sebagai catatan historis, termasuk hasil test terpisah yang bukan hasil uji koreksi ini.
