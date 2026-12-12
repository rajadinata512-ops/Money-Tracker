# Money Tracker — Koreksi Akhir Tahap 10 (FinalFix)

Tanggal penyusunan: 13 Desember 2026. Package ID tetap `com.example.moneytracker`.

## 1. Status baseline dan batas kepercayaan

Paket ini merupakan **ZIP patch kumulatif Tahap 10**: 26 file paket `MoneyTracker_Tahap10_FinalComplete.zip` sebelumnya tetap disertakan (sebagian diperbarui) bersama file Kotlin dan pengujian baru. Integritas ZIP awal diverifikasi (`ZipFile.testzip() == None`). **Seluruh source checkout Git tag `tahap-9` yang sesungguhnya tidak tersedia**, sehingga kecocokan file Kotlin dengan tag tersebut **belum terbukti**. Khusus `ui/home/HomeScreen.kt`, file penuh disusun dari source referensi teks Tahap 8 + patch parsial Tahap 9; struktur dan seluruh pemanggilan perlu dibandingkan dengan `HomeScreen.kt` nyata pada tag9 sebelum mengganti file.

Artinya: **jangan langsung timpa proyek produksi/tag9 tanpa diff, build, dan pengujian di Android Studio**. Ini adalah kandidat patch terarah yang memerlukan verifikasi integrasi, bukan bukti aplikasi telah siap rilis.

## 2. Ringkasan tiga temuan

| ID | Tingkat | Masalah yang dikoreksi | Implementasi kandidat |
|---|---|---|---|
| F10-01 | **High** | `decodeStream()` saat `inJustDecodeBounds=true` selalu dapat mengembalikan `null` meskipun JPEG valid. Pemakaian `?: unreadable()` pada return decode menyebabkan salah penolakan gambar. | Simpan/cek `InputStream` yang dibuka, abaikan return bounds-only, lalu validasi `bounds.outWidth` dan `bounds.outHeight`. Resize, EXIF, sampling, dan JPEG 85 tidak diubah. |
| F10-02 | **High** | Callback `TakePicture`/Photo Picker membawa `session` dari komposisi terbaru, bukan sesi saat gambar dipilih. Callback A setelah logout→B (atau A sesi2) dapat tersasar. | Launch origin berisi UID dan `sessionId` dalam `SavedStateHandle`; VM memakai alur `begin*Launch`/`complete*Launch`; kode callback tidak lagi meneruskan `session` dari UI. `AuthRepository.session` diikuti langsung dan dibaca ulang saat callback agar perubahan state sebelum collector sempat berjalan juga ditolak. Nonce proses menghalangi penerimaan callback setelah proses mati dengan nomor sesi yang terpakai kembali. |
| F10-03 | **Medium** | `activeFiles` ditahan bila `File.delete()` gagal. Stale cleanup tidak pernah boleh mencoba lagi pada proses yang sama. | `CameraFileLeaseRegistry` memisahkan *lease* aktif dari hasil hapus; penanda dilepas di `finally`, termasuk bila `delete()` false atau throw. Cleanup TTL 7 hari hanya untuk nama file kamera yang diizinkan dan file legacy, bukan foto yang masih aktif. |

Referensi resmi Android: <https://developer.android.com/reference/android/graphics/BitmapFactory.Options> dan <https://developer.android.com/topic/performance/graphics/load-bitmap>.

## 3. Siklus kamera dan pembatasan identitas

