# Changelog — Money Tracker (ringkasan tahap migrasi)

Catatan ini bersumber dari riwayat tugas dan patch yang tersedia. **Tidak ada tanggal rilis, nomor commit, tag terverifikasi, maupun versi APK yang diciptakan di sini.** Untuk data Git dan riwayat build asli, gunakan catatan pemilik project.

## Tahap 10 — FinalFix (kandidat perbaikan kamera, 13 Desember 2026)

- Memperbaiki bug `BitmapFactory` bounds-only yang menyebabkan JPEG valid dianggap tidak terbaca.
- Mengikat callback kamera/galeri pada `SessionKey` saat launch; menolak callback lama setelah logout/rotasi/pergantian sesi. VM berlangganan langsung `AuthRepository.session`.
- Memisahkan status pemakaian file kamera dari sukses/gagal delete agar cleanup lama dapat dicoba ulang.
- Menambahkan tes Kotlin/JVM dan Android instrumentation; memperbarui setup 16 test lama ReceiptScanViewModel agar sesi aktif eksplisit tanpa melemahkan assertion (hanya harness Kotlin CLI stub yang telah dijalankan; Android/Gradle belum).
- Security Rules, Firestore, Gemini, Gradle, Keystore, worm, dan fitur lain tidak diubah.
- Baseline tag9 belum tersedia langsung, sehingga **belum ada jaminan integrasi atau kesiapan rilis**.

## Tahap 10 — Final testing, security & documentation (paket awal)

- Menyiapkan README dan dokumentasi arsitektur, pengujian, keamanan, rilis, audit, dan laporan migrasi.
- Menyiapkan matriks pengujian manual dengan seluruh status **Belum diuji**.
- Melakukan pemeriksaan integritas **empat** ZIP referensi yang tersedia dan audit pola statis terbatas terhadap file Kotlin patch.
- **Tidak mengubah** Kotlin/Compose/Gradle/Rules, tidak membuat credential/signing, dan tidak membuat klaim kelulusan uji Android/Firebase/HP.
- Status: **dokumen siap ditinjau; rilis belum dinyatakan siap**.

## Tahap 9 — Finalisasi UI/UX (berdasarkan patch tersedia)

- Penyesuaian dialog autentikasi/profil dan responsivitas tombol, serta usulan/transformasi perubahan UI: login, form, scan privasi, grafik, dialog hapus.
- Arsip `MoneyTracker_Tahap9_FinalComplete.zip` yang tersedia berisi **3 Kotlin, dokumentasi, dan alat penerapan**, bukan baseline source tag9 utuh.
- Pemilik melaporkan build/lint/unit test berhasil di Android Studio; **tidak ada log asli yang tersedia di audit ini**.

## Tahap 8 — Profil dan transfer transaksi tamu

- Snapshot terenkripsi menggunakan Android Keystore/AES-GCM, penyimpanan noBackup dan atomic replacement.
- Perbaikan identitas tujuan, penanganan file sementara, Keystore, progress server, `attemptedIds`/`confirmedIds`/`conflictIds`, penulisan Firestore conditional.
- Kondisi `REVIEW_REQUIRED` yang tidak pasti dipertahankan aman tanpa auto-replay.

## Tahap 7 — Scan struk AI

- Firebase AI Logic/Gemini, kamera/galeri, parser, validasi dan prefill form transaksi; hasil scan perlu dikonfirmasi pengguna.

## Tahap 6 — Grafik & transisi

- Dua donut chart, kategori utama + Lainnya, dan worm page indicator yang berubah titik–memanjang–titik.

## Tahap 5 — Dashboard & form transaksi

- Ringkasan, daftar transaksi dan komponen input/edit transaksi dengan identitas visual Money Tracker.

## Tahap 4 — Firestore CRUD

- Model/mapping, validasi, repository dan pengelolaan transaksi menurut UID.

## Tahap 3 — Authentication

- Email/password, Google Sign-In, anonymous, sesi dan opsi pemulihan akun.

## Tahap 2 — Firebase

- Integrasi layanan Auth/Firestore dan konfigurasi project yang bergantung pada lingkungan pemilik.

## Tahap 1 — Fondasi

- Struktur Android native Kotlin/Compose, tema, navigasi awal.

**Catatan validasi:** setiap deskripsi di atas adalah lingkup pekerjaan menurut materi yang tersedia; bukan bukti setiap fitur lulus pengujian akhir.
