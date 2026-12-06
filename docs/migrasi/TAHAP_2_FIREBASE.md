# Money Tracker — Tahap 2: Integrasi Firebase

Dokumen ini mencatat apa yang dibuat pada Tahap 2, alasan setiap keputusan,
panduan Firebase Console, dan cara pengujiannya. Versi library diverifikasi
dari dokumentasi resmi Firebase pada 6 Desember 2026.

## 1. Ringkasan perubahan

| File | Status | Fungsi |
|---|---|---|
| `gradle/libs.versions.toml` | diubah | Versi google-services 4.6.0, Firebase BoM 35.2.0, coroutines 1.11.0 |
| `build.gradle.kts` (root) | diubah | Mendaftarkan plugin google-services (`apply false`) |
| `app/build.gradle.kts` | diubah | Memasang plugin google-services + firebase-auth, firebase-firestore, coroutines-play-services |
| `app/src/main/AndroidManifest.xml` | diubah | Izin INTERNET & ACCESS_NETWORK_STATE, `android:name=".MoneyTrackerApplication"` |
| `.gitignore` | diubah | Abaikan `google-services.json`, `firebase-appcheck.json`, log Firebase CLI |
| `MoneyTrackerApplication.kt` | baru | Kelas Application, menyimpan AppContainer |
| `AppContainer.kt` | baru | Dependency manual: instance Firebase + repository |
| `data/model/SessionUser.kt` | baru | Model pengguna login (lepas dari kelas Firebase) |
| `data/remote/FirestorePaths.kt` | baru | Nama koleksi & field Firestore (sama dengan Flutter) |
| `data/repository/AuthRepository.kt` | baru | Pantau sesi + login tamu (diperluas di Tahap 3) |
| `data/repository/FirebaseDiagnosticsRepository.kt` | baru (sementara) | Info project + uji BACA Firestore |
| `utils/FirebaseErrorMapper.kt` | baru | Pesan error Firebase dalam Bahasa Indonesia |
| `viewmodel/FirebaseCheckViewModel.kt` | baru (sementara) | State layar uji (StateFlow) |
| `ui/foundation/FirebaseCheckScreen.kt` | baru (sementara) | Layar uji koneksi Firebase |
| `MainActivity.kt` | diubah | Menampilkan FirebaseCheckScreen |
| `firestore.rules` | baru | Rules aman (perbaikan bug B01), TIDAK ter-deploy otomatis |
| `FirebaseErrorMapperTest.kt`, `FirestorePathsTest.kt` | baru | Unit test tanpa Firebase |

Tidak ada file Tahap 1 (tema, warna, font, aset) yang diubah selain `MainActivity.kt`.

## 2. Keputusan & alasannya

0. **Revisi Kotlin 2.2.10 -> 2.4.21.** Build pertama gagal di `:app:compileDebugKotlin`
   dengan pesan: `firebase-auth-25.0.0-api.jar ... Module was compiled with an incompatible
   version of Kotlin. The binary version of its metadata is 2.4.0, expected version is 2.2.0.`
   Firebase BoM 35.2.0 membutuhkan compiler yang bisa membaca metadata Kotlin 2.4, sehingga
   versi `kotlin` di `libs.versions.toml` dinaikkan ke 2.4.21 (rilis stabil terbaru). AGP 9
   menyelaraskan Kotlin Gradle Plugin ke versi plugin `kotlin-compose` secara otomatis.

1. **`FirebaseAuth.getInstance()` / `FirebaseFirestore.getInstance()`** dipakai, bukan
   `Firebase.auth`. Keduanya setara, tetapi bentuk `getInstance()` tidak bergantung pada
   import ekstensi Kotlin sehingga lebih kecil risiko salah import.
2. **Uji Firestore hanya membaca** (`Source.SERVER`, maksimal 20 dokumen). Tidak ada data
   uji yang ditulis ke database produksi. Uji tulis dilakukan di Tahap 4.
3. **Uji Authentication memakai login tamu** dan tidak membuat akun baru bila sesi sudah
   ada, agar pengujian berulang tidak menumpuk akun tamu.
4. **`firestore.rules` tidak di-deploy oleh kode.** Pemilik project yang memutuskan dan
   menempelkannya di Console.
