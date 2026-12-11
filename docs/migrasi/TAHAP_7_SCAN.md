# Money Tracker — Tahap 7: Scan Struk (Gemini lewat Firebase AI Logic)

Status (11 Desember 2026, setelah Final Fix + Final Polish):
- **BELUM di-build/diuji di Android Studio.** Belum ada scan sungguhan,
  belum ada uji kamera, belum ada Lint.
- Logika murni dan ViewModel sudah dijalankan di luar Android Studio
  (Kotlin 2.4.21 + kotlinx-coroutines 1.11.0, pengganti sederhana JUnit /
  `ViewModel` / coroutines-test): **56/56 test Tahap 7 lulus** (SimpleJson 6,
  ReceiptParser 34, ReceiptScanViewModel 16), dan 84 test lama domain/utils
  yang ikut dijalankan ulang tetap lulus. Test lain (Auth, Transaction
  ViewModel, dll.) tidak tersentuh dan baru terbukti lewat Gradle.

## 0. Final fix (audit Tahap 7)

| No | Temuan | Valid? | Perbaikan |
|---|---|---|---|
| 1 | Foto kamera sementara tertinggal saat kamera dibatalkan | **Ya** (`saved = false` hanya membersihkan `pendingCameraUri`) | Batal kamera → foto langsung dihapus. Kamera tidak ada / gagal dibuka (`ActivityNotFoundException`, `IllegalArgumentException`, `SecurityException`, …) → foto dihapus + pesan, tidak crash. `pendingCameraUri` selalu dibersihkan. Penghapusan setelah scan dipindah ke ViewModel (`ReceiptScanner.release` lewat `invokeOnCompletion`): berhasil, gagal, Batal, ganti sesi, scan kedua yang ditolak — tetap jalan walau coroutine dibatalkan sebelum mulai. `deleteCameraFile` hanya menghapus jika URI SAMA PERSIS dengan URI foto kamera aplikasi (`CameraTempFile.isCameraFile`), dan path yang dihapus dibentuk dari cache aplikasi, bukan dari URI → foto galeri tidak pernah terhapus |
| 2a | "Rp. 75.000" tidak terbaca | **Ya** (titik setelah "Rp" dianggap pemisah) | Mata uang "Rp", "Rp.", "IDR" dibuang di awal/akhir sebelum aturan pemisah; akhiran ",-" juga dikenali |
| 2b | Minus dibuang → nominal negatif jadi positif | **Ya** (`filter` membuang `-`) | Ada `-`/`−` di teks → ditolak → AMOUNT_UNREADABLE. Karakter lain selain angka/titik/koma juga ditolak |
| 3 | `adalahStruk` default `true` jika tidak ada / salah tipe | **Ya** | Tidak ada atau bukan boolean → UNREADABLE_RESPONSE; `false` → NOT_RECEIPT; `true` → validasi lanjut. Schema & prompt tidak berubah |
| 4 | `temperature = 0.1` untuk Gemini 3.x | **Ya**: menurut dokumentasi Firebase AI Logic (*Model parameters*), model Gemini 3.x penggunaan umum tidak mendukung `temperature`, `topK`, `topP` dan mengabaikannya; dokumentasi meminta parameter itu dihapus dari kode | `temperature` dihapus dari `generationConfig`, konstanta `TEMPERATURE` dihapus. JSON mime type, schema, token App Check *limited-use* (`useLimitedUseAppCheckTokens = true`), batas 60 detik, JPEG + prompt tetap |
| 5 | Pesan APP_CHECK menyuruh pakai token debug (tidak cocok untuk rilis) | **Ya** | "Aplikasi belum berhasil diverifikasi oleh App Check. Periksa konfigurasi keamanan aplikasi atau coba lagi nanti." Pemetaan error lain tidak berubah |
| 6 | Dokumen: tanggal enforcement App Check | **Ya** (tertulis "awal Juli 2026") | Dokumentasi resmi: 2 November 2026 (lihat 3A). Dokumen ini diperbarui seluruhnya |

