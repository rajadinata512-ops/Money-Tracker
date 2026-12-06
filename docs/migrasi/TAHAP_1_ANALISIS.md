# Money Tracker — Analisis Migrasi Flutter → Android Native (Tahap 1)

Dokumen ini adalah hasil Tahap 1: analisis source Flutter lama, pemetaan fitur ke
Kotlin + Jetpack Compose, daftar bug source lama beserta rencana perbaikannya,
struktur project, daftar dependency, dan pemeriksaan konfigurasi Android Studio.

Tanggal analisis: 6 Desember 2026. Versi library diverifikasi dari dokumentasi
resmi pada tanggal tersebut (lihat bagian 8).

---

## 1. Ringkasan arsitektur aplikasi Flutter lama

| Lapisan Flutter | File | Peran |
|---|---|---|
| Entry point | `main.dart` | Inisialisasi Firebase, locale `id_ID`, `MultiProvider`, tema light, `_AuthGate` |
| Service | `firestore_service.dart` | Semua panggilan Firebase Auth + Firestore (`users/{uid}/transactions`) |
| Service | `receipt_scanner_service.dart` | Gemini multimodal via package `google_generative_ai` + API key `--dart-define` |
| State | `auth_provider.dart` | Status login, auto sign-in anonymous, mapping error Indonesia |
| State | `transaction_provider.dart` | Stream real-time, total pemasukan/pengeluaran/saldo, CRUD |
| Model | `transaction_model.dart`, `scanned_receipt_data.dart` | Model transaksi + mapping Firestore; hasil scan (belum punya id) |
| UI | `login_screen_custom.dart` | Login/daftar (toggle), lupa password, lanjut sebagai tamu |
| UI | `home_screen.dart` | Dashboard, riwayat per bulan, FAB tambah & scan, alur scan struk |
| UI | `add_transaction_sheet.dart` | Bottom sheet tambah/edit/hapus, prefill dari scan |
| UI | `summary_chart.dart` | Kartu ringkasan 2 halaman (donut pemasukan-pengeluaran, donut kategori) |
| UI | `profile_sheet.dart` | Info akun, tombol login email (tamu), logout |
| Utils | `app_colors.dart`, `currency_formatter.dart`, `rupiah_input_formatter.dart`, `transaction_categories.dart`, `transaction_grouping.dart` | Palet, format Rupiah, input nominal, kategori, grouping bulan |
| Keamanan | `firestore.rules` | Akses hanya pemilik UID + validasi field |

Pola Flutter: `Provider` (ChangeNotifier) ≈ ViewModel + StateFlow di Android.
`FirestoreService` ≈ Repository. Bottom sheet & dialog ≈ `ModalBottomSheet` &
`AlertDialog` di Compose.

---

## 2. Daftar seluruh fitur aplikasi lama

