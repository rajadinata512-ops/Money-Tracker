# Laporan akhir migrasi Flutter → Android Native Kotlin

**Ringkasan:** migrasi dirancang mempertahankan kemampuan Money Tracker sambil memakai Kotlin/Jetpack Compose. Ini **peta kesetaraan source dan rencana verifikasi**, bukan klaim benchmark atau rilis. Referensi Flutter tersedia sebagai teks file berpath; source tag 9 asli belum dapat diaudit penuh.

| Aspek | Flutter referensi | Native Kotlin yang dilaporkan / terlihat pada referensi | Status bukti dan tindak lanjut |
|---|---|---|---|
| Teknologi | Dart, Flutter | Kotlin, Jetpack Compose/Material 3 | Migrasi teknologi terdokumentasi; build tag 9 tidak dijalankan di sini |
| Arsitektur | Provider, services, model | MVVM, ViewModel, StateFlow, Repository/Domain | Pemetaan diketahui; audit lifecycle end-to-end belum |
| Autentikasi | Firebase Auth, anonymous, email | Firebase Auth, Google Sign-In, anonymous, linking | Alur perlu tes integrasi berganti UID |
| Database | Cloud Firestore | Cloud Firestore | Path `users/{uid}/transactions/{id}` dipertahankan menurut dokumentasi |
| Dashboard | Ringkasan dan daftar | Ringkasan saldo/pemasukan/pengeluaran, daftar bulanan | Perhitungan perlu diuji data batas |
| CRUD | Create/edit/delete via Flutter provider | TransactionRepository/Mapper/Validator & ViewModel | Validasi schema dan konflik writes belum teruji server |
| Grafik | Donut kategori | Dua donut, top 3 + Lainnya | Rendering dan TalkBack belum teruji perangkat |
| Animasi | Perpindahan grafik | Worm indicator titik–panjang–titik | Perlu pengujian visual pada font/ukuran berbeda |
| Scan struk | Gemini multimodal dan prefill form | Firebase AI Logic + Gemini, ReceiptParser | Model resmi diverifikasi secara dokumenter; respons API belum diuji |
| Profil | Sheet profil dan logout | Profil dan guest transfer | Transfer tambahan, bukti regresi Firebase belum |
| Transfer tamu | Alur auth/account conversion lama | Snapshot AES-GCM, UID bind, conditional write, checkpoint | Peningkatan keamanan pada source patch; `REVIEW_REQUIRED` masih perlu keputusan produk |
| Error handling | UI error layanan | State eksplisit, transient/permanent errors | Pengujian timeout/lifecycle tertunda |
| Keamanan | Auth & Rules referensi | Rules owner validation, App Check, Keystore, noBackup | Perlu verifikasi konfigurasi tag9 / emulator / release |
| Pengujian | Template widget test pada referensi | Unit test Tahap 1–8 dilaporkan, instrumentation sederhana | Tidak ada rerun tag9; 131 metode adalah angka historis, bukan hasil Tahap 10 |
| Dokumentasi | Dokumentasi Flutter referensi | Dokumen migrasi Tahap 1–9, paket Tahap 10 | Dokumen ini dilengkapi tanpa mengubah source aplikasi |

## Keputusan

**Fitur dipertahankan menurut desain:** Auth, Firestore, CRUD, UI/warna Roboto/maskot, grafik, scan prefill. **Perlu divalidasi di perangkat:** rendering, kesalahan sinkronisasi dan pergantian UID. **Peningkatan yang terlihat pada referensi Kotlin:** App Check build variants, Keystore snapshot, WAL dan conditional create-if-absent. **Keterbatasan:** `REVIEW_REQUIRED` serta belum ada bukti pengujian akhir yang dituntut sebelum rilis.

Tidak ada klaim Native lebih cepat/aman secara absolut dibanding Flutter tanpa benchmark/tes Rules yang ekuivalen. Tidak ada perubahan arsitektur, Firebase Schema, dependency, atau Security Rules dalam paket ini.