1. Sebelum meluncurkan kamera, buat satu URI FileProvider unik `cache/scan/struk_kamera_<uuid32>.jpg`; URI yang tidak berasal dari FileProvider aplikasi tidak dapat dipakai untuk menghapus file.
2. Panggil `ReceiptScanViewModel.beginCameraLaunch(sessionKeyAsal, uri)`. Kode menyimpan UID, nomor sesi, URI, serta nonce proses; bila gagal, berkas yang baru dialokasikan dibersihkan.
3. Callback `TakePicture` memanggil **hanya** `completeCameraLaunch(saved)`, tidak membaca `SessionKey` yang saat itu sedang terkomposisi.
4. Jika callback dibatalkan/identitas lama, VM memanggil `ReceiptScanner.release(uri)` tanpa memulai Gemini; `ReceiptImageLoader` hanya menghapus file lokal miliknya.
5. Untuk galeri, alurnya analog tetapi `release()` tidak dapat menghapus `content://media/...` karena validasi URI/FileProvider yang ketat.
6. `AuthRepository.session` mencakup status **null** saat logout. VM memperbarui sesi langsung dan membatalkan hasil pemindaian sebelumnya ketika `SessionKey` berubah.
7. Saat rotasi Android, `SavedStateHandle` mempertahankan asal launch. Setelah proses benar-benar mati, nonce proses berbeda dan callback lama ditolak; foto hanya boleh dihapus lewat mekanisme cleanup aman.
8. Setelah scan selesai/terbatal, `CameraFileLeaseRegistry.finish` melepas status aktif meskipun penghapusan gagal. Berkas tertinggal akan eligible untuk cleanup berikutnya setelah TTL, tanpa menghapus berkas yang benar-benar masih dipakai.

**Konsekuensi desain:** callback dari proses yang mati sengaja tidak diproses otomatis; pengguna perlu mengambil/menentukan foto kembali. Ini pilihan aman daripada memanfaatkan nomor sesi yang mungkin terulang dalam proses baru.

## 4. File Kotlin yang diperbarui/ditambahkan

- `app/src/main/java/com/example/moneytracker/data/remote/ReceiptImageLoader.kt` — bounds JPEG + cleanup.
- `app/src/main/java/com/example/moneytracker/viewmodel/ReceiptScanViewModel.kt` — perlindungan origin/sesi/lifecycle.
- `app/src/main/java/com/example/moneytracker/ui/MoneyTrackerApp.kt` — menghilangkan ketergantungan UI `SideEffect` untuk reset scan; autentikasi menjadi sumber di VM.
- `app/src/main/java/com/example/moneytracker/ui/home/HomeScreen.kt` — **baru di ZIP kandidat**, file lengkap sumber rekonstruksi; memindahkan origin callback ke VM saat launch.
- `app/src/main/java/com/example/moneytracker/domain/CameraFileLeaseRegistry.kt` — **baru** untuk status aktif berkas terpisah dari hasil delete.
- `app/src/androidTest/java/com/example/moneytracker/data/remote/ReceiptImageLoaderInstrumentedTest.kt` — pengujian langsung platform Android.
- `app/src/test/java/com/example/moneytracker/viewmodel/ReceiptScanSessionIsolationTest.kt` — kasus UID/null/sesi/rotasi/nonce/callback lama.
- `app/src/test/java/com/example/moneytracker/domain/CameraFileLeaseRegistryTest.kt` — **baru**; gagal hapus, IOException, IllegalStateException, retry.
- `app/src/test/java/com/example/moneytracker/viewmodel/ReceiptScanViewModelTest.kt` — **baru dalam ZIP**, 16 metode test lama direkonstruksi dari referensi source dan dipertahankan; `setUp()` memanggil `resetFor(userA)` karena API scan sekarang **fail-closed** tanpa sesi. Tidak ada assertion dihapus atau dilemahkan; cocokkan dengan test tag9 asli sebelum menimpa.

`domain/CameraTempFile.kt` dan test lamanya **tidak diubah**, tetap dibundel untuk menjaga isi paket kumulatif terdahulu. Firebase, Gemini, Security Rules, Gradle, Android Keystore, perlindungan retry, grafik, worm indicator, dan tema tidak diubah.

## 5. Pengujian: lulus hanya yang benar-benar dijalankan