| Kode | Fitur |
|---|---|
| F01 | Inisialisasi Firebase & format tanggal Indonesia |
| F02 | Tema light, palet 9 warna, font Roboto |
| F03 | Auto login anonymous saat pertama dibuka |
| F04 | Gerbang autentikasi (loading → login → dashboard) |
| F05 | Login email & password |
| F06 | Registrasi email & password (toggle di halaman yang sama) |
| F07 | Lupa password (dialog, email reset, snackbar hijau/merah) |
| F08 | Lanjutkan sebagai Tamu |
| F09 | Validasi email (regex wajib TLD) & password minimal 6 karakter |
| F10 | Tampilkan/sembunyikan password |
| F11 | Pesan error autentikasi berbahasa Indonesia |
| F12 | Logout |
| F13 | Bottom sheet profil (avatar, email/“Pengguna Tamu”, tombol login, keluar) |
| F14 | Model transaksi + fallback kategori “Lainnya” untuk dokumen lama |
| F15 | Stream transaksi real-time, urut tanggal terbaru |
| F16 | Tambah transaksi |
| F17 | Edit transaksi (id tetap) |
| F18 | Hapus transaksi (dari sheet edit & tekan-lama di daftar) dengan konfirmasi |
| F19 | Total pemasukan, pengeluaran, saldo |
| F20 | Kartu saldo gradient |
| F21 | Riwayat dikelompokkan per bulan + ringkasan bulanan |
| F22 | Tile transaksi (ikon panah, kategori · tanggal, nominal +/-) |
| F23 | Empty state |
| F24 | Pull-to-refresh |
| F25 | Form: tipe, judul, nominal, kategori (chip), kategori custom “Lainnya”, tanggal |
| F26 | Input nominal dengan pemisah ribuan otomatis, maks 12 digit |
| F27 | Date picker (jam:menit dipertahankan) |
| F28 | Kartu Ringkasan Keuangan 2 halaman + indikator titik |
| F29 | Donut kategori: 3 terbesar + gabungan “Lainnya” |
| F30 | Scan struk: pilih Kamera/Galeri |
| F31 | Kirim foto ke Gemini, minta JSON terstruktur |
| F32 | Parsing & validasi hasil (bukan struk, nominal 0, tanggal) |
| F33 | Judul otomatis “Belanja: A, B, dll” |
| F34 | Prefill form + banner “Diisi otomatis dari struk” (tidak auto-save) |
| F35 | Firestore Security Rules |

---

## 3. Tabel perbandingan implementasi Flutter → Android native

