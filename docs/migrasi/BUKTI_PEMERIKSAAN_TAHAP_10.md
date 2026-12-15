# Bukti pemeriksaan aktual — Tahap 10

Tanggal penyusunan: **13 Desember 2026** (berdasarkan tanggal sesi). Scope: file yang **benar-benar tersedia** pada sandbox; **bukan** checkout Git tag 9.

## A. Pemeriksaan sumber & lingkungan

- Empat ZIP patch/laporan sumber ditemukan di `/mnt/data`, dibaca dengan Python `zipfile.ZipFile`, **semua `testzip() is None`** dan konten 46 entri dapat diekstrak ke lokasi kerja.
- Ada **46 entri arsip (termasuk duplikasi lintas ZIP), 28 path unik, 23 path Kotlin unik, 39 salinan berkas `.kt`** yang dipindai dalam seluruh ZIP.
- File ZIP `MoneyTracker_Tahap9_FinalComplete.zip` berisi **7 entri**, yakni 3 file Kotlin UI, satu dokumen Tahap 9, dua file Python alat penerapan dan unit test alat, serta README penerapan. Paket tersebut **bukan** baseline Native Kotlin tag 9 penuh.
- `gradlew` / `gradlew.bat` dan project buildable **tidak ditemukan** di direktori sumber yang dapat dibaca. File TAR.GZ Native/Flutter yang pernah disebutkan dalam percakapan **tidak ditemukan pada filesystem ini**. Referensi native/Flutter tersedia sebagai teks File Library; teks native secara eksplisit menyatakan direkonstruksi, bukan hasil ekspor tag asli.

## B. ZIP CRC & SHA-256

| Arsip | File di dalam | CRC | SHA-256 arsip |
|---|---:|---|---|
| `MoneyTracker_Tahap8_FinalComplete.zip` | 16 | Lulus | `0ff4216a05323525a02d8268b9e2bd3df56ba4c7c3cd161a31d8f21efebf8105` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | 19 | Lulus | `6fd9e21dd709a0ef49568c0e33329e89a1b0d152784571023ba5dd71e97dbda9` |
| `MoneyTracker_Tahap9.zip` | 4 | Lulus | `0aaa5d75922e531775b78322b834ad4bdff4a87b3c2fb162afcefc079f20885b` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | 7 | Lulus | `a8fecf7b21be6b585a5a507adc526c4b0547454ebddd460287c97e52d06671c5` |

Daftar **setiap entri dan hash file**: `INVENTARIS_REFERENSI_DIAUDIT.csv`.

## C. Pemeriksaan statis Kotlin patch (terbatas)

Dilakukan regex sederhana atas **39 salinan** Kotlin dalam empat arsip (termasuk duplikasi). Hasil **bukan** audit rahasia lengkap, dan komentar/string tertentu tidak menjadi bukti kerentanan.

| Pola | Jumlah kecocokan pada file yang diperiksa |
|---|---:|
| Log atau print sink | 0 |
| Pola literal key/secret/password/token | 0 |
| Cleartext URL | 0 |

Pencarian tersebut tidak memeriksa resource biner, arsip Flutter lengkap, AndroidManifest tag 9, output APK, Firebase Console, atau history Git. Hindari kesimpulan `aplikasi bebas secret`.

## D. Build dan test Android (tidak dijalankan)

| Kegiatan | Hasil |
|---|---|
| `testDebugUnitTest --rerun-tasks` | **Tidak dijalankan** (wrapper/project tag9 tidak ada) |
| `assembleDebug` | **Tidak dijalankan** |
| `lintDebug` | **Tidak dijalankan** |
| `assembleRelease` | **Tidak dijalankan** |
| `bundleRelease` | **Tidak dijalankan** |
| `connectedDebugAndroidTest` | **Tidak dijalankan** |
| Firebase Emulator Rules/integration | **Tidak dijalankan** |
| Samsung SM-A805F / Android fisik | **Tidak dijalankan** |

Test baru Tahap 10: **0** (tidak ada source baseline terverifikasi untuk ditambah dengan aman). Test lama: **tidak dihapus**, tetapi jumlah metode yang terkandung dalam tag9 tidak dapat dihitung. `131` metode Tahap 8 dan tiga tugas Gradle Tahap 9 yang dilaporkan lulus berasal dari riwayat pemilik, **bukan hasil rerun di sini**.

## E. Bukti review manual potongan kode

- `app/.../data/local/GuestTransferStore.kt`: AesGcmSnapshotCipher, `noBackupFilesDir` di komentar desain, atomic move dan pembedaan KeyLost/KeystoreUnavailable terlihat pada sumber Tahap 8; perlu pengujian storage/Keystore perangkat.
- `app/.../data/repository/GuestSafeWriteCoordinator.kt`: `attemptedIds` WAL sebelum create, tidak auto-replay attempted, confirmed/conflict berbeda; review `REVIEW_REQUIRED` diperlukan.
- `app/.../data/repository/GuestTransferRepository.kt`: `waitForPendingWrites()` dan `Source.SERVER`; file patch tidak membuktikan Rules dan hasil Firestore asli.
- `app/.../viewmodel/GuestTransferUiPolicy.kt`: dialog status `REVIEW_REQUIRED` dan peringatan pembersihan lokal terlihat.
- Tiga Kotlin UI Tahap 9: `ui/MoneyTrackerApp.kt`, `ui/auth/AuthDialogs.kt`, `ui/home/AccountSheet.kt`; hanya sebagian final UI, tidak seluruh file Tahap 9.
- Referensi tekstual Native Kotlin Tahap 8 menyatakan `AppCheckSetup.kt` debug/release dipisahkan; `ReceiptScannerRepository.MODEL_NAME = gemini-3.5-flash-lite`; **source tag9 belum dicek**.

