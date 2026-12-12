# Arsitektur Money Tracker (peta verifikasi)

**Tingkat kepastian:** arsitektur berikut direkonstruksi dari source referensi Tahap 8, patch UI Tahap 9, dan uraian project. Ini **bukan** hasil inspeksi penuh tag `tahap-9`. Cocokkan nama kelas/paket terhadap code asli sebelum menjadikan diagram sebagai dokumentasi final.

## Lapisan dan ketergantungan

```mermaid
flowchart TB
  A[MainActivity / MoneyTrackerApplication] --> B[MoneyTrackerApp / UI Compose]
  B --> C[AuthViewModel / TransactionViewModel / ReceiptScanViewModel]
  C --> D[Domain: validasi, ringkasan, pemulihan]
  C --> E[Repositories: Auth, Transaction, Scanner, GuestTransfer]
  D --> E
  E --> F[Firebase Authentication]
  E --> G[Cloud Firestore]
  E --> H[Firebase AI Logic / Gemini]
  E --> I[Local: pending.bin terenkripsi / Android Keystore]
  B --> J[Theme: Roboto, warna Money Tracker, grafik]
```

**Pembagian tanggung jawab yang diharapkan:** Composable menampilkan state dan mengirim event, ViewModel mengelola state berdasarkan sesi/lifecycle, Domain memvalidasi keputusan bisnis, Repository melakukan operasi Firebase/I-O, local storage melakukan enkripsi/persistensi. Jangan memindahkan logic bisnis hanya demi merapikan arsitektur.

## Alur autentikasi & isolasi sesi

```mermaid
sequenceDiagram
  participant UI
  participant VM as AuthViewModel
  participant Auth as AuthRepository/Firebase Auth
  participant Tx as TransactionViewModel
  UI->>VM: login / logout / switch akun
  VM->>Auth: operasikan kredensial atau sign-out
  Auth-->>VM: sesi baru (UID)
  VM-->>UI: AuthState untuk sesi baru
  UI->>Tx: SessionKey terbaru
  Tx-->>UI: data hanya jika SessionKey sama
```

Yang perlu diuji: callback autentikasi lama, operasi listener yang belum selesai, dan scan yang sedang berjalan **tidak boleh** mengganti UI pengguna yang baru. Logout tidak otomatis memanggil anonymous login tanpa aksi pengguna.

## Alur transaksi

UI → `TransactionViewModel` → `TransactionRepository` → `TransactionMapper` / `TransactionValidator` (domain/data sesuai proyek) → `users/{uid}/transactions/{transactionId}`. ID dokumen stabil penting untuk operasi retry dan edit. `Source.SERVER`, *pending writes*, dan status lokal harus dibedakan; status cache bukan pengakuan penulisan server.

## Scan struk

```mermaid
flowchart LR
  A[Kamera/Galeri] --> B[ReceiptImageLoader: decode/resize/rotasi]
  B --> C[ReceiptScannerRepository]
  C --> D[Firebase AI Logic / Gemini]
  D --> E[ReceiptParser & validasi]
  E --> F[ReceiptScanViewModel: state per sesi]
  F --> G[Form transaksi: periksa/ubah]
  G -->|Simpan secara eksplisit| H[TransactionRepository]
```

Foto struk diproses oleh layanan AI setelah pengguna memilih sumber; pemberitahuan privasi harus terlihat sebelum itu. Penghapusan gambar sementara kamera harus ditautkan ke file yang benar supaya pembatalan scan lama tidak menghapus foto scan baru.

## Alur transfer tamu Tahap 8

```mermaid
flowchart TD
  A[Akun Tamu UID asal] --> B[Tunggu pending writes + baca Source.SERVER]
  B --> C[Snapshot transaksi]
  C --> D[AES-256-GCM via Android Keystore]
  D --> E[noBackupFilesDir/guest_transfer/pending.bin]
  E --> F[Login ke UID tujuan + verifikasi kepemilikan]
  F --> G[Checkpoint attemptedIds BEFORE write]
  G --> H[Firestore transaction create-if-absent]
  H --> I[Checkpoint confirmedIds / conflictIds]
  I --> J{Seluruh hasil pasti?}
  J -->|Ya| K[Selesai + pembersihan lokal terverifikasi]
  J -->|Tidak| L[REVIEW_REQUIRED: jangan kirim ulang otomatis]
```

`GuestWriteBatchCoordinator` dan `GuestSafeWriteCoordinator` adalah bagian berbeda dari koordinasi batch/penulisan. Pada implementasi referensi, dokumen yang sudah ada **tidak ditimpa**, dan `attemptedIds - confirmedIds - conflictIds` dianggap belum pasti. Tanpa bukti server/jurnal, status tersebut tidak dapat diselesaikan aman hanya dengan retry otomatis.

## Daftar kelas utama untuk audit tambahan

`MainActivity`, `MoneyTrackerApplication`, `AppContainer`, `MoneyTrackerApp`, `AuthViewModel`, `TransactionViewModel`, `ReceiptScanViewModel`, `AuthRepository`, `TransactionRepository`, `GuestTransferRepository`, `GuestTransferManager`, `GuestSafeWriteCoordinator`, `GuestWriteBatchCoordinator`, `GuestTransferStore`, `GuestTransferRecord`, `SessionKey`, `ReceiptParser`, `ReceiptImageLoader`, `ReceiptScannerRepository`, `TransactionMapper`, `TransactionValidator`.

Kecuali potongan file yang terdaftar pada `INVENTARIS_REFERENSI_DIAUDIT.csv`, **keberadaan dan isi file tag 9 belum diaudit ulang**. Paket Tahap 10 terdahulu berawal sebagai dokumentasi saja. **FinalComplete/FinalFix sudah berisi perubahan kandidat Kotlin khusus scan**, sebagaimana dicatat di `docs/migrasi/TAHAP_10_FINALFIX.md`; integrasinya dengan source tag9 masih harus diverifikasi.

Pada FinalFix, `HomeScreen` mencatat asal `TakePicture`/Photo Picker ke `SavedStateHandle` melalui `ReceiptScanViewModel.begin*Launch()`, lalu callback memakai `complete*Launch()` tanpa mengambil sesi Compose saat callback. `ReceiptScanViewModel` mengamati `AuthRepository.session` secara langsung (termasuk null) dan membaca nilai terbaru secara sinkron ketika mengizinkan scan. File kamera sementara ditandai sedang digunakan oleh `CameraFileLeaseRegistry` sampai proses selesai. Sesudahnya, kegagalan delete tidak lagi menyebabkan file terus dianggap aktif; stale cleanup aman dapat mengulang sesudah masa tunggu.