| Fitur | Cara kerja di Flutter | Source Flutter | Pendekatan Android native | File Kotlin | Dependency |
|---|---|---|---|---|---|
| F01 | `Firebase.initializeApp` + `initializeDateFormatting('id_ID')` | `main.dart` | Firebase diinisialisasi otomatis oleh plugin google-services; `java.time` + `Locale("id-ID")` (minSdk 26 sudah mendukung `java.time` tanpa desugaring) | `MoneyTrackerApplication.kt`, `utils/DateFormatter.kt` | Firebase BoM |
| F02 | `ThemeData(useMaterial3)`, `AppColors` | `main.dart`, `app_colors.dart` | `MaterialTheme` + `lightColorScheme` dari palet, font Roboto dibundel | `ui/theme/Color.kt`, `Type.kt`, `Shape.kt`, `Theme.kt` | Compose BOM |
| F03 | `AuthProvider._init` → `signInAnonymously` jika `currentUser == null` | `auth_provider.dart` | `AuthRepository.ensureSession()` hanya pada pemakaian PERTAMA (flag di SharedPreferences), tidak setelah logout | `data/repository/AuthRepository.kt`, `data/local/SessionPreferences.kt` | firebase-auth |
| F04 | `_AuthGate` membaca `isLoading`/`isLoggedIn` | `main.dart` | `AuthViewModel` mengekspos `StateFlow<AuthState>`; root composable memilih layar | `ui/MoneyTrackerApp.kt`, `viewmodel/AuthViewModel.kt` | lifecycle-viewmodel-compose, lifecycle-runtime-compose |
| F05 | `signInWithEmailAndPassword` | `login_screen_custom.dart`, `firestore_service.dart` | `FirebaseAuth.signInWithEmailAndPassword().await()` | `ui/auth/LoginScreen.kt`, `AuthRepository.kt` | firebase-auth, kotlinx-coroutines-play-services |
| F06 | `createUserWithEmailAndPassword` (UID baru) | sama | Jika user tamu: `linkWithCredential` (UID & transaksi tetap). Jika belum login: `createUserWithEmailAndPassword` | `AuthRepository.kt` | firebase-auth |
| F07 | `sendPasswordResetEmail`, snackbar hijau/merah | `login_screen_custom.dart` | Dialog Compose + `sendPasswordResetEmail().await()` | `ui/auth/ForgotPasswordDialog.kt` | firebase-auth |
| F08 | `continueAsGuest` → `signInAnonymously` | `auth_provider.dart` | Tombol tamu memanggil `signInAnonymously` secara eksplisit | `AuthRepository.kt`, `LoginScreen.kt` | firebase-auth |
| F09 | Regex email + panjang password | `login_screen_custom.dart` | Fungsi validasi murni (bisa unit test) dengan regex yang sama | `domain/AuthValidator.kt` | — |
| F10 | `obscureText` + IconButton | `login_screen_custom.dart` | `PasswordVisualTransformation` + ikon Visibility | `LoginScreen.kt` | material-icons-extended |
| F11 | `_mapAuthError` (switch kode) | `auth_provider.dart` | Mapping `FirebaseAuthException.errorCode` + `FirebaseNetworkException` | `utils/FirebaseErrorMapper.kt` | firebase-auth |
| F12 | `signOut` | `profile_sheet.dart` | `signOut` + konfirmasi khusus tamu (data tamu tidak bisa diakses lagi) | `AuthRepository.kt`, `ProfileSheet.kt` | firebase-auth |
| F13 | Bottom sheet profil | `profile_sheet.dart` | `ModalBottomSheet` | `ui/profile/ProfileSheet.kt` | material3 |
| F14 | `TransactionModel.fromMap/toMap` | `transaction_model.dart` | `data class Transaction` + mapper Firestore; nominal disimpan sebagai bilangan bulat Rupiah | `data/model/Transaction.kt`, `data/remote/TransactionMapper.kt` | firebase-firestore |
| F15 | `snapshots()` + `orderBy('date', desc)`; re-subscribe saat uid berubah | `firestore_service.dart`, `transaction_provider.dart` | `callbackFlow` + `addSnapshotListener`; `flatMapLatest` pada UID → listener lama otomatis berhenti & data dibersihkan | `data/repository/TransactionRepository.kt`, `viewmodel/TransactionViewModel.kt` | firebase-firestore, coroutines |
| F16–F18 | `add`, `update`, `delete` | `firestore_service.dart` | `add()`, `document(id).set()/update()`, `delete()` dengan hasil sukses/gagal eksplisit | `TransactionRepository.kt` | firebase-firestore |
| F19 | Getter `totalIncome`, `totalExpense`, `balance` | `transaction_provider.dart` | Fungsi murni `summarize(transactions)` | `domain/TransactionCalculator.kt` | — |
| F20 | `_BalanceCard` gradient | `home_screen.dart` | Composable + `Brush.linearGradient`, teks saldo menyusut otomatis bila terlalu panjang | `ui/home/BalanceCard.kt` | compose |
| F21 | `groupTransactionsByMonth`, `calculateMonthlyTotals`, list datar header+item | `transaction_grouping.dart`, `home_screen.dart` | Fungsi murni grouping + `LazyColumn` (header & item) | `domain/TransactionGrouping.kt`, `ui/home/TransactionHistory.kt` | foundation |
| F22 | `_TransactionTile` (tap = edit, tekan-lama = hapus) | `home_screen.dart` | `Modifier.combinedClickable` | `ui/home/TransactionTile.kt` | foundation |
| F23 | `_EmptyState` | `home_screen.dart` | Composable empty state (+ maskot kucing) | `ui/home/EmptyState.kt` | — |
| F24 | `RefreshIndicator` (delay palsu 400 ms) | `home_screen.dart` | `PullToRefreshBox` + cek koneksi ke server sungguhan | `ui/home/HomeScreen.kt` | material3 |
| F25 | `AddTransactionSheet` (mode tambah/edit/scan) | `add_transaction_sheet.dart` | `ModalBottomSheet` + state form di ViewModel | `ui/transaction/TransactionFormSheet.kt`, `viewmodel/TransactionFormViewModel.kt` | material3 |
| F26 | `RupiahInputFormatter` (format ulang teks & hitung posisi kursor) | `rupiah_input_formatter.dart` | State hanya menyimpan digit mentah; tampilan bertitik lewat `VisualTransformation` (kursor tidak pernah “macet”) | `utils/RupiahVisualTransformation.kt`, `utils/CurrencyFormatter.kt` | — |
| F27 | `showDatePicker` 2000 … hari ini+365 | `add_transaction_sheet.dart` | `DatePickerDialog` Material 3, jam:menit dipertahankan | `TransactionFormSheet.kt` | material3 |
| F28 | `PageView` 2 halaman + dot indicator | `summary_chart.dart` | `HorizontalPager` + indikator | `ui/home/SummaryChartCard.kt` | foundation |
| F29 | `fl_chart PieChart`, top 3 + “Lainnya” | `summary_chart.dart` | Donut digambar dengan Compose `Canvas` (tanpa library tambahan); logika breakdown di fungsi murni | `ui/components/DonutChart.kt`, `domain/CategoryBreakdown.kt` | foundation |
| F30 | `image_picker` (kamera/galeri, quality 85, maxWidth 2000) | `home_screen.dart` | Activity Result API: `TakePicture` + `FileProvider`, Photo Picker `PickVisualMedia` (tanpa izin penyimpanan) | `ui/scanner/ScanSourceSheet.kt`, `utils/ImageCompressor.kt` | activity-compose, exifinterface |
| F31 | `GenerativeModel` + API key di APK | `receipt_scanner_service.dart` | Firebase AI Logic (`Firebase.ai`) + App Check; tidak ada API key Gemini di APK; JSON schema | `data/repository/ReceiptScannerRepository.kt` | firebase-ai, firebase-appcheck-* |
| F32 | `_parseResponse` | `receipt_scanner_service.dart` | Parser murni + validasi (dapat diuji tanpa internet) | `domain/ReceiptParser.kt` | kandidat: kotlinx-serialization-json |
| F33 | `_buildTitle`, `_shorten` | `receipt_scanner_service.dart` | Fungsi murni dengan aturan sama (24 / 2 / 60 karakter) | `domain/ReceiptTitleBuilder.kt` | — |
| F34 | `scannedData` prefill + banner | `add_transaction_sheet.dart`, `home_screen.dart` | `ReceiptScannerViewModel` → prefill form; simpan hanya lewat tombol | `viewmodel/ReceiptScannerViewModel.kt` | — |
| F35 | `firestore.rules` | `firestore.rules` | Rules diperbaiki (create & update simetris, whitelist field, batas panjang) | `firestore.rules` (root project) | — |

