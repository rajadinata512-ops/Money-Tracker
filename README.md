# Money Tracker — Android Native Kotlin

Aplikasi pencatat pemasukan dan pengeluaran pribadi dengan Firebase Authentication, Cloud Firestore, grafik keuangan, pemindaian struk berbantuan Firebase AI Logic/Gemini, serta alur pemindahan transaksi akun tamu.

> **Status Tahap 10 FinalFix:** kandidat patch Kotlin camera/session + dokumentasi, **belum** lulus build asli/perangkat. Audit berbasis referensi terbatas — bukan pernyataan siap rilis. Dokumen ini disusun dari patch Tahap 8–10 yang tersedia serta referensi tekstual source Native/Flutter. **Source lengkap tag `tahap-9` tidak tersedia dalam lingkungan audit ini**. Laporan build Tahap 9 lulus berasal dari keterangan pemilik project dan **tidak dijalankan ulang di sini**. Jangan mengganti dokumen README proyek asli tanpa membandingkan isinya.

## Tujuan migrasi

Mengalihkan aplikasi Flutter/Dart ke Android native Kotlin + Jetpack Compose sambil menjaga struktur Firestore, fitur, dan identitas visual Money Tracker. Flutter lama dipakai **hanya sebagai referensi**, bukan runtime atau dependency Android native.

## Fitur utama yang dilaporkan tersedia

- Login email/password, Google Sign-In, mode anonim, pemulihan kata sandi, account linking.
- CRUD transaksi per UID dan ringkasan saldo/pemasukan/pengeluaran dalam Rupiah.
- Dashboard, daftar transaksi bulanan, dua donut chart, top tiga kategori + Lainnya, worm page indicator, maskot kucing.
- Kamera/galeri untuk scan struk; AI membantu mengisi form, **tidak langsung menyimpan transaksi**.
- Profil, logout, transfer transaksi tamu ke akun dengan checkpoint terenkripsi dan pemulihan terkontrol.

Status tiap fitur perlu dikonfirmasi melalui **pengujian perangkat dan integrasi** pada baseline tag `tahap-9`.

## Teknologi & arsitektur

Kotlin, Jetpack Compose/Material 3, MVVM, ViewModel/StateFlow, coroutines, Firebase Authentication, Cloud Firestore, Firebase AI Logic, Firebase App Check, Android Keystore, AES-256-GCM. Dependency dan versi aktual **wajib dibaca dari project tag `tahap-9`**, bukan ditebak dari referensi lama.

Alur umum: **Compose UI → ViewModel → Repository/Domain → Firebase/penyimpanan lokal**. Kunci sesi `SessionKey` mencegah tampilan state akun lama setelah perpindahan. Lihat `docs/ARCHITECTURE.md`.

## Struktur project yang perlu dicocokkan

```text
app/
  src/main/java/com/example/moneytracker/
    data/        # model, local, remote, repository
    domain/      # aturan bisnis dan transfer
    ui/          # layar Compose dan tema
    viewmodel/   # state dan event UI
  src/debug/     # provider App Check debug
  src/release/   # provider App Check Play Integrity
  src/test/      # unit tests
  src/androidTest/ # instrumentation tests
docs/
  migrasi/
```

Daftar di atas menggambarkan referensi kode yang diperiksa; **bukan inventaris terverifikasi penuh dari tag 9**.

## Persyaratan dan konfigurasi Firebase

1. Buka project Android Studio **versi tag `tahap-9`** yang telah digunakan pemilik project; cadangkan salinannya.
2. Gunakan Gradle wrapper, versi JDK, dan Android SDK **yang telah ditentukan project**. Jangan mengganti dependency agar sekadar cocok dengan referensi dokumentasi.
3. Siapkan konfigurasi Firebase untuk `com.example.moneytracker` melalui prosedur resmi project. `google-services.json` tidak disertakan dalam paket dokumentasi ini; jangan unggah ke saluran publik tanpa pertimbangan.
4. Aktifkan provider Auth yang dipakai project dan validasi Firestore Rules pada **Firebase Emulator** sebelum mempertimbangkan production.
5. Pastikan App Check debug/release benar-benar terpisah; jangan bagikan token debug.
6. Pastikan model Gemini yang dipilih memang tersedia untuk backend Firebase AI Logic yang dipakai, tanpa mengganti model tanpa kebutuhan.

## Menjalankan & menguji (Windows PowerShell)

Dari root project yang benar, setelah Firebase test environment siap:

```powershell
.\gradlew.bat testDebugUnitTest --rerun-tasks
.\gradlew.bat assembleDebug
.\gradlew.bat lintDebug
.\gradlew.bat connectedDebugAndroidTest
```

`connectedDebugAndroidTest` memerlukan perangkat/emulator tersambung. Perintah di atas **adalah panduan**, bukan hasil yang sudah diverifikasi pada audit ini.

Untuk kandidat release, periksa `docs/RELEASE_CHECKLIST.md` sebelum `assembleRelease` atau `bundleRelease`. Build unsigned **bukan** rilis siap distribusi.

## Batasan yang diketahui

- `REVIEW_REQUIRED`: ID transfer yang *attempted* tetapi belum terkonfirmasi **tidak direplay otomatis**. Ini melindungi transaksi yang sengaja dihapus, tetapi sebagian salinan dapat memerlukan peninjauan manual berbasis bukti server.
- Validasi integrasi Firebase, Rules, lifecycle, emulator, perangkat fisik Samsung SM-A805F, privasi, dan signing **masih terbuka**.
- Inventaris file serta perubahan lokal pada tag 9 belum dapat disamakan dengan arsip referensi Tahap 8 dan kit Tahap 9 sebelumnya.

Lihat `docs/migrasi/TAHAP_10_FINALISASI.md` dan `docs/TESTING.md` untuk temuan dan bukti.

## Kontribusi / perubahan project

Ikuti kebijakan kontribusi dan branching milik pemilik repository. Paket dokumentasi ini **tidak** melakukan Git checkout, commit, push, tag, merge, deploy Firebase, atau publikasi Play Store. Untuk isu keamanan, lihat `docs/SECURITY.md`.


### Catatan FinalFix scan struk

Perbaikan tambahan: validasi dimensi JPEG, pengikatan ActivityResult berdasarkan sesi asal (SavedStateHandle), dan pembersihan foto sementara yang dapat diulang setelah delete gagal. File sumber penuh tersedia di ZIP Tahap10 FinalFix; **kompatibilitas terhadap checkout tag9 harus diverifikasi** sebelum menimpa file. Uji instrumentasi Android untuk gambar valid/rusak/kosong/besar tersedia, tetapi belum dijalankan.
