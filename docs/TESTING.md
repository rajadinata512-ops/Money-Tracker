# Pengujian Money Tracker — Tahap 10

> Hasil yang tercatat di sini hanya pengujian yang **benar-benar** dijalankan dalam audit ini. Klaim pemilik proyek bahwa tag Tahap 9 lulus `assembleDebug`, `testDebugUnitTest`, dan `lintDebug` dicatat sebagai informasi eksternal, **bukan** rerun/hasil test yang kami lihat.

## 1. Status bukti pengujian

| Jenis | Test ditemukan | Dijalankan | Lulus | Gagal | Dilewati | Status |
|---|---:|---:|---:|---:|---:|---|
| Pemeriksaan integritas arsip ZIP referensi | 4 | 4 | 4 | 0 | 0 | Lulus untuk arsip yang tersedia saja |
| Audit regex sink Log/secret/cleartext terhadap file Kotlin patch | 3 pola × 39 entri file | 117 pemeriksaan pola-per-file | 117 tidak menemukan pola | 0 pola cocok | 0 | Statis terbatas; **bukan** uji keamanan penuh |
| Unit test Android/JVM (`testDebugUnitTest`) | Belum dapat dihitung dari tag 9 | 0 | — | — | — | Tidak dijalankan: project/tag9 dan wrapper tidak tersedia |
| Android `assembleDebug` | — | 0 | — | — | — | Tidak dijalankan |
| `lintDebug` | — | 0 | — | — | — | Tidak dijalankan |
| `assembleRelease` / `bundleRelease` | — | 0 | — | — | — | Tidak dijalankan |
| `connectedDebugAndroidTest` | Belum dihitung | 0 | — | — | — | Tidak dijalankan: perangkat/emulator dan project tidak ada |
| Firestore Rules / Firebase Emulator | Belum dihitung | 0 | — | — | — | Tidak dijalankan |
| UI manual pada Samsung SM-A805F | 60+ skenario tersedia | 0 | — | — | — | Semua **Belum diuji** |

**Penting:** jumlah 131 metode test Tahap 8 berasal dari laporan historis. Tanpa seluruh test source dan runner tag 9, kami tidak menggunakannya sebagai angka ditemukan/lulus pada Tahap 10. Jangan menganggap pemeriksaan regex sama dengan unit test program.

## 2. Jalankan pada root project asli tag `tahap-9`

```powershell
.\gradlew.bat testDebugUnitTest --rerun-tasks
.\gradlew.bat assembleDebug
.\gradlew.bat lintDebug
.\gradlew.bat connectedDebugAndroidTest
```

Jika ingin build release **tanpa melakukan signing otomatis**:

```powershell
.\gradlew.bat assembleRelease
.\gradlew.bat bundleRelease
```

Simpan perintah, tanggal/jam, target SDK/JDK, device API, jumlah test per task, lokasi HTML/XML report, exit code, dan revisi source. Jika suatu task tidak ada, catat **tidak tersedia**, jangan ubah menjadi lulus.

## 3. Firebase Emulator (jangan terhubung ke production untuk pengujian destruktif)

1. Buat salinan **konfigurasi Firebase emulator khusus pengujian**, pakai project ID uji.
2. Jalankan emulator dari folder konfigurasi lokal: `firebase emulators:start --only auth,firestore` (jika kedua emulator dikonfigurasi). Gunakan `--only firestore` apabila Authentication emulator belum disiapkan.
3. Sambungkan build DEBUG/test source set ke host emulator secara eksplisit. Pada emulator Android, alamat host komputer biasanya `10.0.2.2`, sedangkan pada perangkat fisik pakai IP LAN sesuai environment. **Jangan menambahkan konfigurasi emulator ke kode production tanpa review**.
4. Uji Firestore Rules: UID A membaca/menulis data A (izinkan), UID B membaca/menulis data A (tolak), tanpa auth (tolak), field invalid pada create/update (tolak), data valid (izinkan).
5. Uji create-if-absent, konflik ID, timeout batch, transaksi dihapus setelah server commit, retry, dan `REVIEW_REQUIRED` dengan akun/folder uji, bukan data asli.
6. Ambil keluaran rules coverage serta hasil integrasi. Aturan yang berhasil pada emulator tetap perlu diverifikasi konfigurasinya benar-benar sama dengan yang direncanakan untuk rilis.