---

## 4. Bug & kelemahan source Flutter lama (dan perbaikannya)

| No | Lokasi | Masalah | Dampak | Perbaikan di Kotlin | Tahap |
|---|---|---|---|---|---|
| B01 | `firestore.rules` | `update` tidak memvalidasi `date` dan `category`; tidak ada whitelist field; panjang `title`/`category` tidak dibatasi | Dokumen bisa diubah jadi `date` berupa string → `fromMap` gagal cast `Timestamp`; field sampah bisa ditambahkan | Satu fungsi validasi dipakai create & update, `keys().hasOnly([...])`, batas panjang | 4 |
| B02 | `auth_provider.dart` `_init` | Setiap app dibuka tanpa sesi → otomatis buat akun anonymous, termasuk setelah user sengaja logout | Melanggar aturan “jangan buat akun tamu baru setelah logout tanpa tindakan user”; akun anonymous yatim menumpuk | Auto-anonymous hanya pada pemakaian pertama (flag lokal) | 3 |
| B03 | `auth_provider.dart` `_init` | Stream auth langsung mengirim `null` → `isLoading=false` sebelum `signInAnonymously` selesai | Layar Login “berkedip” sesaat di awal | Status `Loading` sampai sign-in otomatis selesai | 3 |
| B04 | `profile_sheet.dart` + `login_screen_custom.dart` | Tamu yang “daftar” memakai `createUserWithEmailAndPassword` (UID baru), bukan account linking | Semua transaksi tamu tertinggal di UID lama, tidak bisa diakses | `linkWithCredential` (UID tetap) | 8 |
| B05 | sama | Tamu yang login ke akun email lain tidak diberi peringatan | Data tamu hilang dari tampilan tanpa pemberitahuan | Dialog peringatan + opsi salin transaksi tamu ke akun tujuan | 8 |
| B06 | `profile_sheet.dart` | Teks “data hanya tersimpan di device ini” | Tidak akurat: data tamu tersimpan di Firestore di bawah UID anonymous | Teks diperbaiki | 8 |
| B07 | `profile_sheet.dart` | Logout tamu tanpa peringatan | Akun anonymous tidak bisa dimasuki lagi setelah logout → data tamu tidak dapat diakses | Konfirmasi khusus tamu | 8 |
| B08 | `profile_sheet.dart` | `Navigator.pop(context)` lalu `context.read<AuthProvider>()` pada context yang sudah dilepas | Potensi error “deactivated widget's ancestor” | Aksi logout dipanggil lewat ViewModel, bukan context UI | 8 |
| B09 | `auth_provider.dart` | `invalid-credential` dipetakan ke “Password salah.” | Menyesatkan: dengan Email Enumeration Protection kode ini berarti email ATAU password salah | “Email atau password salah.” | 3 |
| B10 | `login_screen_custom.dart` `_continueAsGuest` | Error `continueAsGuest` disimpan di provider tapi tidak pernah ditampilkan | Gagal diam-diam | Snackbar error | 3 |
| B11 | `add_transaction_sheet.dart` `_submit` | Error simpan/update ditelan; sheet selalu ditutup | User mengira data tersimpan padahal gagal | Sheet hanya ditutup jika sukses; snackbar sukses/gagal | 5 |
| B12 | `home_screen.dart` | `errorMessage` dari stream tidak pernah ditampilkan | Error izin/jaringan tampil sebagai “Belum ada transaksi” | Error state terpisah dari empty state | 5 |
| B13 | `transaction_provider.dart` | UUID dibuat tapi dibuang (Firestore `add()` membuat id sendiri) | Dependency `uuid` tidak berguna, membingungkan | Pakai document ID Firestore langsung | 4 |
| B14 | `transaction_provider.dart` `updateUser` | Saat UID berganti, daftar transaksi lama tidak dikosongkan | Data akun sebelumnya masih di memori | Data dikosongkan saat UID berubah | 4 |
| B15 | `summary_chart.dart` `_topCategories` | Kategori asli bernama “Lainnya” bisa masuk top 3, lalu sisa kategori DITAMBAH entri “Lainnya” kedua | Legend menampilkan dua “Lainnya” | Sisa digabung ke entri “Lainnya” yang sudah ada | 6 |
| B16 | `rupiah_input_formatter.dart` | Backspace tepat setelah titik pemisah: titik dihapus, digit sama, lalu titik dipasang lagi | Tombol hapus terasa “macet” | Simpan digit mentah, titik hanya tampilan (`VisualTransformation`) | 5 |
| B17 | `receipt_scanner_service.dart` | API key Gemini ditanam di aplikasi (`--dart-define`) | Bisa diekstrak dari APK | Firebase AI Logic + App Check | 7 |
| B18 | `receipt_scanner_service.dart` prompt | Tanggal tak terbaca → model diminta “perkiraan hari ini” | Model tidak tahu tanggal hari ini → bisa mengarang tahun | Model mengembalikan kosong; aplikasi memakai tanggal hari ini + pemberitahuan | 7 |
| B19 | `receipt_scanner_service.dart` `_parseResponse` | Nominal string “75.000” dibersihkan dengan `[^0-9.]` → 75.0 | Nominal salah 1000× | Schema memaksa angka; parser string mengenali format Indonesia | 7 |
| B20 | `receipt_scanner_service.dart` | Kategori AI tidak dicocokkan ke daftar | Kategori bebas (salah ketik/kapital) tersimpan | Pencocokan tanpa beda huruf besar-kecil; tidak cocok → “Lainnya” | 7 |
| B21 | `receipt_scanner_service.dart` | Deteksi bukan-struk hanya `judul == 'Bukan struk belanja'` persis | Variasi kapital/spasi lolos | Perbandingan dinormalisasi + nominal 0 | 7 |
| B22 | `add_transaction_sheet.dart` `_pickDate` | `firstDate = 2000`; tanggal transaksi/scan sebelum 2000 → assertion `showDatePicker` | Crash di kasus tepi | Rentang tanggal divalidasi | 5 & 7 |
| B23 | `home_screen.dart` `_BalanceCard` | Saldo 30sp tanpa batas baris | Nominal 12 digit bisa terpotong/overflow di layar sempit | Teks menyusut otomatis | 5 |
| B24 | `test/widget_test.dart` | Template counter Flutter, tidak menguji fitur | Tidak ada bukti pengujian | Unit test logika bisnis | 1 & 10 |
| B25 | `transaction_model.dart` | Nominal `double` | Penjumlahan pecahan berpotensi galat; Rupiah praktis selalu bulat | `Long` (Rupiah bulat), tetap kompatibel membaca data `double` lama | 4 |

