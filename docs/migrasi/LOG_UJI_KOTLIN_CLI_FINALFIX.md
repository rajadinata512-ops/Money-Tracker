# Bukti pengujian lokal Money Tracker Tahap 10 FinalFix

Tanggal pengerjaan: 13 Desember 2026. **Lingkup: CLI Kotlin dengan stub**, bukan framework Android atau Firebase asli.

## 1. Pemeriksaan sumber

- Paket awal `MoneyTracker_Tahap10_FinalComplete.zip`: 26 entri; `zipfile.ZipFile.testzip()` tidak menemukan kesalahan CRC.
- Perubahan tidak memerlukan versi dependensi baru, perubahan Gradle, Security Rules, atau konfigurasi provider Firebase.
- Baseline tag9 secara langsung **tidak tersedia**; source HomeScreen dari referensi teks, sehingga kompatibilitas tidak dapat dinyatakan tervalidasi.

## 2. CLI ViewModel

Mengompilasi `ReceiptScanViewModel.kt` dengan Kotlin CLI, pustaka coroutines, dan stub minimal `SavedStateHandle`/`AuthRepository`/`ReceiptScanner` untuk menguji alur transaksi sesi tanpa Android.

**Hasil:** 16 pemeriksaan dijalankan, 16 lulus, 0 gagal. Kategori: tanpa sesi ditolak, callback UID lama ditolak, UID sama nomor sesi berbeda ditolak, galeri lama ditolak, foto dibebaskan, scan valid diizinkan, logout membatalkan hasil, origin setelah rotasi, nonce proses.

**Batasan:** stub `SavedStateHandle` tidak mereplikasi seluruh perilaku penyimpanan Android `SavedStateRegistry`, dan harness tidak memicu callback `ActivityResultRegistry` asli. Test JUnit baru untuk pembacaan langsung `StateFlow` saat logout belum dijalankan di Gradle.

## 3. CLI pengelolaan file

Mengompilasi `ReceiptImageLoader.kt`, `CameraTempFile.kt`, dan `CameraFileLeaseRegistry.kt` dengan Kotlin CLI dan stub minimal `BitmapFactory`, `Uri`, `FileProvider`, `ExifInterface`, `ContentResolver`.

**Hasil:** 10 pemeriksaan pengelolaan URI/file dijalankan, 10 lulus, 0 gagal: foto unik, URI unik, hanya file sendiri yang terhapus, URI galeri/rekayasa/traversal tidak dapat menghapus foto, stale cleanup menjaga file aktif.

**Batasan penting:** kompilasi ini **bukan bukti decoding JPEG**. Stub `BitmapFactory` bahkan bila meniru `inJustDecodeBounds` tidak membuktikan implementasi framework Android nyata.

## 4. CLI lease registry

Memeriksa `CameraFileLeaseRegistry` yang sama: **9 pemeriksaan dijalankan, 9 lulus**, termasuk `delete()` false, IOException, IllegalStateException, status aktif selesai dilepas, dan retry cleanup. Kerusakan storage fisik, FileProvider Android, dan izin file sesungguhnya belum diuji.

### TOTAL CLI

| Jenis | Dijalankan | Lulus | Gagal | Di-skip |
|---|---:|---:|---:|---:|
| Kotlin CLI ViewModel dengan stub | 16 | 16 | 0 | 0 |
| Kotlin CLI loader/FileProvider dengan stub | 10 | 10 | 0 | 0 |
| Kotlin CLI lease registry | 9 | 9 | 0 | 0 |
| **Total pemeriksaan lokal** | **35** | **35** | **0** | **0** |

Tidak bisa dijumlahkan sebagai "unit test Gradle" karena dijalankan dari harness khusus, bukan Gradle/JUnit.

## 5. Test source yang ditambahkan tetapi belum dieksekusi

- `ReceiptImageLoaderInstrumentedTest.kt`: 5 test baru dengan `BitmapFactory` Android sebenarnya. Membuat JPEG valid melalui `Bitmap.compress()`, memanggil `ReceiptImageLoader.loadJpeg()`, memastikan hasil dapat dibuka; file kosong; byte rusak; gambar besar serta pengecekan ukuran; cleanup legacy. Empat test lama tetap ada. **0 test Android dijalankan.**
- `ReceiptScanSessionIsolationTest.kt`: 10 test baru untuk callback setelah logout, UID berbeda, `sessionId` berbeda meskipun UID sama, rotasi, nonce proses, pengikatan langsung ke `AuthRepository.session` sebelum coroutine collector berjalan. Lima test sebelumnya dipertahankan. **0 test Gradle dijalankan.**
- `CameraFileLeaseRegistryTest.kt`: 5 test baru untuk lease aktif, gagal hapus, retry, IOException, IllegalStateException. **0 test Gradle dijalankan.**
- `CameraTempFileTest.kt`: 5 test lama tetap utuh. **0 test Gradle dijalankan.**
- `ReceiptScanViewModelTest.kt`: 16 test lama diperbarui dari referensi tekstual. Semua assertion utama dipertahankan; setup diberi sesi aktif eksplisit `resetFor(userA)` agar tidak bertentangan dengan guard fail-closed yang baru. Belum dieksekusi pada Gradle dan belum dibandingkan dengan file test asli tag9.

Total test source di **lima** file yang dibundel pada patch ini: **9 instrumentasi + 41 JUnit = 50 metode**, semuanya **belum dieksekusi** di Android Studio. Unit test lain dari proyek Tahap 1–9 tidak tersedia dalam paket patch untuk dihitung ulang.

## 6. Perintah untuk tim Android Studio

```powershell
.\gradlew.bat testDebugUnitTest --rerun-tasks
.\gradlew.bat assembleDebug
.\gradlew.bat lintDebug
.\gradlew.bat connectedDebugAndroidTest
```

Catat tanggal, perangkat, laporan Gradle, jumlah ditemukan/dijalankan/lulus/gagal/skip, dan hasil aktual setiap skenario. Sampai ada bukti tersebut, status aplikasi tetap **belum terverifikasi untuk rilis**.