Dokumentasi resmi: https://firebase.google.com/docs/emulator-suite/connect_firestore dan https://firebase.google.com/docs/firestore/security/test-rules-emulator

## 4. Checklist manual perangkat

Gunakan `docs/manual/TEST_MATRIX_TAHAP10.csv` (ID, fitur, prasyarat, langkah, hasil harapan, hasil aktual, status, catatan). **Seluruh kolom hasil aktual kosong dan status `Belum diuji`**. Untuk Samsung SM-A805F dan Android lain, catat model, OS, versi app/build, koneksi, backend (emulator/test), dan waktu.

Kelompok skenario: autentikasi, isolasi akun, CRUD, offline/sinkronisasi, transfer & retry, scan dan privasi, grafik, UI/accessibility, rilis/lifecycle. Lakukan uji lebar 320/393/600 dp dan font scale 100/130/150/200% di emulator yang sesuai; ukuran fisik perangkat tidak otomatis sama dengan tiga lebar tersebut.

## 5. Kriteria berhenti & kelulusan

- **Blocker:** data lintas UID terbaca, transaksi salah tertimpa/hidup kembali, salinan transfer hilang tanpa konfirmasi, image/credential bocor, crash berulang pada alur utama, release mengandung provider debug/token.
- **Tidak lulus** jika status hanya berasal dari stub, *fixture*, atau dokumentasi tanpa integrasi Firestore/Android yang relevan.
- **Belum diuji ≠ lulus ≠ gagal**. Simpan bukti, perbaiki berdasarkan reproduksi, jalankan tes regresi; jangan melemahkan assertion agar terlihat hijau.

## 6. Format bukti tes

Setiap catatan hasil sebaiknya memuat: `ID`, `timestamp`, `source ref`, `buildType`, `device/OS`, `prasyarat`, `aksi`, `expected`, `actual`, `PASS/FAIL/BLOCKED/NOT_RUN`, `log/screenshot` yang **sudah disanitasi**. Jangan menulis UID asli, foto struk, token, atau data finansial produksi ke laporan publik.


## FinalFix — Bukti uji lokal dan pengujian lanjutan

**Dijalankan di lingkungan ini**: kompilasi Kotlin CLI (menggunakan stub untuk Android dan lifecycle), pengujian fungsi pengelolaan file (10 kasus stub + 9 kasus registry), serta uji perilaku sesi/callback ViewModel (16 kasus stub). Semua lulus pada harness lokal. Detail tepatnya di `docs/migrasi/LOG_UJI_KOTLIN_CLI_FINALFIX.md`. Hasil ini **tidak** menggantikan unit test Gradle, `AndroidJUnit4`, atau pengujian HP.

**Sudah ditulis, belum dijalankan**: tambahan 5 pengujian `ReceiptImageLoaderInstrumentedTest` (JPEG valid, kosong, rusak, besar, legacy), 10 kasus test `ReceiptScanSessionIsolationTest` dan 5 `CameraFileLeaseRegistryTest`. Metode lama tidak dihapus. `ReceiptScanViewModelTest` (16 metode lama) dilampirkan dengan perubahan terbatas pada setup: sesi uji aktif secara eksplisit, tanpa pengurangan assertion. Sumber file lama berasal dari referensi teks; cocokkan dengan checkout tag9.

Perintah dari direktori proyek tag-9 sesungguhnya (Windows PowerShell):

```powershell
.\gradlew.bat testDebugUnitTest --rerun-tasks
.\gradlew.bat assembleDebug
.\gradlew.bat lintDebug
.\gradlew.bat connectedDebugAndroidTest
```

Sediakan data foto JPEG valid, rusak, file kosong, resolusi besar; lakukan skenario sesi UID A → B, UID sama sesi beda, logout/null saat kamera eksternal masih terbuka, dan rotasi setelah TakePicture. **Belum ada bukti Android/Firebase/perangkat telah diuji di lingkungan ini.**
