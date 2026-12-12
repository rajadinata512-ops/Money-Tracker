> **Pembaruan:** Dokumen ini merekam audit hingga FinalComplete sebelumnya. Perbaikan terbaru, daftar file, dan bukti pengujian yang dipisahkan secara eksplisit ada di `TAHAP_10_FINALFIX.md`. Klaim bahwa `HomeScreen.kt` belum berubah hanya berlaku pada paket terdahulu.

# Money Tracker — Penuntasan temuan audit Tahap 10

**Tanggal evaluasi:** 13 Desember 2026. **Batas kewenangan:** tanpa Git/GitHub, Firebase production, signing, dependency, atau perombakan bisnis.

## 1. Baseline dan integritas

Tidak ada checkout atau ZIP proyek lengkap **tag `tahap-9`** di lingkungan pengerjaan. Empat ZIP lama dari Tahap 8–9 tersedia; `MoneyTracker_Tahap9_FinalComplete.zip` hanya memuat tiga Kotlin UI dan installer, **bukan** semua source. `MoneyTracker_Kotlin_Tahap8_dan_Patch9_Source.txt` tersedia sebagai referensi tekstual **rekonstruksi** dari kode lama; isinya secara eksplisit bukan ekspor tag `tahap-9`. Tidak boleh dipakai untuk membuktikan kompatibilitas dengan checkout lokal pemilik.

Semua 12 dokumen di paket `MoneyTracker_Tahap10_Final.zip` lama **dipertahankan byte-for-byte**, termasuk CSV 75 skenario. Tambahan Kotlin dalam paket ini merupakan **kandidat perubahan terarah terhadap antarmuka yang ditemukan pada referensi**, bukan patch yang sudah dapat dinyatakan lulus build tag `tahap-9`. Bandingkan file Kotlin dengan checkout lokal sebelum timpa. Tidak ada skrip installer.

## 2. Temuan terkonfirmasi dari source referensi

| ID | Risiko | Sumber | Bukti | Status penanganan |
|---|---|---|---|---|
| T10-H05 | High | `CameraTempFile.kt`, `ReceiptImageLoader.kt` | Satu file `scan/struk_kamera.jpg`; capture berikutnya menimpa file sebelumnya; `release` scan lama berpotensi menghapus foto baru | Kandidat perbaikan Kotlin + tes disiapkan; verifikasi tag9 dan perangkat belum |
| T10-H06 | High | `MoneyTrackerApp.kt`, `ReceiptScanViewModel.kt` | HomeScreen men-reset saat sesi non-null berubah, tetapi keluar dari komposisi pada logout; callback lama menggunakan sesi tangkapan | Kandidat root `SideEffect(resetFor(currentSession))` + guard sesi VM; perlu uji activity-result Android |
| T10-M04 | Medium | Firestore Rules referensi, `TransactionMapper.kt` | `is number` menerima pecahan sedangkan mapper hanya menerima nominal integer, termasuk Double bulat Flutter | Usulan Rules terpisah; tidak diubah/di-deploy |
| T10-H07 | High (potensial) | Android manifest `allowBackup=true` + XML template | Backup mungkin menyertakan preferensi/Firestore cache dan session data tergantung rules aktual | Rekomendasi, tanpa mengubah manifest dan XML sebelum audit tag9 |
| T10-H01 | High | Guest transfer `REVIEW_REQUIRED` | attemptedIds dapat mencakup transaksi tanpa hasil server yang pasti | Desain peninjauan selektif dijabarkan; **tidak** mengubah checkpoint, enkripsi, UID, ataupun Firestore transaction |

Status High tidak berarti eksploitasi sudah terjadi; risk severity didasarkan pada konsekuensi jika kondisi benar. Source referensi bukan jaminan kode di tag9 identik.

## 3. File Kotlin kandidat

- `app/src/main/java/com/example/moneytracker/domain/CameraTempFile.kt`: generator `struk_kamera_<UUID32>.jpg` + regex ketat + TTL 7 hari; nama historis dipertahankan hanya untuk kompatibilitas.
- `app/src/main/java/com/example/moneytracker/data/remote/ReceiptImageLoader.kt`: nama dan URI FileProvider unik, file tidak pernah ditimpa; penghapusan hanya URI kanonis aplikasi dengan nama valid dan path di cache `scan/`; tidak dapat menyasar galeri/path lain; pembersihan file tidak aktif berumur ≥7 hari.
- `app/src/main/java/com/example/moneytracker/viewmodel/ReceiptScanViewModel.kt`: sesi aktif bisa null setelah logout, penolakan callback lama dan pelepasan URI; `CancellationException` tetap dilempar.
- `app/src/main/java/com/example/moneytracker/ui/MoneyTrackerApp.kt`: `SideEffect` pada root mengirim `currentSession` termasuk null ke VM, meskipun `HomeScreen` sudah dilepas.

Pada paket FinalComplete terdahulu `HomeScreen.kt` belum diganti. **Paket FinalFix menyediakan file penuh berdasarkan referensi tekstual yang tersedia, belum byte-verified dengan tag9 lokal.** Handler existing dalam teks referensi memanggil `scanViewModel.scan(session, uri)`; VM menolak owner yang berbeda. **Perbaikan FinalFix:** origin callback ditangkap saat launch di `SavedStateHandle`, dan VM berlangganan langsung state `AuthRepository.session` tanpa mengandalkan komposisi UI. Pengujian activity result Android tetap wajib.

## 4. Evaluasi desain

### Kamera & cleanup