## F. Daftar file arsip yang diperiksa (setiap entri)

| Arsip | Path | SHA-256 file (prefix) |
|---|---|---|
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/data/local/AndroidKeystoreKeys.kt` | `1dbfd2f9e8e9…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/data/local/GuestTransferStore.kt` | `67a094c50404…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestTransactionTransfer.kt` | `d0c39f7b1e96…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestTransferManager.kt` | `fceda0bd68de…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestTransferRepository.kt` | `9f3a6a5c1ca9…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/domain/GuestTransferPlan.kt` | `5e9e0c12e719…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/ui/MoneyTrackerApp.kt` | `048e9f4850f3…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/ui/auth/AuthDialogs.kt` | `752b76fb0077…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/viewmodel/AuthUiModels.kt` | `510a57df9b78…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/viewmodel/AuthViewModel.kt` | `88dbc69c2f82…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/viewmodel/GuestTransferUiPolicy.kt` | `ffd9f995f7ef…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/test/java/com/example/moneytracker/data/local/GuestTransferStoreTest.kt` | `96a00833d954…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/test/java/com/example/moneytracker/data/repository/GuestWriteBatchCoordinatorTest.kt` | `8d36df80e15d…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/test/java/com/example/moneytracker/domain/GuestTransferManagerTest.kt` | `e5e6c769c86b…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `app/src/test/java/com/example/moneytracker/viewmodel/GuestTransferUiPolicyTest.kt` | `cae5b5d4816e…` |
| `MoneyTracker_Tahap8_FinalComplete.zip` | `docs/migrasi/TAHAP_8_PROFIL.md` | `0b9a87cba4c3…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestSafeWriteCoordinator.kt` | `95b65d59b5ee…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestSnapshotReadPolicy.kt` | `c7cddfa1aa66…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestTransactionTransfer.kt` | `b31009e3e79b…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestTransferManager.kt` | `a08bb0899e8a…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/data/repository/GuestTransferRepository.kt` | `e9cfdbb8c3f7…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/domain/GuestTransferPlan.kt` | `3e286eef42fd…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/domain/GuestTransferRecord.kt` | `d7950fed8866…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/ui/MoneyTrackerApp.kt` | `b767710823e4…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/ui/auth/AuthDialogs.kt` | `e178c2287abb…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/viewmodel/AuthUiModels.kt` | `d48fb621364e…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/viewmodel/AuthViewModel.kt` | `35e4284843cd…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/viewmodel/GuestTransferUiPolicy.kt` | `6fd46cedc7e2…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/main/java/com/example/moneytracker/viewmodel/PendingTransferRecheckGate.kt` | `20afd9f2af43…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/test/java/com/example/moneytracker/data/repository/GuestSafeWriteCoordinatorTest.kt` | `0ca5d618235a…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/test/java/com/example/moneytracker/data/repository/GuestSnapshotReadPolicyTest.kt` | `47c9f6203959…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/test/java/com/example/moneytracker/domain/GuestTransferManagerTest.kt` | `b206302c6358…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/test/java/com/example/moneytracker/viewmodel/GuestTransferUiPolicyTest.kt` | `71502d1edc24…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `app/src/test/java/com/example/moneytracker/viewmodel/PendingTransferRecheckGateTest.kt` | `c1cf3a58df2c…` |
| `MoneyTracker_Tahap8_AuditAkhir_Patch.zip` | `docs/migrasi/TAHAP_8_PROFIL.md` | `072d65ae3da6…` |
| `MoneyTracker_Tahap9.zip` | `app/src/main/java/com/example/moneytracker/ui/MoneyTrackerApp.kt` | `4ee9b411d4bb…` |
| `MoneyTracker_Tahap9.zip` | `app/src/main/java/com/example/moneytracker/ui/auth/AuthDialogs.kt` | `092f0c8656e8…` |
| `MoneyTracker_Tahap9.zip` | `app/src/main/java/com/example/moneytracker/ui/home/AccountSheet.kt` | `ff7a355ce114…` |
| `MoneyTracker_Tahap9.zip` | `docs/migrasi/TAHAP_9_UI_UX.md` | `18d41433362c…` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/ui/MoneyTrackerApp.kt` | `4ee9b411d4bb…` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/ui/auth/AuthDialogs.kt` | `092f0c8656e8…` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | `app/src/main/java/com/example/moneytracker/ui/home/AccountSheet.kt` | `ff7a355ce114…` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | `docs/migrasi/TAHAP_9_UI_UX.md` | `1a0091a4da56…` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | `tools/apply_tahap9.py` | `0715503b4294…` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | `tools/tests/test_apply_tahap9.py` | `97b929280334…` |
| `MoneyTracker_Tahap9_FinalComplete.zip` | `README_PENERAPAN.md` | `ccfce9f5e976…` |

Semua informasi di atas adalah pembuktian *scope terbatas*, bukan bukti kelulusan pengujian Android/Firebase maupun kesiapan rilis.
