# Keamanan Money Tracker — ruang lingkup dan kontrol

**Status:** dokumentasi kontrol dan prioritas audit, **bukan sertifikat keamanan**. Pemeriksaan yang dijalankan hanya mencakup file dalam patch Tahap 8/9 yang tersedia di lingkungan ini. Jangan menyimpulkan ketiadaan kerentanan pada semua source tag 9 atau konfigurasi production.

## Batas kepercayaan

1. **Firebase Authentication** membuktikan UID; identitas akun tidak boleh diikat dari nama tampilan atau email belum terverifikasi ketika memulihkan transfer.
2. **Firestore Security Rules** harus membatasi pembacaan/tulis/hapus ke `users/{uid}/transactions/{id}` oleh `request.auth.uid == uid`, dan memvalidasi field sebelum create/update. **Emulator Rules** diperlukan untuk membuktikan aturan, khususnya saat UID berbeda dan admin SDK bypass aturan.
3. **Firebase App Check** berfungsi sebagai attestation aplikasi; **tidak menggantikan** autentikasi atau Rules. Debug provider hanya pada debug source set dan Play Integrity pada release.
4. **Transfer tamu** menggunakan snapshot terenkripsi AES-256-GCM dalam `noBackupFilesDir`, kunci Android Keystore, *atomic replacement*, WAL/checkpoint, pembersihan dua file terverifikasi.
5. **Scan struk** mengirim konten gambar ke layanan AI setelah tindakan pengguna. Perlakukan gambar dan hasil parsing sebagai data sensitif; hapus cache milik proses yang benar. Jangan mencetak isi struk atau kredensial di Logcat.

## Pemeriksaan berdasarkan bukti yang tersedia

- `GuestTransferStore.kt` dari patch Tahap 8: jalur dekripsi memakai `existingKey()` (bukan membuat kunci baru); enkripsi AES-GCM dan penempatan *no-backup* tampak pada source. **Belum diuji di Keystore Android nyata**.
- `GuestSafeWriteCoordinator.kt` dari patch audit Tahap 8: `attemptedIds` dicatat sebelum penulisan; ID yang telah dicoba tidak otomatis dikirim ulang; konflik ID dilaporkan. Ini mencegah overwrite/revival otomatis dalam alur yang diperiksa, **belum membuktikan integrasi Firebase**.
- `GuestTransferRepository.kt` dari patch Tahap 8: menunggu `waitForPendingWrites()` dan memakai `Source.SERVER`, tidak menerima fallback cache sebagai migrasi lengkap. **Belum diuji offline di perangkat**.
- `AppCheckSetup.kt` debug/release dan `file_paths.xml` terlihat pada source referensi tekstual yang direkonstruksi; debug menggunakan `DebugAppCheckProviderFactory`, release menggunakan `PlayIntegrityAppCheckProviderFactory`, dan `file_paths.xml` membatasi `<cache-path name="scan" path="scan/" />`. **Keberadaan finalnya di tag 9 belum diverifikasi**.
- Scanner referensi menamai model `gemini-3.5-flash-lite` dan menggunakan Firebase AI Logic; daftar model resmi perlu dicocokkan terhadap backend dan project Firebase **tanpa** mengganti otomatis.

## Matriks risiko keamanan utama

| Risiko | Tingkat | Situasi & tindakan |
|---|---|---|
| Pemulihan `REVIEW_REQUIRED` tidak memiliki resolusi selektif yang dapat dibuktikan | **High** (keterbatasan pemulihan) | ID attempted tak pasti tidak boleh di-replay; lakukan pemeriksaan server terhadap UID terikat, tampilkan tiap item untuk keputusan eksplisit, jangan otomatis hapus snapshot. Perubahan produk membutuhkan persetujuan. |
| Firestore Rules production / isolasi UID belum diuji dalam sesi ini | **High** (celah verifikasi, **bukan** bukti Rules rentan) | Jalankan emulator dengan UID A/B dan tanpa auth; uji create/update data invalid; jangan deploy ke production sebelum ada persetujuan. |
| Pemisahan provider App Check debug/release dan registrasi fingerprint belum diuji release sebenarnya | **High** (celah verifikasi) | Pastikan artifact release tanpa token debug, App Check Play Integrity sukses di environment rilis. |
| Penghapusan cache foto, race scan, dan permission pada perangkat belum diuji | **Medium** (celah verifikasi) | Uji cancel, scan berurutan dan pergantian sesi; uji FileProvider dan permission melalui instrumentation/manual. |
| Backup data & R8/release belum diverifikasi | **Medium** (celah verifikasi) | Audit manifest, `data_extraction_rules`, signing, shrinker serta izin sebelum distribusi. |

## Pemeriksaan source & konfigurasi sebelum release

- Cari `password`, `apiKey`, `secret`, `token`, `Bearer`, `Log.*`, `printStackTrace`, URL cleartext, lokasi cache, FileProvider, `exported`, `allowBackup`, `dataExtractionRules`, network security config.
- Bedakan **Firebase Web/client API key** (konfigurasi identifikasi proyek, bukan otomatis hak administrator) dari **service account private key**, API key privat penyedia AI, token App Check debug, password signing, dan akses istimewa yang benar-benar harus disimpan aman.
- Jangan menaruh `google-services.json`, keystore, konfigurasi signing, credential, token, atau laporan yang berisi data finansial pribadi dalam ZIP yang akan dibagikan.
- Periksa log capture dan **artifact release yang telah dipaketkan**, bukan hanya source. Uji pembacaan antar-UID dan cache offline lewat Emulator.
- Jangan mengubah Security Rules tanpa review risiko dan izin pemilik proyek.

## Prosedur pelaporan kerentanan

Laporkan secara privat kepada pemilik/maintainer project, dengan ringkasan risiko, file/baris (jika aman), langkah reproduksi menggunakan **akun uji**, dampak, dan usulan mitigasi. Jangan mengunggah tangkapan layar transaksi asli, token, atau data akun ke issue publik. Jika ditemukan potensi kebocoran nyata, hentikan distribusi sampai mitigasi diverifikasi.

## Rujukan resmi

- [App Check / Play Integrity](https://firebase.google.com/docs/app-check/android/play-integrity-provider)
- [App Check pada Firebase AI Logic](https://firebase.google.com/docs/ai-logic/app-check)
- [Pengujian Firestore Security Rules](https://firebase.google.com/docs/firestore/security/test-rules-emulator)
- [Firebase AI Logic — daftar model didukung](https://firebase.google.com/docs/ai-logic/models)


## FinalFix — isolasi sesi untuk foto struk

- `ReceiptScanViewModel` menerima `AuthRepository.session` (StateFlow) sebagai sumber yang lebih kuat dari callback komposisi, mencakup logout/null. `scan()` menolak request jika `SessionKey` tidak sama persis dengan sesi aktif.
- Data launch `TakePicture` dan Photo Picker disimpan di `SavedStateHandle` (UID, `sessionId`, URI kamera, dan nonce proses). Callback setelah rotasi memeriksa origin; callback setelah restart proses ditolak, termasuk bila UID/nomor sesi kebetulan sama.
- Penghapusan hanya menerima URI FileProvider kamera dari direktori canonical `cache/scan`; galeri tidak dihapus. Status aktif file selesai dilepas bahkan bila delete gagal, sehingga stale cleanup (umur >=7 hari) dapat mengulang penghapusan.
- **Belum teruji pada perangkat asli/AndroidJUnit4.** Sumber tag9 belum dapat diverifikasi; tidak ada perubahan Firebase atau Security Rules production.