---

## 5. Konstanta penting & asal-usulnya

| Konstanta | Nilai | Asal |
|---|---|---|
| Nominal maksimum | 999.999.999.999 | `_maxAmount` di `add_transaction_sheet.dart` dan `amount <= 999999999999` di `firestore.rules` |
| Digit maksimum input | 12 | Jumlah digit 999999999999; `RupiahInputFormatter(maxDigits: 12)` |
| Alasan batas di Flutter | 2^53 = 9.007.199.254.740.992 | Batas bilangan bulat presisi pada `double` (komentar di Flutter). Kotlin memakai `Long` (maks 9.223.372.036.854.775.807), tetapi batas 12 digit dipertahankan agar sama dengan rules |
| Password minimum | 6 karakter | `_validatePassword` + batas bawaan Firebase Auth (`weak-password`) |
| Kategori top grafik | 3 + “Lainnya” | `_explicitCategoryLimit = 3` |
| Tinggi area grafik | 210 | `_pageHeight` (logical pixel Flutter ≈ dp) |
| Judul scan | potong item 24 karakter, maks 2 item, judul maks 60 karakter | `_buildTitle` (`_shorten(rawItem, 24)`, `maxItemsShown = 2`, `maxTitleLength = 60`) |
| Foto scan | kualitas 85, lebar maks 2000 px | `pickImage(imageQuality: 85, maxWidth: 2000)` |
| Temperatur Gemini | 0,1 | `GenerationConfig(temperature: 0.1)` |
| Model Gemini | `gemini-3.5-flash-lite` | Hardcode Flutter; per 6 Des 2026 masih tercantum sebagai model unggulan Firebase AI Logic (diverifikasi ulang di Tahap 7) |
| Rentang date picker | 1 Jan 2000 … hari ini + 365 hari | `_pickDate` |

