# Money Tracker

Money Tracker adalah aplikasi pencatatan keuangan pribadi berbasis Android yang membantu pengguna mengelola pemasukan, pengeluaran, dan anggaran bulanan. Aplikasi ini dikembangkan menggunakan Kotlin dan Jetpack Compose dengan tampilan yang sederhana agar mudah digunakan dalam aktivitas sehari-hari.

Selain pencatatan transaksi secara manual, Money Tracker menyediakan fitur scan struk berbantuan AI untuk mempermudah pencatatan pengeluaran tanpa harus memasukkan seluruh informasi secara manual.

## Fitur Aplikasi

### Autentikasi dan Pengelolaan Akun

- Login menggunakan email dan password.
- Login menggunakan akun Google.
- Registrasi dengan konfirmasi password.
- Pemulihan password.
- Penggunaan aplikasi sebagai akun tamu.
- Pemindahan transaksi dari akun tamu ke akun terdaftar.
- Pemeriksaan pemulihan transaksi.

### Pencatatan Transaksi

- Menambahkan transaksi pemasukan dan pengeluaran.
- Mengubah dan menghapus transaksi.
- Menentukan kategori, tanggal, dan catatan transaksi.
- Membuat kategori sesuai kebutuhan pengguna.
- Mengelompokkan transaksi dengan kategori yang sama.
- Mencari transaksi berdasarkan kategori.
- Menampilkan transaksi berdasarkan tanggal tertentu.

### Dashboard dan Ringkasan Keuangan

- Menampilkan total saldo, pemasukan, dan pengeluaran.
- Menghitung perubahan saldo secara otomatis.
- Menampilkan saldo negatif ketika pengeluaran melebihi pemasukan.
- Menampilkan grafik penggunaan pemasukan.
- Menampilkan grafik pengeluaran berdasarkan kategori.
- Menampilkan riwayat transaksi berdasarkan bulan.

### Scan Struk

Fitur scan struk menggunakan Gemini melalui Firebase AI Logic untuk membantu membaca informasi pada struk belanja.

Pengguna dapat mengambil foto secara langsung melalui kamera atau memilih gambar dari galeri. Hasil pembacaan digunakan untuk mengisi informasi transaksi, seperti:

- Judul transaksi.
- Nominal pengeluaran.
- Kategori transaksi.
- Tanggal transaksi.
- Rincian pembelian.

Pengguna dapat memeriksa dan mengubah hasil pembacaan sebelum menyimpan transaksi.

Aplikasi juga dilengkapi dengan pendeteksian struk duplikat untuk mengurangi risiko pencatatan transaksi yang sama secara berulang.

### Anggaran Bulanan

Pengguna dapat menentukan batas pengeluaran berdasarkan bulan dan tahun yang dipilih.

Aplikasi menampilkan jumlah pengeluaran, persentase penggunaan anggaran, dan sisa anggaran. Indikator warna akan berubah ketika pengeluaran mendekati atau melebihi batas yang telah ditentukan.

Anggaran disimpan secara lokal pada perangkat dan dipisahkan berdasarkan akun pengguna.

### Ekspor Laporan Keuangan

Riwayat transaksi dapat disimpan dalam dua format:

- PDF (.pdf)
- Microsoft Excel (.xlsx)

Pengguna dapat memilih laporan berdasarkan bulan tertentu atau seluruh transaksi.

Laporan memuat informasi tanggal, judul transaksi, kategori, jenis transaksi, nominal, dan ringkasan keuangan.

### Penggunaan Tanpa Internet

Money Tracker mendukung pencatatan transaksi manual tanpa koneksi internet.

Perubahan transaksi dapat disimpan secara lokal dan disinkronkan kembali ketika koneksi internet tersedia. Aplikasi akan memberikan pemberitahuan apabila terdapat perubahan yang masih menunggu penyimpanan secara online.

Koneksi internet tetap diperlukan untuk fitur scan struk menggunakan AI.

## Teknologi yang Digunakan

| Teknologi | Kegunaan |
| --- | --- |
| Kotlin | Bahasa pemrograman utama |
| Jetpack Compose | Pengembangan antarmuka aplikasi |
| Material 3 | Komponen dan desain antarmuka |
| MVVM | Arsitektur aplikasi |
| ViewModel | Pengelolaan state aplikasi |
| StateFlow | Pengelolaan perubahan data |
| Kotlin Coroutines | Pemrosesan asynchronous |
| Firebase Authentication | Autentikasi pengguna |
| Cloud Firestore | Penyimpanan data transaksi |
| Firebase AI Logic | Integrasi pemindaian struk |
| Gemini | Pemrosesan informasi pada gambar struk |
| Firebase App Check | Perlindungan akses layanan Firebase |
| Android Keystore | Perlindungan kunci enkripsi |