### 0a. Final polish (audit kedua Tahap 7)

| No | Temuan | Perbaikan |
|---|---|---|
| 1 | Komentar & dokumen masih menyebut "Gemini 3 disarankan temperature 1,0 / nilai rendah membuat jawaban berulang" | Diganti dengan isi dokumentasi Firebase AI Logic: Gemini 3.x penggunaan umum tidak mendukung `temperature`/`topK`/`topP` (diabaikan), jadi sengaja tidak dicantumkan. `responseSchema` mengatur STRUKTUR jawaban, bukan menjamin isi foto terbaca benar. Kode `generationConfig` tidak berubah |
| 2 | Titik + koma bersamaan: pemisah ribuan dibuang tanpa memeriksa susunan kelompok | Bagian bulat wajib berkelompok benar (pertama 1–3 digit, berikutnya tepat 3); desimal tepat satu pemisah dengan 1–2 digit. Aturan satu-jenis-pemisah juga memeriksa kelompok pertama 1–3 digit. Ditolak: "1.2.3,50", "12.34,56", "1,2.3", "12345.678", "1.2345", "7.50.00" |
| 3 | Penomoran 6.2 tidak urut | Dirapikan 1–9 tanpa mengubah isi |

File final polish: `data/repository/ReceiptScannerRepository.kt` (komentar
saja), `domain/ReceiptParser.kt`, `ReceiptParserTest.kt`, dokumen ini.

### 0b. Koreksi dokumentasi App Check (audit ketiga Tahap 7)

| Temuan | Perbaikan |
|---|---|
| Komentar & dokumen menyebut `useLimitedUseAppCheckTokens = true` otomatis membuat token hanya berlaku sekali | Diluruskan sesuai dokumentasi App Check Firebase AI Logic: opsi itu membuat SDK memakai token *limited-use* (baru tiap permintaan, TTL 5 menit). Token baru benar-benar dikonsumsi sekali pakai setelah diverifikasi bila **Replay protection** di-Enforce di Console; bila belum, token masih bisa dipakai ulang selama TTL. Ditambah panduan Console (bagian 3D) |

File: `data/repository/ReceiptScannerRepository.kt` (KOMENTAR saja; kode
`Firebase.ai(..., useLimitedUseAppCheckTokens = true)` tidak berubah) dan
dokumen ini. Gradle, dependency, model, database, dan Tahap 1–6 tidak berubah.

File final fix: `ui/home/HomeScreen.kt`, `data/remote/ReceiptImageLoader.kt`,
`data/repository/ReceiptScannerRepository.kt`, `viewmodel/ReceiptScanViewModel.kt`,
`data/model/ScannedReceipt.kt`, `domain/ReceiptParser.kt`,
`domain/CameraTempFile.kt` (baru), `ReceiptParserTest.kt`,
`ReceiptScanViewModelTest.kt`, dokumen ini. Tahap 1–6 tidak disentuh. Kode yang memakai SDK Android /
  Firebase AI / App Check / Compose baru terbukti setelah build Gradle.
- Dibangun di atas `main` setelah Tahap 6 (tag `tahap-6.2`, worm indicator).

Cakupan (Tahap 1: F30–F34, bug B17–B22): tombol Scan Struk, pilih Kamera /
Galeri, kirim foto ke Gemini, baca hasil JSON, validasi, isi form Tambah
Transaksi + banner, **tanpa simpan otomatis**.

## 1. Alur

```
Tombol scan (putih, di atas tombol +)
  -> lembar "Scan Struk": Ambil Foto / Pilih dari Galeri
  -> foto diperkecil (maks 2000 × 3072 px, JPEG 85)
  -> dialog "AI sedang membaca struk..." (ada tombol Batal)
  -> Firebase AI Logic (Gemini 3.5 Flash-Lite) + token App Check
  -> JSON -> ReceiptParser (validasi)
  -> BERHASIL: form "Tambah Transaksi" terisi + banner
               "Diisi otomatis dari struk — periksa dulu sebelum disimpan."
               Pengguna memeriksa lalu menekan Simpan (alur simpan Tahap 5).
  -> GAGAL:    dialog "Scan struk gagal" + pesan + [Coba Lagi] [Isi Manual]
```