| Lapisan | Ditemukan/disiapkan | Dijalankan dalam pekerjaan ini | Lulus | Status |
|---|---:|---:|---:|---|
| Kotlin CLI + stub ViewModel/Auth/session | 16 pemeriksaan perilaku (harness) | 16 | 16 | Lulus pada **stub**, bukan Gradle/Android |
| Kotlin CLI + stub loader/FileProvider | 10 pemeriksaan perilaku (harness) | 10 | 10 | Lulus pada **stub**, tidak membuktikan `BitmapFactory` Android |
| Kotlin CLI registry lease | 9 pemeriksaan perilaku (harness) | 9 | 9 | Lulus pada harness lokal |
| JUnit unit test baru di source (termasuk satu test auth stream) | 15 test tambahan di kelas test | 0 | 0 | **Belum dijalankan** dengan Gradle |
| AndroidJUnit4 tambahan (JPEG valid/kosong/rusak/besar, legacy) | 5 | 0 | 0 | **Belum dijalankan** pada Android |
| Gradle unit test kumulatif Tahap 1–9 | Tidak dapat dihitung tanpa checkout | 0 | 0 | **Belum dijalankan** |
| `assembleDebug`, `lintDebug` | — | 0 | — | **Belum dijalankan** |
| Firebase Emulator, HP Samsung SM-A805F | — | 0 | — | **Belum dijalankan** |
| Skenario manual Tahap 10 | 75 lama + 14 tahap awal tambahan + 12 FinalFix = **101** | 0 | 0 | Seluruhnya **Belum diuji** |

Rincian perintah, laporan log, dan keterbatasan: [`LOG_UJI_KOTLIN_CLI_FINALFIX.md`](LOG_UJI_KOTLIN_CLI_FINALFIX.md). **Tidak** ada klaim bahwa tes instrumentasi telah berjalan.

## 6. Checklist penerapan dan pengujian di Android Studio

1. Cadangkan proyek tag9. Bandingkan delapan file Kotlin patch terhadap versi proyek sebenarnya, khususnya pemanggilan Compose pada `HomeScreen.kt`.
2. Terapkan hanya file dengan diff yang disetujui. Tidak perlu menyalin `build/`, konfigurasi lokal, `.idea/`, atau file rahasia.
3. Jalankan `./gradlew testDebugUnitTest --rerun-tasks`, `./gradlew assembleDebug`, dan `./gradlew lintDebug`; catat hasil dan nama laporan.
4. Jalankan `./gradlew connectedDebugAndroidTest` pada emulator/HP untuk **menguji langsung** `loadJpeg()` menggunakan JPEG valid, kosong, rusak, dan besar.
5. Dengan akun uji A, buka kamera, lalu logout/masuk B sebelum callback diterima; pastikan tidak ada scan Gemini maupun form A di B.
6. Uji A sesi1 → logout → A sesi2; callback kamera/galeri dari sesi1 harus ditolak.
7. Uji perubahan konfigurasi (rotasi) saat kamera terbuka. Setelah rotasi, callback dari sesi yang masih aktif dapat diteruskan, yang lama ditolak.
8. Uji gambar galeri: ketika scan dibatalkan, foto galeri tidak boleh terhapus.
9. Uji pembersihan file cache gagal (misalnya melalui test) dan stale cleanup ulang; foto aktif tidak boleh dihapus.
10. Pastikan tidak ada perubahan regresi pada scan Gemini, prefilling form, dashboard, chart, logout, autentikasi, dan transfer tamu. Isi hasil aktual/status matriks CSV setelah dijalankan.

## 7. Hal yang tetap belum diselesaikan

- Tidak ada checkout aktual `tahap-9` dalam sesi ini; file `HomeScreen.kt` **kandidat rekonstruksi** dan perlu pemeriksaan source 1:1 sebelum penerapan. Tidak boleh mengklaim ZIP terjamin langsung kompatibel.
- Belum ada instrumentasi real untuk membuktikan perbaikan `inJustDecodeBounds` pada framework Android, walaupun testcase telah ditulis dan perilaku `null` didukung referensi resmi.
- Pengujian gagal hapus file riil yang disengaja membutuhkan lingkungan test terkontrol; registry diuji pada JVM/harness.
- Semua keputusan mengenai Rules, Auto Backup, dan `REVIEW_REQUIRED` tetap **dokumen usulan saja**, tidak dipasang atau dideploy.
- Belum ada bukti siap rilis, signing, atau verifikasi perangkat fisik.

Tidak ada GitHub, Git, deployment Firebase, signing produksi, atau publikasi aplikasi yang dijalankan.