---

## 6. Keputusan desain Android native

1. **Tanpa Navigation Compose.** Aplikasi hanya punya dua layar penuh (Login, Dashboard);
   sisanya bottom sheet & dialog. Navigasi ditentukan oleh `AuthState` (persis konsep
   `_AuthGate`), ditambah satu status “buka login dari profil” dengan tombol kembali.
   Lebih sedikit dependency, lebih mudah dipahami.
2. **Tanpa Hilt/Koin.** Dependency disediakan manual lewat satu `AppContainer`
   di kelas `Application` — cukup untuk 3 repository.
3. **Nominal `Long`.** Firestore menerima `number` (integer maupun double). Data lama
   ber-tipe double tetap terbaca (dibulatkan), dan aplikasi Flutter lama tetap bisa
   membaca integer (`(map['amount'] as num?)?.toDouble()`).
4. **Format Rupiah `Rp150.000`** (tanpa spasi) mengikuti prompt proyek dan kaidah
   penulisan Indonesia. Flutter lama menulis `Rp 150.000` (dengan spasi). Formatter
   dibuat manual (bukan `NumberFormat.getCurrencyInstance`) agar hasilnya sama di
   semua versi Android dan bisa diuji.
5. **Aset maskot.** `Cat-Counting-Money-Sticker.jpg` ternyata TIDAK dipakai di kode
   Flutter (tidak ada `Image.asset` dan `pubspec.yaml` tidak punya bagian `assets`).
   Karena tidak ada lokasi asli, aset dipakai di tempat yang wajar: empty state riwayat
   transaksi (Tahap 5). Gambar sudah dipotong & latar putihnya dibuat transparan.