Tidak ada data yang ditulis ke Firestore selama scan. Yang menyimpan hanya
tombol Simpan di form (ID dipesan, anti dobel — Tahap 5).

## 2. File

| File | Aksi | Padanan Flutter |
|---|---|---|
| `data/model/ScannedReceipt.kt` | Baru: `ScannedReceipt`, `ReceiptScanError` (pesan), `ReceiptScanException` | `scanned_receipt_data.dart`, `ReceiptScanException` |
| `utils/SimpleJson.kt` | Baru: pembaca JSON kecil (lihat 6.4) | `jsonDecode` |
| `domain/ReceiptParser.kt` | Baru: `ReceiptParser`, `ReceiptFields`, `ReceiptTitleBuilder`, `ScanImageSizing` | `_parseResponse`, `_buildTitle`, `_shorten`, opsi `pickImage` |
| `domain/ReceiptPrompt.kt` | Baru: teks perintah AI | `_buildPrompt` |
| `domain/ReceiptErrorMapper.kt` | Baru: error SDK -> pesan | `_shortenError` |
| `domain/CameraTempFile.kt` | Baru (final fix): nama file kamera sementara + aturan "hanya file kamera sendiri yang boleh dihapus" | — |
| `data/remote/ReceiptImageLoader.kt` | Baru: baca, putar (EXIF), perkecil, kompres foto; file kamera sementara | `image_picker` (imageQuality/maxWidth) |
| `data/repository/ReceiptScannerRepository.kt` | Baru: `ReceiptScanner` + Firebase AI Logic | `ReceiptScannerService.scanReceipt` |
| `viewmodel/ReceiptScanViewModel.kt` | Baru: status Idle/Scanning/Scanned/Failed per sesi; melepas (menghapus) foto kamera setiap scan selesai | logika `_startReceiptScan` |
| `ui/scanner/ReceiptScanComponents.kt` | Baru: lembar sumber, dialog proses, dialog gagal, banner | `_ScanSourceSheet`, `_showScanningDialog`, banner di `AddTransactionSheet` |
| `debug/.../AppCheckSetup.kt` | Baru: App Check debug provider (build debug saja) | — (Flutter tanpa App Check) |
| `release/.../AppCheckSetup.kt` | Baru: App Check Play Integrity (build release) | — |
| `res/xml/file_paths.xml` | Baru: folder `cache/scan/` untuk FileProvider | — |
| `MoneyTrackerApplication.kt` | Diubah: `AppCheckSetup.install(this)` paling awal | — |
| `AppContainer.kt` | Diubah: `receiptScanner` | `ReceiptScannerService()` |
| `domain/TransactionForm.kt` | Diubah: `fromScan`, `newScanDraft`, draf `fromScan`/`scanDateMissing` | `existing ?? scannedData` |
| `ui/transaction/TransactionFormSheet.kt` | Diubah: parameter `scanned`, banner | `AddTransactionSheet(scannedData:)` |
| `ui/home/HomeScreen.kt` | Diubah: tombol scan, kamera/galeri, dialog, form dari scan, ruang bawah 160dp | FAB scan + `_startReceiptScan` |
| `ui/MoneyTrackerApp.kt` | Diubah: membuat `ReceiptScanViewModel` | — |
| `AndroidManifest.xml` | Diubah: `<queries>` kamera + FileProvider | — |
| `gradle/libs.versions.toml`, `app/build.gradle.kts` | Diubah: firebase-ai, appcheck-playintegrity (release), appcheck-debug (debug) | `google_generative_ai` |
| Test: `SimpleJsonTest`, `ReceiptParserTest`, `ReceiptScanViewModelTest` | Baru (6 + 34 + 16) | — |

**Dependency baru** (semua versi diatur Firebase BoM 35.2.0 yang SUDAH dipakai;
Gradle, AGP, Kotlin, JDK, SDK, Compose BOM tidak berubah):