## Arsitektur Aplikasi

Money Tracker menggunakan arsitektur Model-View-ViewModel (MVVM) untuk memisahkan antarmuka, logika bisnis, dan pengelolaan data.

```text
Jetpack Compose (UI)
        |
        v
    ViewModel
        |
        v
Repository / Domain
        |
        v
Firebase / Local Storage
```

Pemisahan tersebut bertujuan untuk mempermudah pengembangan, pengujian, dan pemeliharaan aplikasi.

## Struktur Project

```text
MoneyTracker/
├── app/
│   └── src/
│       ├── main/
│       │   └── java/com/example/moneytracker/
│       │       ├── data/
│       │       │   ├── model/
│       │       │   ├── local/
│       │       │   ├── remote/
│       │       │   └── repository/
│       │       ├── domain/
│       │       ├── ui/
│       │       └── viewmodel/
│       ├── debug/
│       ├── release/
│       ├── test/
│       └── androidTest/
├── docs/
├── gradle/
├── firestore.rules
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

## Cara Menjalankan Project

### Persyaratan

- Android Studio.
- Java Development Kit (JDK) yang sesuai dengan konfigurasi project.
- Android SDK.
- Perangkat Android atau emulator.
- Project Firebase.

### Instalasi

1. Clone repository ini.
2. Buka folder project menggunakan Android Studio.
3. Tunggu proses Gradle Sync selesai.
4. Hubungkan project dengan Firebase.
5. Tambahkan file `google-services.json` pada folder `app`.
6. Aktifkan Firebase Authentication dan Cloud Firestore.
7. Konfigurasikan Firebase AI Logic dan App Check.
8. Hubungkan perangkat Android atau jalankan emulator.
9. Tekan tombol Run pada Android Studio.

## Konfigurasi Firebase

Layanan Firebase yang digunakan pada aplikasi ini meliputi:

- Firebase Authentication.
- Cloud Firestore.
- Firebase AI Logic.
- Firebase App Check.

Pastikan metode autentikasi Email/Password, Google, dan Anonymous telah diaktifkan sesuai kebutuhan aplikasi.

Firestore Security Rules tersedia pada file `firestore.rules`. Aturan tersebut perlu diperiksa dan diterapkan pada project Firebase yang digunakan.

Konfigurasi Firebase, token debug, dan kredensial pribadi harus dikelola dengan aman.

## Build dan Pengujian

Jalankan perintah berikut melalui terminal pada folder utama project.

### Build aplikasi

```powershell
.\gradlew.bat assembleDebug
```

### Unit testing

```powershell
.\gradlew.bat testDebugUnitTest
```

### Pemeriksaan kode

```powershell
.\gradlew.bat lintDebug
```

### Instrumentation testing

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Instrumentation testing memerlukan perangkat Android atau emulator yang terhubung.

## Keamanan dan Privasi

Money Tracker menggunakan Firebase Authentication untuk mengelola identitas pengguna dan Firestore Security Rules untuk membatasi akses data transaksi berdasarkan akun.

Pada fitur scan struk, gambar diproses menggunakan layanan AI secara online. Pengguna disarankan untuk tidak menggunakan gambar yang memuat informasi pribadi atau informasi sensitif.

Hasil pembacaan AI perlu diperiksa kembali sebelum transaksi disimpan karena ketepatan pembacaan dapat dipengaruhi oleh kualitas gambar.

## Pengembangan Aplikasi

Money Tracker awalnya dikembangkan menggunakan Flutter, kemudian dimigrasikan menjadi aplikasi Android native menggunakan Kotlin dan Jetpack Compose.

Migrasi dilakukan dengan mempertahankan konsep aplikasi, struktur penyimpanan data, dan identitas visual, disertai pengembangan fitur serta penyempurnaan antarmuka.

Beberapa pengembangan yang dilakukan meliputi:

- Penyempurnaan autentikasi dan pengelolaan akun.
- Perbaikan pemindahan transaksi akun tamu.
- Pengembangan pemindaian struk berbantuan AI.
- Pencegahan transaksi struk duplikat.
- Penyempurnaan grafik keuangan.
- Penambahan kategori kustom.
- Pencarian dan filter transaksi.
- Penambahan anggaran bulanan.
- Ekspor laporan PDF dan Excel.
- Penyempurnaan UI dan UX.

## Status Project

Project berada pada tahap finalisasi pengembangan dan pengujian.

Pengujian integrasi Firebase, keamanan data, kompatibilitas perangkat, dan konfigurasi release tetap diperlukan sebelum aplikasi didistribusikan secara resmi.

Dokumentasi pengembangan dan pengujian tersedia pada folder `docs/`.

---

Money Tracker — Catat keuangan, pahami pengeluaran, dan kelola anggaran dengan lebih mudah.