File kamera pertama dan kedua sekarang berbeda. Release yang terjadi setelah pembatalan lama hanya menghapus target yang diderivasi dari URI milik capture lama, sehingga foto baru tetap ada. URI buatan dengan nama di luar pola, query, fragment, path traversal, atau authority bukan aplikasi ditolak. Validasi lokasi kanonis menghindari symlink keluar direktori. Foto galeri tak pernah dihapus. Foto aktif pada proses yang berjalan tidak dibersihkan ketika stale cleanup; foto tidak aktif hanya dibersihkan setelah tujuh hari. Setelah process kill, penanda active di RAM hilang sehingga capture lama yang belum selesai lebih dari tujuh hari masih berisiko terhapus; butuh tes aktivitas kamera panjang sebelum kriteria ini disetujui. File historis `struk_kamera.jpg` sengaja tidak ikut auto-cleanup demi keamanan kompatibilitas.

### Logout dan sesi lama

Root UI memberi `currentSession` terbaru (termasuk null) ke scanner. Pemindaian lama dibatalkan, hasil asynchronous lama diabaikan; callback `TakePicture` sesi lama tidak dapat menjalankan scan setelah root mengetahui perubahan sesi. Scan baru hanya berjalan untuk SessionKey baru. Pemilik harus menguji saat kamera eksternal sedang terbuka, logout dari sesi, lalu callback terlambat.

### Rules

Usulan fungsi amount dan test case ada di `docs/usulan/FIRESTORE_RULES_INTEGER_AMOUNT.md`. UID isolation dan field lainnya harus tetap memakai aturan **aktual**. Perubahan ini **belum dijalankan** di Firebase Emulator dan **tidak** mengubah `firestore.rules` live. Batas nominal 999999999999 dipertahankan; `75000.0` Flutter boleh, `75000.5` ditolak.

### Backup

Audit dan dua contoh XML untuk dievaluasi ada di `docs/usulan/ANDROID_AUTO_BACKUP.md`. Snapshot transfer yang berada di `noBackupFilesDir` tidak boleh dicadangkan; kunci Android Keystore tak bisa dianggap portabel. Menonaktifkan/mengecualikan cache Firestore dan sesi lokal dapat mengharuskan login ulang serta kehilangan pending writes offline yang belum dikonfirmasi di perangkat lama. **Jangan** mengubah backup policy sebelum menerima konsekuensi tersebut.

### REVIEW_REQUIRED

Tersedia rancangan alur selektif `docs/usulan/REVIEW_REQUIRED_SELEKTIF.md`; dibutuhkan inventaris dan serialisasi snapshot asli tag9 serta desain UI untuk dapat diimplementasikan aman. Tidak dilakukan perubahan yang dapat auto-replay, overwrite, auto-delete atau salah bind UID.

## 5. Unit test dan pengujian nyata

| Jenis | Test baru tersedia | Dijalankan di lingkungan ini | Status |
|---|---:|---:|---|
| JUnit `CameraTempFileTest` | 5 | 0 melalui Gradle (tidak ada proyek lengkap) | Belum dijalankan sebagai JUnit |
| JUnit `ReceiptScanSessionIsolationTest` | 5 | 0 melalui Gradle | Belum dijalankan sebagai JUnit |
| Android `ReceiptImageLoaderInstrumentedTest` | 4 | 0 | Belum diuji perangkat |
| Kotlin CLI `CameraTempFile` pemeriksaan logika | Lihat log terlampir | Dicatat di `docs/migrasi/LOG_UJI_KOTLIN_CLI.md` | Hanya uji helper tanpa Android |
| Gradle testDebugUnitTest | tidak dapat dihitung tag9 | 0 | Belum dijalankan |
| assembleDebug / lintDebug | 2 | 0 | Belum dijalankan |
| Firebase Emulator | 1 suite usulan | 0 | Belum dijalankan |
| Manual 75 kasus lama | 75 | 0 | Belum diuji; CSV tidak diubah |
| Manual 14 kasus tambahan | 14 | 0 | Belum diuji; CSV baru |

Tidak ada klaim *Firebase integration*, Android build, atau Samsung fisik lulus.

## 6. Verifikasi wajib di tag9 sebelum memasang

1. Cadangkan project yang telah lulus build Tahap9; bandingkan 4 Kotlin satu per satu sebelum menimpa.
2. Pastikan `ReceiptImageLoader.newCameraUri(context)` dipanggil hanya dari alur lama yang menangkap `RuntimeException`; error I/O pada versi kandidat ditranslasikan ke IllegalStateException.
3. Pastikan `res/xml/file_paths.xml` berisi `<cache-path name="scan" path="scan/"/>` dan manifest authority `${applicationId}.fileprovider` sesuai.
4. Konfirmasi root `MoneyTrackerApp` adalah versi dari patch UI9 sebelumnya; jangan buang perubahan lokal yang tidak terlihat.
5. Jalankan `testDebugUnitTest --rerun-tasks`, `assembleDebug`, `lintDebug`, `connectedDebugAndroidTest`, serta uji fisik logout ketika TakePicture masih terbuka.
6. Jalankan tes isolation UID di Firebase Emulator sebelum menyetujui Rules; lakukan pengujian lokal tanpa deploy production.

**Keputusan rilis:** TERBLOKIR sampai baseline tag9, integrasi, dan perangkat diverifikasi. Paket tidak otomatis siap diterapkan ke semua checkout tag9; hal ini disengaja agar tidak mengganti file yang tidak diperiksa.