| Library | Versi (BoM 35.2.0) | Untuk |
|---|---|---|
| `firebase-ai` | 18.2.0 | Gemini lewat Firebase AI Logic |
| `firebase-appcheck-playintegrity` | 20.1.0 | App Check build release (`releaseImplementation`) |
| `firebase-appcheck-debug` | 20.1.0 | App Check build debug (`debugImplementation`, tidak ikut APK rilis) |

Izin baru: **tidak ada**. Kamera dibuka lewat aplikasi kamera bawaan HP
(`ActivityResultContracts.TakePicture` + FileProvider), galeri lewat Photo
Picker. Tidak ada izin CAMERA maupun penyimpanan.

## 3. Langkah di Firebase Console (WAJIB, dilakukan Balqis)

Project: `money-tracker-bcc30` (dicatat di Tahap 2; **cocokkan sendiri**
dengan `project_id` di `app/google-services.json` sebelum mengubah apa pun).
Nama menu bisa sedikit berbeda jika tampilan Console berubah; gunakan kotak
pencarian Console.

**A. Aktifkan Firebase AI Logic**
1. Firebase Console → menu **AI Logic** (bagian Build / AI) → **Get started**.
2. Pilih penyedia **Gemini Developer API** → ikuti langkahnya sampai selesai.
   Paket Spark (gratis) cukup: `gemini-3.5-flash-lite` tidak wajib billing.
3. Menurut dokumentasi resmi Firebase AI Logic, pada **2 November 2026**
   Firebase otomatis memberlakukan (*enforce*) App Check untuk Firebase AI
   Logic di semua project. Project yang menunda atau mematikannya sementara
   akan diberlakukan ulang pada **21 Januari 2027** dan setelah itu tidak bisa
   dimatikan. Periksa di **Security → App Check → APIs**: Firebase AI Logic
   harus berstatus *Enforced*. Jangan dimatikan.

**B. Daftarkan aplikasi di App Check**
1. Console → **App Check** → tab **Apps** → aplikasi Android
   `com.example.moneytracker` → pilih **Play Integrity** → isi/periksa
   sidik jari **SHA-256** (sudah didaftarkan di Tahap 2) → **Save**.

**C. Token debug untuk HP uji (build debug)**
1. Install dan buka aplikasi dari Android Studio (build debug).
2. Android Studio → **Logcat** → cari `debug secret` (atau tag
   `DebugAppCheckProvider`). Ada baris:
   `Enter this debug secret into the allow list in the Firebase Console for your project: XXXXXXXX-XXXX-...`
3. Console → **App Check** → **Apps** → menu ⋮ aplikasi Android →
   **Manage debug tokens** → **Add debug token** → nama mis. `HP Infinix
   Balqis` → tempel token → **Save**.
4. Tutup lalu buka lagi aplikasi, coba scan.

Token debug = **RAHASIA** (siapa pun yang memilikinya bisa melewati App
Check). Jangan di-commit, jangan dikirim lewat chat, jangan di-screenshot
utuh. Jika bocor, hapus di **Manage debug tokens**. Token berubah jika
aplikasi di-uninstall / datanya dihapus → daftarkan ulang.

**D. Baseline & Replay protection untuk Firebase AI Logic**

Kode sudah meminta token *limited-use* (`useLimitedUseAppCheckTokens = true`),
tetapi perlindungan replay baru BERLAKU jika diatur di Console:

1. Console → **Security** → **App Check** → tab **APIs** → baris
   **Firebase AI Logic** → **Set up**.
2. **Baseline protection: Enforced** — permintaan tanpa token App Check yang
   sah ditolak (sesuai enforcement otomatis 2 November 2026, lihat 3A).
3. **Replay protection:** pilih sesuai tahap pengujian:
   - **Monitoring only** (disarankan dulu selama uji): permintaan tidak
     diblokir; pantau metrik penggunaan ulang token (mis. *Unverified:
     Reused token*) di halaman App Check.
   - **Enforced**: token *limited-use* dikonsumsi setelah diverifikasi,
     jadi hanya bisa dipakai sekali; permintaan yang memakai ulang token
     ditolak.