6. **App Check.** Firebase menegakkan App Check untuk Firebase AI Logic di semua
   project sejak 2 November 2026, sehingga App Check bukan opsional untuk fitur scan.

---

## 7. Struktur project Kotlin

```text
app/src/main/java/com/example/moneytracker/
├── MainActivity.kt                    # jendela + tema saja
├── MoneyTrackerApplication.kt         # (T2) AppContainer, (T7) App Check
├── data/
│   ├── local/SessionPreferences.kt    # (T3) flag pemakaian pertama
│   ├── model/                         # (T4) Transaction, TransactionType, ScannedReceipt
│   ├── remote/TransactionMapper.kt    # (T4) Firestore <-> model
│   └── repository/                    # (T3) AuthRepository, (T4) TransactionRepository,
│                                      # (T7) ReceiptScannerRepository
├── domain/                            # logika murni, bisa unit test tanpa Firebase
│   ├── AuthValidator.kt               # (T3)
│   ├── TransactionCalculator.kt       # (T5)
│   ├── TransactionGrouping.kt         # (T5)
│   ├── CategoryBreakdown.kt           # (T6)
│   ├── ReceiptParser.kt               # (T7)
│   └── ReceiptTitleBuilder.kt         # (T7)
├── viewmodel/                         # AuthViewModel, TransactionViewModel,
│                                      # TransactionFormViewModel, ReceiptScannerViewModel
├── ui/
│   ├── MoneyTrackerApp.kt             # (T3) root + gerbang autentikasi
│   ├── auth/  home/  transaction/  scanner/  profile/  components/
│   ├── foundation/ThemeCheckScreen.kt # (T1) SEMENTARA, dihapus di T3
│   └── theme/                         # (T1) Color, Type, Shape, Theme
└── utils/                             # CurrencyFormatter, RupiahVisualTransformation,
                                       # DateFormatter, TransactionCategories,
                                       # FirebaseErrorMapper, ImageCompressor
```

---

## 8. Dependency

Versi diverifikasi 6 Des 2026 dari: halaman rilis Firebase Android, halaman setup
Firebase Android, catatan rilis AGP 9.3, tabel versi AndroidX, pemetaan Compose BOM.