5. **`google-services.json` tidak di-commit.** File ini bukan password, tetapi berisi API
   key & project ID; GitHub secret scanning akan memberi peringatan bila repo publik.
6. **`firebase-appcheck.json` wajib diabaikan Git.** Plugin google-services 4.6.0 dapat
   menyuntikkan token debug App Check dari file ini; token tersebut rahasia.

## 3. Panduan Firebase Console

### A. Buka project
1. Buka https://console.firebase.google.com dengan akun Google yang dulu dipakai untuk
   aplikasi Flutter.
2. Jika project lama terlihat, buka. Pastikan itu project yang benar: ikon roda gigi →
   **Project settings** → **General** → bagian **Your apps** harus memuat aplikasi Android
   `com.example.money_tracker` (aplikasi Flutter).
3. Jika project lama tidak ada atau tidak bisa diakses: **Create a project** baru. Akibatnya
   akun & transaksi lama tidak ikut (database baru kosong).

### B. Daftarkan aplikasi Android baru
1. **Project settings** → **General** → **Your apps** → **Add app** → ikon **Android**.
2. **Android package name**: `com.example.moneytracker` (tanpa garis bawah). Asal: nilai
   `applicationId` di `app/build.gradle.kts`. Berbeda dengan Flutter
   (`com.example.money_tracker`), karena itu harus didaftarkan sebagai app baru.
3. **App nickname**: `Money Tracker Android`.
4. **Debug signing certificate SHA-1**: isi (lihat bagian C). Tidak wajib untuk
   Email/Password & Anonymous, tetapi dibutuhkan untuk App Check di Tahap 7.
5. Klik **Register app** → **Download google-services.json**.
6. Lewati langkah "Add Firebase SDK" di wizard (sudah dikerjakan oleh kode Tahap 2) →
   **Continue to console**.

### C. Ambil sidik jari (fingerprint) debug
Di Terminal Android Studio:
```
.\gradlew signingReport
```
Cari blok `Variant: debug`, salin nilai `SHA1` dan `SHA-256`. Tambahkan keduanya di
**Project settings** → **Your apps** → app `com.example.moneytracker` → **Add fingerprint**.
Sidik jari ini bukan rahasia (berasal dari sertifikat debug publik di laptop).

### D. Pasang google-services.json
1. Salin file ke `C:\Users\User\AndroidStudioProjects\MoneyTracker\app\google-services.json`.
2. Di Android Studio ubah tampilan panel dari **Android** ke **Project**, pastikan file berada
   di dalam folder `app`, sejajar dengan `build.gradle.kts` modul app.
3. Buka file itu dan pastikan ada `"package_name": "com.example.moneytracker"`. Jika project
   punya beberapa aplikasi Android, file boleh berisi beberapa `client`; plugin memilih yang
   cocok dengan applicationId.
4. Jangan kirim isi file ini ke chat atau repo publik.

### E. Authentication
1. Menu **Authentication** (di grup **Security** / **Build**, tergantung tampilan Console) →
   **Get started** bila belum pernah diaktifkan.
2. Tab **Sign-in method**:
   - **Email/Password** → aktifkan sakelar pertama → **Save**. Biarkan "Email link
     (passwordless sign-in)" mati.
   - **Anonymous** → aktifkan → **Save**.
3. Tab **Users**: akun lama dari aplikasi Flutter tampil di sini. Jangan dihapus.
4. Jangan mengaktifkan pembersihan otomatis akun anonymous (fitur Identity Platform):
   akun tamu berumur lebih dari 30 hari akan terhapus dan data tamunya tidak bisa diakses lagi.

### F. Cloud Firestore
1. Menu **Firestore Database**.
2. Jika database sudah ada (project lama): JANGAN membuat ulang. Tab **Data** seharusnya
   menampilkan koleksi `users`. Jangan mengubah atau menghapus data.
3. Jika belum ada: **Create database** → pilih lokasi (mis. `asia-southeast2` Jakarta;
   lokasi tidak bisa diubah kemudian) → pilih **production mode**. Jangan memilih test mode,
   karena test mode mengizinkan siapa pun membaca dan menimpa data.