4. Simpan.

Cara kerja token (dokumentasi App Check Firebase AI Logic):
- `useLimitedUseAppCheckTokens = true` → SDK membuat token *limited-use*
  baru untuk setiap permintaan (tidak di-cache).
- TTL token *limited-use* **5 menit** dan tidak bisa diubah.
- Replay protection **Enforced** → setelah diverifikasi, token dikonsumsi
  dan hanya bisa dipakai **satu kali**.
- Replay protection **belum Enforced** → token *limited-use* masih bisa
  dipakai ulang sampai TTL 5 menitnya habis.
- Syarat SDK: Android BoM 34.14.0+ (App Check 19.1.0+). Proyek ini memakai
  BoM 35.2.0 (App Check 20.1.0), jadi terpenuhi.

Satu scan = satu permintaan = satu token baru, jadi Enforced tidak
mengganggu pemakaian normal. Pilihan yang dipakai saat uji dicatat di
bagian 9 (Hasil uji).

**E. Yang TIDAK dilakukan di tahap ini**
- **Jangan** mengaktifkan enforcement App Check untuk Cloud Firestore atau
  Authentication: aplikasi Flutter lama dan build release di luar Play Store
  akan ditolak. (Belum termasuk lingkup Tahap 7.)
- Rules Firestore TIDAK berubah; tidak ada deploy rules.

## 4. Keamanan & privasi

- **B17 diperbaiki:** tidak ada API key Gemini di kode, `strings.xml`,
  BuildConfig, APK, maupun repository. Permintaan ke Gemini lewat proxy
  Firebase AI Logic dan wajib membawa token App Check.
- **Token App Check *limited-use*:** `useLimitedUseAppCheckTokens = true`
  membuat SDK memakai token baru untuk setiap permintaan dengan TTL 5 menit.
  Token baru benar-benar sekali pakai (dikonsumsi setelah diverifikasi)
  jika **Replay protection** di-Enforce di Console (bagian 3D); jika belum,
  token masih bisa dipakai ulang selama TTL-nya berlaku.
- Debug provider hanya di `app/src/debug` + `debugImplementation`; APK rilis
  memakai Play Integrity.
- Foto kamera disimpan sementara di `cache/scan/struk_kamera.jpg` dan
  **dihapus** begitu tidak dipakai: setelah scan berhasil, gagal, atau
  dibatalkan (tombol Batal / ganti akun), dan saat kamera dibatalkan, tidak
  ada, atau gagal dibuka. Yang dihapus hanya file itu (URI harus sama persis
  dengan URI foto kamera aplikasi); foto galeri tidak pernah disentuh.
- Isi struk, foto, dan jawaban AI **tidak ditulis ke log**.
- Hasil scan **tidak pernah disimpan otomatis**; pengguna menekan Simpan.
- **Data ke Google:** foto dikirim ke Gemini Developer API. Pada kuota
  gratis (paket Spark), ketentuan Gemini API menyebut Google dapat memakai
  konten yang dikirim untuk meningkatkan produknya dan meminta agar data
  sensitif/pribadi tidak dikirim. Saat uji, hindari foto struk yang
  memuat nomor kartu, nama lengkap, alamat, atau data pribadi lain.

## 5. Asal angka