| Dependency | Versi | Tahap | Keterangan |
|---|---|---|---|
| AGP | 9.3.3 | ada | Bawaan project; butuh Gradle ≥ 9.5.0 & JDK ≥ 17, API maks 37 |
| Gradle wrapper | 9.5.0 | ada | Memenuhi minimum AGP 9.3 |
| Kotlin (bawaan AGP 9) | 2.2.10 | ada | Built-in Kotlin, tanpa plugin `kotlin-android` |
| Compose BOM | 2026.02.01 | ada | Dipertahankan. BOM terbaru (2026.11.01) mensyaratkan compileSdk 37.1 |
| activity-compose | 1.13.0 | ada | Activity Result API ada di sini |
| lifecycle-runtime-ktx | 2.11.0 | ada | Stable terbaru lifecycle |
| compose foundation | dari BOM | 1 | Pager, LazyColumn, Canvas |
| material-icons-extended | dari BOM (1.7.8) | 1 | Library ikon dibekukan di 1.7.8 tapi tetap di BOM |
| lifecycle-viewmodel-compose | 2.11.0 | 1 | `viewModel()` |
| lifecycle-runtime-compose | 2.11.0 | 1 | `collectAsStateWithLifecycle()` |
| Google Services plugin | 4.6.0 | 2 | Versi terbaru di dokumentasi setup Firebase |
| Firebase BoM | 35.2.0 | 2 | minSdk library Firebase = 24 (project 26 ✓) |
| firebase-auth | 25.0.0 (BoM) | 2 | |
| firebase-firestore | 27.2.0 (BoM) | 2 | |
| kotlinx-coroutines-play-services | 1.11.0 | 2 | `Task.await()` |
| firebase-ai | 18.2.0 (BoM) | 7 | Firebase AI Logic |
| firebase-appcheck-playintegrity | 20.1.0 (BoM) | 7 | Provider release |
| firebase-appcheck-debug | 20.1.0 (BoM) | 7 | Provider debug (debugImplementation) |
| androidx.exifinterface | 1.4.2 | 7 | Orientasi foto di Android 8.0–8.1 |
| JSON parser | ditentukan di Tahap 7 | 7 | Kandidat kotlinx-serialization-json (tanpa plugin) |
| kotlinx-coroutines-test | ditentukan di Tahap 10 | 10 | Unit test ViewModel |

---

## 9. Pemeriksaan konfigurasi Android Studio

| Item | Nilai di project | Status |
|---|---|---|
| namespace / applicationId | `com.example.moneytracker` | Dipertahankan. Berbeda dari Flutter (`com.example.money_tracker`) → wajib daftar app Android baru di project Firebase yang sama |
| minSdk | 26 | ✓ ≥ 24 (Firebase BoM 35). Bonus: `java.time` tersedia tanpa desugaring |
| compileSdk / targetSdk | 37 / 37 | ✓ AGP 9.3 mendukung API 37 |
| AGP / Gradle | 9.3.3 / 9.5.0 | ✓ |
| JDK Gradle daemon | toolchain 25 (foojay) | ✓ ≥ 17 |
| Java target | 11 | ✓ dipertahankan |
| Kotlin | built-in 2.2.10, plugin compose 2.2.10 | ✓ versi sama |
| Configuration cache | aktif | Dipertahankan; dicek ulang setelah plugin google-services dipasang (T2) |
| Release optimization (R8) | nonaktif | Dipertahankan. Akibatnya APK release lebih besar (ikon extended ikut semua) |
| Tema template | dynamic color + ikut mode gelap | ✗ diperbaiki di Tahap 1 |
| Edge-to-edge template | gaya otomatis | ✗ ikon status bar hilang di mode gelap; diperbaiki di Tahap 1 |
| INTERNET permission | belum ada | Akan digabung otomatis dari manifest Firebase; tetap ditulis eksplisit di Tahap 2 |
| `google-services.json` di `.gitignore` | belum | Diputuskan di Tahap 2 |

---

## 10. Hal yang belum terverifikasi

- Build belum diuji oleh Claude: lingkungan Claude tidak dapat mengakses Google Maven,
  sehingga hasil Gradle Sync/build harus dari Android Studio pengguna.
- Ketersediaan model `gemini-3.5-flash-lite` dan perilaku App Check akan diverifikasi
  ulang saat Tahap 7 dengan foto struk sungguhan.
- App Check Play Integrity untuk build release memerlukan aplikasi yang dikenali Google
  Play. Application ID berawalan `com.example` umumnya ditolak Play Console, sehingga
  pengujian scan kemungkinan besar memakai debug provider. Dibahas rinci di Tahap 7.