4. Tab **Rules**: catat rules yang sedang aktif. Bandingkan dengan `firestore.rules` di repo.
   Publikasikan rules baru hanya setelah Anda setuju (lihat bagian 4).

## 4. Uji rules di Rules Playground (sebelum Publish)
Tab **Rules** → tempel isi `firestore.rules` (jangan Publish dulu) → buka **Rules Playground**.
Gunakan UID contoh `UID_A` dan `UID_B`.

| No | Simulasi | Path | Auth | Data | Hasil benar |
|---|---|---|---|---|---|
| 1 | get | `/users/UID_A/transactions/t1` | UID_A | – | Allow |
| 2 | get | `/users/UID_A/transactions/t1` | UID_B | – | Deny |
| 3 | get | `/users/UID_A/transactions/t1` | tidak login | – | Deny |
| 4 | create | `/users/UID_A/transactions/t1` | UID_A | title "Makan siang", amount 15000, date (timestamp), type "expense", category "Makanan" | Allow |
| 5 | create | sama | UID_A | seperti no. 4 tetapi type "transfer" | Deny |
| 6 | create | sama | UID_A | seperti no. 4 ditambah field `note` | Deny |
| 7 | create | sama | UID_A | seperti no. 4 tetapi amount 0 | Deny |
| 8 | create | sama | UID_B | seperti no. 4 | Deny |

Jika kedelapan hasil sesuai, rules aman untuk di-Publish.

## 5. Persiapan keamanan Gemini (Tahap 7)
- Firebase menegakkan App Check untuk Firebase AI Logic di semua project sejak
  2 November 2026, jadi Tahap 7 akan memasang App Check.
- Sidik jari SHA-256 debug sudah didaftarkan (bagian C).
- Tidak ada Gemini API key di kode, `strings.xml`, BuildConfig, maupun repo.
- `firebase-appcheck.json` (token debug App Check) sudah masuk `.gitignore`.

## 6. Hal yang belum terverifikasi
- Build Tahap 2 belum diuji oleh Claude; hasilnya menunggu Android Studio pengguna.
- Nama menu Firebase Console bisa sedikit berbeda dari panduan ini bila tampilan
  Console diperbarui; gunakan kotak pencarian Console bila menu tidak ditemukan.

## 7. Hasil pengujian & temuan di project Firebase (7 Desember 2026)

Pengujian di HP Infinix (Android 11 / API 30) memakai layar FirebaseCheckScreen:

| Uji | Hasil |
|---|---|
| Konfigurasi | Project ID `money-tracker-bcc30`, app Android baru `com.example.moneytracker` terdaftar di project yang sama dengan app Flutter |
| Authentication (login tamu) | Berhasil; 1 akun anonymous baru muncul di Console, menekan tombol lagi tidak membuat akun kedua |
| Firestore (baca dari server) | Awalnya `PERMISSION_DENIED`; berhasil setelah rules baru di-Publish |

Temuan:
1. **Rules yang aktif sebelumnya adalah rules "test mode" yang kedaluwarsa** —
   `allow read, write: if request.time < timestamp.date(2026, 9, 27);` pada semua dokumen.
   Sejak 27 September 2026 semua akses ditolak, termasuk dari aplikasi Flutter lama.
   `firestore.rules` versi Flutter ternyata tidak pernah dipublikasikan.
2. **Catatan keamanan:** dari ±28 Agustus sampai 27 September 2026 database terbuka untuk
   siapa pun yang mengetahui project ID (baca/tulis/hapus). Tidak dapat dipastikan apakah
   pernah disalahgunakan.
3. Rules baru (`firestore.rules` repo) dipublikasikan oleh pemilik project melalui Console
   pada 7 Desember 2026. Cadangan rules lama disimpan secara lokal oleh pemilik project.
4. Authentication berisi 18 akun: 13 anonymous (12 akun lama 28 Agustus – 2 September 2026,
   bukti bug B02), 2 Email/Password, 2 Google, 1 Google + Email. Login Google tidak ada di
   source Flutter yang dirujuk; perlu keputusan apakah ditambahkan pada Tahap 3.
5. Build pertama gagal karena firebase-auth 25.0.0 memakai metadata Kotlin 2.4.0; diperbaiki
   dengan menaikkan Kotlin ke 2.4.21 (lihat bagian 2, poin 0).