| Nilai | Asal |
|---|---|
| Model `gemini-3.5-flash-lite` | Flutter `_modelName`; per 7 Des 2026 masih model *featured* Firebase AI Logic, tanpa tanggal penghentian, tidak wajib billing |
| Temperature: **tidak dicantumkan** | Flutter memakai 0,1. Dokumentasi Firebase AI Logic (*Model parameters*): model Gemini 3.x penggunaan umum tidak mendukung `temperature`, `topK`, `topP` (diabaikan), jadi ketiganya sengaja tidak dicantumkan. Struktur jawaban dibatasi `responseSchema`; schema tidak menjamin isi foto terbaca benar, karena itu tetap ada ReceiptParser + pemeriksaan pengguna |
| Lebar foto maks 2000 px, JPEG 85 | Flutter `pickImage(maxWidth: 2000, imageQuality: 85)` |
| Tinggi foto maks 3072 px | Gemini mengecilkan gambar agar muat 3072 × 3072 (dokumentasi Firebase AI Logic); piksel di atasnya hanya memperbesar unggahan |
| Batas permintaan 20 MB | Dokumentasi Firebase AI Logic; foto 2000 × 3072 JPEG 85 jauh di bawahnya (± 0,5–2 MB) |
| Batas tunggu 60 detik | Ditetapkan Tahap 7: dialog tidak berputar selamanya (Flutter tanpa batas) |
| Judul: item 24 karakter, maks 2 item, total 60 karakter, "…" | Flutter `_shorten(rawItem, 24)`, `maxItemsShown = 2`, `maxTitleLength = 60` |
| Nominal maks Rp999.999.999.999 | `TransactionValidator.MAX_AMOUNT` (= rules Firestore) |
| Tanggal min 1 Jan 2000, maks besok | rentang date picker Tahap 5 (B22) + toleransi 1 hari beda zona waktu |
| Tombol scan 56dp, jarak 14dp ke tombol + | Flutter `SizedBox(height: 14)` di antara dua FAB |
| Ruang bawah daftar 160dp | 56 + 14 + 56 + 16 (margin) = 142dp + 18dp sisa |

Contoh ukuran foto: kamera 4000 × 3000 → skala min(1; 2000/4000; 3072/3000)
= 0,5 → **2000 × 1500**, decode dengan `inSampleSize` 2 (foto 12 MP tidak
dimuat penuh ke memori). Struk panjang 3000 × 9000 → skala min(1; 0,667;
0,341) = 0,341 → **1024 × 3072**.

Contoh judul: barang ["Sambal Udang", "Sambal Bawang", "Teh"] →
2 pertama ditampilkan + ", dll" → **"Belanja: Sambal Udang, Sambal Bawang, dll"**.

## 6. Perbaikan bug & perbedaan dari Flutter

### 6.1 Bug Tahap 1 yang diperbaiki
| Bug | Flutter | Kotlin |
|---|---|---|
| B17 | API key Gemini ditanam di APK (`--dart-define`) | Firebase AI Logic + App Check, tanpa API key |
| B18 | Tanggal tak terbaca → model diminta "perkiraan hari ini" (model tidak tahu hari ini, bisa mengarang tahun) | Model diminta string kosong; aplikasi mengisi HARI INI + catatan di banner |
| B19 | Nominal teks "75.000" → `[^0-9.]` → 75,0 (salah 1000×) | Schema memaksa angka (`Schema.long`); teks tetap dibaca gaya Indonesia: "75.000" → 75.000, "1.250.000,50" → 1.250.001 |
| B20 | Kategori bebas dari AI tersimpan apa adanya | Schema `enumeration` daftar pengeluaran + pencocokan tanpa beda huruf; selain itu "Lainnya" |
| B21 | "Bukan struk" hanya jika judul persis `Bukan struk belanja` | Field `adalahStruk` + judul dibandingkan tanpa beda huruf/spasi/titik |
| B22 | Tanggal sebelum 2000 → date picker crash | Tanggal di luar 1 Jan 2000 … besok dianggap tidak terbaca → hari ini |

### 6.2 Perbedaan lain (disengaja)
1. **Bentuk JSON dipaksa schema** (`responseSchema`), bukan hanya diminta di prompt.
2. **Tombol Batal** di dialog proses (Flutter: tidak bisa dibatalkan).
3. **Gagal → dialog** dengan "Coba Lagi" / "Isi Manual" (Flutter: SnackBar).
4. Tanggal form = tanggal struk dengan **jam sekarang** (Flutter: tengah
   malam), supaya transaksi baru tetap di atas transaksi lain hari itu.
5. Foto **diputar sesuai EXIF** sebelum dikirim, dan foto kamera dihapus
   setelah dipakai atau saat kamera dibatalkan.
6. **Terikat sesi:** ganti akun / logout membatalkan scan yang berjalan dan
   membuang hasilnya; hasil sesi lain tidak pernah tampil.
7. Judul kosong + tanpa barang → "Belanja" (Flutter: dianggap bukan struk).
8. **Temperature tidak dicantumkan** (Flutter 0,1): lihat bagian 5.
9. Jawaban AI wajib punya `adalahStruk` bertipe boolean; jawaban tidak
   lengkap tidak dianggap struk. Nominal teks negatif dan nominal dengan
   susunan pemisah yang salah ditolak.

### 6.3 Yang dipertahankan dari Flutter
Teks lembar sumber, dialog proses, dan banner; struk selalu Pengeluaran
(bisa diganti manual); kategori di luar daftar → chip "Lainnya"; pengguna
tetap harus menekan Simpan.

### 6.4 Kenapa pembaca JSON sendiri
Tahap 1 mencatat kandidat `kotlinx-serialization-json`. Jawaban AI hanya
satu objek 6 field, jadi dipakai `SimpleJson` (±175 baris, RFC 8259, diuji
6 test) supaya tidak menambah dependency / risiko bentrok versi dengan
library yang dibawa Firebase, dan bisa diuji tanpa Android.

## 7. Daftar uji

### Unit test (`.\gradlew testDebugUnitTest --rerun`)
Target **224 test**: 168 (Tahap 3–6) + 56 Tahap 7
(`SimpleJsonTest` 6, `ReceiptParserTest` 34, `ReceiptScanViewModelTest` 16).

Yang diuji test Tahap 7 (selain alur dasar):
- Nominal "Rp 75.000", "Rp. 75.000", "Rp75.000", "IDR 75.000", "75.000",
  "75.000 IDR", "Rp 75.000,-" → 75.000; "1.250.000", "1.250.000,50",
  "1,250,000.00", "75,000".
- Susunan pemisah: diterima "1.250.000", "1.250.000,50", "75.000", "75,5",
  "1,250,000.00", "75,000", "1,250.50"; ditolak "1.2.3,50", "12.34,56",
  "1,2.3", "12345.678", "1.2345", "7.50.00", "1.250.000,505",
  "1.250,000.00", "1234.567,89".
- Nominal negatif "-75000", "-Rp 75.000", "Rp -75.000", "Rp. -75.000",
  "−75.000", "75.000-" → ditolak (AMOUNT_UNREADABLE), tidak jadi positif.
- `adalahStruk` tidak ada / string / angka / null → UNREADABLE_RESPONSE;
  false → NOT_RECEIPT; true → lanjut.
- Foto dilepas tepat sekali: setelah berhasil (tidak sebelumnya), gagal,
  Batal, ganti sesi; foto scan kedua yang ditolak langsung dilepas.
- `CameraTempFile`: hanya URI kamera aplikasi sendiri yang cocok; URI
  galeri, Photo Picker, file lain, atau aplikasi lain tidak.

### Uji manual di HP (akun UJI, bukan akun data asli)
| No | Langkah | Harapan |
|---|---|---|
| S1 | Buka dashboard | Tombol scan putih (ikon dokumen) di atas tombol +; transaksi terakhir tidak tertutup tombol |
| S2 | Scan sebelum langkah 3C (token debug belum didaftarkan) | Dialog "Scan struk gagal" — biasanya "Aplikasi belum berhasil diverifikasi oleh App Check…" (atau "Fitur AI belum diaktifkan…" jika 3A belum). Tidak crash, tidak ada transaksi tersimpan. Catat pesan yang muncul di hasil uji |
| S3 | Ambil Foto struk minimarket (setelah 3A–3D) | Dialog "AI sedang membaca struk..." lalu form Tambah terisi: judul "Belanja: …", nominal = TOTAL, kategori, tanggal struk, banner |
| S4 | Periksa form S3 lalu Simpan | Transaksi muncul di riwayat & grafik (alur simpan Tahap 5) |
| S5 | Scan lagi lalu tutup form tanpa Simpan | Tidak ada transaksi baru (tidak ada simpan otomatis) |
| S6 | Pilih dari Galeri | Sama dengan S3 |
| S7 | Struk tanpa tanggal tercetak / tanggal buram | Tanggal = hari ini + teks "Tanggal tidak terbaca di struk, jadi diisi tanggal hari ini." |
| S8 | Foto bukan struk (mis. foto meja) | Dialog: "Foto ini sepertinya bukan struk belanja…"; Coba Lagi membuka lembar sumber, Isi Manual membuka form kosong |
| S9 | Mode pesawat lalu scan | Dialog gagal koneksi (atau batas waktu 60 detik); tidak ada transaksi tersimpan |
| S10 | Saat dialog proses tampil, tekan Batal | Dialog tertutup, tidak ada form / hasil yang muncul belakangan |
| S11 | Putar HP saat dialog proses dan saat form hasil scan terbuka | Dialog tetap; form tetap terisi + banner |
| S12 | Ambil Foto lalu batal di aplikasi kamera | Kembali ke dashboard tanpa pesan / tanpa scan; `cache/scan/struk_kamera.jpg` tidak ada (cek S17) |
| S13 | Struk foto miring / HP dipegang landscape | Hasil tetap terbaca (foto diputar sesuai EXIF) |
| S14 | Saat scan berjalan, buka Akun → Keluar | Setelah login akun lain, tidak ada form / pesan dari scan akun sebelumnya |
| S15 | Struk SPBU / parkir (tanpa rincian barang) | Judul = nama tempat dari AI, bukan "Belanja: …" |
| S16b | Console → App Check → APIs → Firebase AI Logic setelah beberapa scan (3D) | Baseline: Enforced. Replay: catat Monitoring only / Enforced; jika Enforced, scan normal tetap berhasil (satu scan = satu token baru) |
| S16 | Logcat saat scan | Tidak ada isi struk / jawaban AI di log (hanya log SDK, mis. token debug) |
| S17 | Cek file sementara: Android Studio → **Device Explorer** → `/data/data/com.example.moneytracker/cache/scan/` (build debug) setelah S3, S8, S9, S10, S12 | `struk_kamera.jpg` TIDAK ada setelah scan berhasil, gagal, Batal, atau kamera dibatalkan |
| S18 | Scan dari Galeri, lalu buka aplikasi Galeri/Foto HP | Foto struk di galeri tetap ada (tidak ikut terhapus) |
| S19 | Emulator tanpa kamera (jika ada): Ambil Foto | Dialog "Aplikasi kamera tidak ditemukan…", tidak crash |
| S20 | Setelah semua S1–S19: tambah, edit, hapus manual, tarik untuk refresh, geser grafik (worm), logout/login, Google Sign-In | Semua fitur Tahap 1–6 tetap berjalan |

Bandingkan setiap hasil dengan struk aslinya: AI bisa salah baca; itu
sebabnya form harus diperiksa sebelum disimpan.

## 8. Keterbatasan

1. Belum di-build; kemungkinan kecil ada beda API SDK (firebase-ai 18.2.0,
   App Check 20.1.0) yang baru ketahuan saat Gradle.
2. **Build release + Play Integrity**: lolos jika aplikasi di-install dari
   Google Play. APK rilis yang di-install manual umumnya ditolak App Check
   → scan gagal (fitur lain tetap jalan). Untuk uji tugas, pakai build debug.
3. Kuota gratis Gemini Developer API terbatas (permintaan per menit / per
   hari); jika habis, dialog menampilkan "Kuota AI sedang habis".
4. Jika aplikasi dimatikan sistem saat AI sedang membaca, hasil scan hilang
   (tidak ada yang tersimpan); pengguna cukup scan ulang.
5. Foto HEIC dari galeri hanya terbaca di Android 9+ (HP uji: Android 11).
6. Akurasi bergantung pada kualitas foto dan model; data tetap tebakan AI.

## 9. Hasil uji

Belum ada — diisi setelah pengujian di Android Studio dan HP.
