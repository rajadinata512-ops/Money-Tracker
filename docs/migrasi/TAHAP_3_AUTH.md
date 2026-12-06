# Money Tracker — Tahap 3: Autentikasi

Dokumen ini mencatat isi Tahap 3, alasan setiap keputusan, panduan Firebase
Console untuk "Lanjutkan dengan Google", dan daftar uji. Versi library
diverifikasi dari dokumentasi resmi pada 7 Desember 2026.

Status: **di-build dan diuji pada 7 Desember 2026** di HP Infinix X663B
(Android 11 / API 30). Hasil di bagian 8.

## 1. Ringkasan perubahan

| File | Status | Fungsi |
|---|---|---|
| `gradle/libs.versions.toml` | diubah | credentials 1.6.0, googleid 1.2.1 |
| `app/build.gradle.kts` | diubah | 3 dependency Google Sign-In |
| `app/src/main/keepRules/rules.keep` | diubah | Aturan R8 Credential Manager (untuk masa depan) |
| `MoneyTrackerApplication.kt` | diubah | `AppContainer(this)` |
| `AppContainer.kt` | diubah | + SessionPreferences, GoogleCredentialDataSource; − repository diagnostik |
| `MainActivity.kt` | diubah | Menampilkan `MoneyTrackerApp()` |
| `data/model/SessionUser.kt` | diubah | + `displayName`, `providerIds` |
| `data/local/SessionPreferences.kt` | baru | Penanda "HP ini pernah punya sesi" |
| `data/remote/GoogleCredentialDataSource.kt` | baru | Ambil ID token Google lewat Credential Manager |
| `data/repository/AuthRepository.kt` | diubah | Email, daftar + linking, Google + linking, reset, logout |
| `domain/AuthValidator.kt` | baru | Validasi email & password (sama dengan Flutter) |
| `domain/SessionStartPolicy.kt` | baru | Aturan pembukaan aplikasi (bug B02) |
| `utils/FirebaseErrorMapper.kt` | diubah | + error Google & kode Auth baru |
| `viewmodel/AuthUiModels.kt` | baru | AuthState, AuthUiState, BusyAction, GuestSwitchRequest, UiMessage |
| `viewmodel/AuthViewModel.kt` | baru | Logika autentikasi (padanan `AuthProvider`) |
| `ui/MoneyTrackerApp.kt` | baru | Root + gerbang autentikasi (padanan `_AuthGate`) |
| `ui/auth/LoginScreen.kt` | baru | Halaman Login/Daftar (padanan `login_screen_custom.dart`) |
| `ui/auth/AuthDialogs.kt` | baru | Dialog reset password & peringatan akun tamu |
| `ui/components/AppSnackbar.kt` | baru | Snackbar hijau/merah/netral |
| `ui/home/HomePlaceholderScreen.kt` | baru (sementara) | Info akun + logout, sampai dashboard Tahap 5 |
| `AuthValidatorTest.kt`, `SessionStartPolicyTest.kt`, `GuestSwitchRequestTest.kt` | baru | Unit test |
| `FirebaseErrorMapperTest.kt` | diubah | + 3 test |

Dihapus (layar uji sementara Tahap 1 & 2):
`ui/foundation/FirebaseCheckScreen.kt`, `ui/foundation/ThemeCheckScreen.kt`,
`viewmodel/FirebaseCheckViewModel.kt`, `data/repository/FirebaseDiagnosticsRepository.kt`.

Tema, warna, font, aset, `firestore.rules`, dan `AndroidManifest.xml` tidak diubah.

## 2. Versi library baru dan asal-usulnya

| Library | Versi | Sumber |
|---|---|---|
| `androidx.credentials:credentials` | 1.6.0 | Halaman rilis AndroidX: stabil terbaru 8 Apr 2026 (1.7.0 masih alpha) |
| `androidx.credentials:credentials-play-services-auth` | 1.6.0 | Harus sama dengan `credentials` |
| `com.google.android.libraries.identity.googleid:googleid` | 1.2.1 | Catatan rilis Google Identity: terbaru 16 Sep 2026 |

Dokumentasi Firebase masih mencontohkan credentials 1.3.0 dan googleid 1.1.1;
dipakai versi stabil yang lebih baru dengan API yang sama. Default minSdk
credentials 1.6.0 adalah 23, sedangkan project memakai 26, jadi aman.

## 3. Alur autentikasi

### 3.1 Saat aplikasi dibuka (`SessionStartPolicy`)

| Ada sesi Firebase? | Pernah punya sesi di HP ini? | Hasil |
|---|---|---|
| ya | apa saja | langsung ke dashboard (sesi disimpan otomatis oleh Firebase) |
| tidak | tidak (pemakaian pertama) | login tamu otomatis |
| tidak | ya (sudah pernah logout) | halaman Login |

- **B02 diperbaiki**: Flutter membuat akun tamu baru setiap kali tidak ada
  sesi, termasuk setelah logout. Hasilnya 12 akun anonymous yatim di audit
  Tahap 2. Penanda "pernah punya sesi" disimpan di SharedPreferences
  `money_tracker_session` (hanya true/false).
- **B03 diperbaiki**: selama login tamu otomatis berjalan status tetap
  `Loading`, jadi halaman Login tidak berkedip.
- Jika login tamu otomatis gagal (mis. offline), halaman Login tampil dengan
  Snackbar merah dan penanda tidak ditulis, jadi pembukaan berikutnya mencoba lagi.

### 3.2 Tombol di halaman Login

| Situasi | Aksi | Hasil |
|---|---|---|
| Belum login | Login (email) | `signInWithEmailAndPassword` |
| Belum login | Daftar (email) | `createUserWithEmailAndPassword` |
| Belum login | Lanjutkan dengan Google | `signInWithCredential` (akun Google baru otomatis terdaftar) |
| Belum login | Lanjutkan sebagai Tamu | `signInAnonymously` (tindakan pengguna, jadi boleh) |
| Tamu | Daftar (email) | `linkWithCredential(EmailAuthProvider)` → **UID tetap** |
| Tamu | Google, akun Google baru | `linkWithCredential(GoogleAuthProvider)` → **UID tetap** |
| Tamu | Google, akun Google sudah terdaftar | Firebase menolak linking (`ERROR_CREDENTIAL_ALREADY_IN_USE`) → dialog peringatan → jika setuju, masuk dengan `updatedCredential` |
| Tamu | Login (email) ke akun yang sudah ada | dialog peringatan DULU → jika setuju, `signInWithEmailAndPassword` |

Dialog peringatan menjelaskan bahwa transaksi tamu tersimpan di Firestore
berdasarkan UID anonymous dan tidak ikut pindah, lalu menyarankan jalan aman:
Batal → Daftar (linking). Pemindahan transaksi tamu ke akun yang sudah ada
dibuat di Tahap 8 (Profil).

### 3.3 Logout

- Konfirmasi selalu tampil. Untuk tamu, peringatannya lebih keras (bug B07)
  dan ada tombol "Daftar Akun".
- Logout memanggil `FirebaseAuth.signOut()` lalu
  `CredentialManager.clearCredentialState()` (anjuran dokumentasi Firebase),
  supaya akun Google tidak langsung terpilih otomatis berikutnya.
- Logout dijalankan lewat ViewModel, bukan dari context UI yang sudah
  ditutup (bug B08).
- Setelah logout → halaman Login, **tanpa** membuat akun tamu baru.

## 4. Keputusan desain

1. **`GetSignInWithGoogleOption`** (opsi tombol), bukan `GetGoogleIdOption`
   (lembar bawah otomatis). Menurut dokumentasi Android, opsi tombol bisa
   menampilkan semua akun, akun yang perlu autentikasi ulang, dan bisa
   menambah akun jika belum ada.
2. **Nonce tidak dipakai.** Dokumentasi menyebut nonce opsional untuk
   verifikasi di server sendiri; di sini token diverifikasi Firebase.
3. **`default_web_client_id` dicari berdasarkan nama** (`getIdentifier`),
   bukan `R.string.default_web_client_id`. Resource itu baru ada jika
   google-services.json memuat Web client. Dengan cara ini project tetap
   bisa di-build, dan jika belum dikonfigurasi pengguna mendapat pesan jelas.
4. **Tanpa logo "G" Google.** Logo resmi tidak ditulis ulang dari ingatan
   (aturan merek Google). Tombol memakai teks "Lanjutkan dengan Google".
   Logo resmi bisa ditambahkan dari halaman branding Google nanti.
5. **Status sesi berupa StateFlow di AuthRepository**, diperbarui oleh
   `AuthStateListener` dan setelah setiap operasi. Saat account linking UID
   tidak berubah, jadi listener tidak selalu terpanggil; pembaruan manual
   memastikan status "Tamu" langsung berubah menjadi akun terdaftar.
6. **Password tidak disimpan ke Bundle** (`remember`, bukan `rememberSaveable`),
   dan `GuestSwitchRequest.Email.toString()` menyembunyikan password.
7. **"Lupa Password?" memakai SlateBlue**, bukan GreyishBlue seperti Flutter.
   Alasan: GreyishBlue `#9DB2BF` di atas OffWhite `#DDE6ED` kontrasnya 1,74 : 1
   (rumus kontras WCAG), jauh di bawah batas keterbacaan teks 4,5 : 1. SlateBlue
   `#526D82` memberi 4,3 : 1 — hampir memenuhi, dan warna ini memang sudah
   dipakai Flutter untuk tautan "Daftar". Hal yang sama berlaku untuk tombol
   "Batal" di dialog.
8. **Pesan sukses reset password**: "dikirim ke ... (jika email terdaftar)".
   Dengan Email Enumeration Protection, Firebase tetap sukses walau email
   tidak terdaftar, jadi kalimat Flutter ("telah dikirim") bisa menyesatkan.

## 5. Angka dan asal-usulnya

| Nilai | Asal |
|---|---|
| Password minimal 6 | `_validatePassword` Flutter + batas Firebase (`ERROR_WEAK_PASSWORD`) |
| Padding samping 28dp, jarak header→field 40dp, Email→Password 18dp | `login_screen_custom.dart` |
| Ikon header 64dp, radius 18dp, ikon 32dp, alpha 0,12 | `_buildHeader` |
| Judul 28sp, subjudul 14sp alpha 0,6 | `_buildHeader` |
| Field & tombol radius 14dp (`AppRadius.Button`) | `_fieldDecoration`, `_buildSubmitButton` |
| Tombol utama tinggi 54dp, spinner 22dp | `_buildSubmitButton` |
| Tombol Tamu padding vertikal 14dp, border alpha 0,8 | `_buildGuestButton` |
| Dialog radius 16dp (`AppRadius.Tile`), tombol dialog radius 10dp (`AppRadius.Chip`), spinner 18dp | `_showForgotPasswordDialog` |
| UID dipendekkan 6 awal + 4 akhir | Keputusan Tahap 3: cukup untuk dicocokkan dengan Console |
| Kode error 28444 | Kode Google Play services "Developer console is not set up correctly" (SHA-1 / client ID tidak cocok) |

## 6. Panduan Firebase Console (WAJIB sebelum menguji Google)

1. Ambil SHA-1 debug: di Android Studio buka terminal project lalu jalankan
   `.\gradlew signingReport`. Cari blok `Variant: debug`, salin baris `SHA1`.
   SHA-1 adalah sidik jari publik, bukan rahasia.
2. Firebase Console → Project settings → General → Your apps → pilih app
   **com.example.moneytracker** → Add fingerprint → tempel SHA-1 → Save.
3. Security → Authentication → Sign-in method → pastikan **Google** berstatus
   Enabled (akun Google dari aplikasi Flutter menandakan provider ini pernah
   aktif). Pastikan juga Email/Password dan Anonymous tetap Enabled.
4. Kembali ke Project settings → app com.example.moneytracker → unduh ulang
   `google-services.json` → timpa `app/google-services.json`. File ini tetap
   di-ignore Git.
5. Build ulang. Jika SHA-1 belum terdaftar, tombol Google menampilkan pesan
   "Login Google belum dikonfigurasi...".

Tidak ada perubahan Firestore Security Rules di tahap ini.

## 7. Daftar uji

| No | Langkah | Harapan |
|---|---|---|
| 1 | Hapus data aplikasi (Settings → Apps → Money Tracker → Storage → Clear storage), buka aplikasi | Spinner "Menyiapkan sesi…", lalu layar sementara "Pengguna Tamu" tanpa kedip Login |
| 2 | Tutup & buka lagi | Masih tamu yang sama (UID sama), tidak ada akun baru di Console |
| 3 | Tamu → Keluar | Dialog "Keluar dari akun Tamu?" dengan 3 tombol |
| 4 | Tetap Keluar, lalu tutup & buka aplikasi | Halaman Login, BUKAN tamu baru (cek jumlah akun anonymous di Console tidak bertambah) |
| 5 | Validasi: email kosong, `user@localhost`, password 5 karakter | Pesan merah di bawah field |
| 6 | Ikon mata | Password tampil/tersembunyi |
| 7 | Login email salah | Snackbar merah "Email atau password salah." |
| 8 | Lupa Password? → kirim | Dialog tertutup, Snackbar hijau, email masuk (cek Spam) |
| 9 | Lanjutkan sebagai Tamu → Daftar Akun → daftar email baru | Snackbar hijau "Data tamu tetap tersimpan", UID SAMA dengan sebelumnya, metode "Email & password" |
| 10 | Keluar → Login dengan akun nomor 9 | Masuk, UID sama |
| 11 | Keluar → Lanjutkan dengan Google (akun Google baru) | Masuk, metode "Google" |
| 12 | Tamu → Masuk ke Akun yang Sudah Ada → login email akun lama | Dialog "Tinggalkan akun Tamu?" muncul SEBELUM login |
| 13 | Tamu → Google dengan akun Google yang sudah terdaftar | Dialog peringatan yang sama |
| 14 | Mode pesawat → Login | Snackbar merah "Tidak ada koneksi internet..." |
| 15 | Putar layar saat di halaman Login | Email & mode tetap; password dikosongkan (disengaja) |
| 16 | `.\gradlew testDebugUnitTest` | 28 test lulus (12 lama + 16 baru) |

## 8. Hasil uji (7 Desember 2026)

Perangkat: Infinix X663B, Android 11 (API 30), lewat Running Devices.

| Uji | Hasil |
|---|---|
| Build + unit test (`assembleDebug testDebugUnitTest --rerun`) | BUILD SUCCESSFUL |
| Pembukaan dengan sesi tersimpan | Akun tamu Tahap 2 (UID M2mJ12…p212) dipulihkan, tidak ada tamu baru |
| Dialog keluar tamu (3 tombol) | Lulus |
| L9: tamu daftar dengan email yang sudah terdaftar | Snackbar merah "Email sudah terdaftar.", tetap tamu |
| L2: tamu daftar email baru (alias Gmail) | Lulus, UID tetap M2mJ12…p212, metode "Email & password" |
| Logout → buka ulang aplikasi | Halaman Login, tidak ada tamu baru (B02) |
| Validasi email/password, ikon mata, password salah | Lulus |
| L3: login ulang dengan email L2 | Lulus, UID tetap sama |
| Dialog reset password (validasi + kirim) | Lulus |
| Mode pesawat | Snackbar merah "Tidak ada koneksi internet…", tidak crash |
| Putar layar | Tampilan landscape tetap rapi |
| L4: Lanjutkan sebagai Tamu | Tamu baru dengan UID baru |
| Google (awal) | Gagal diam-diam → diperbaiki revisi 2 & 3 (bagian 11) |
| Google dari halaman Login | "Berhasil masuk dengan Google.", metode "Email & password + Google" |
| L6–L8: tamu → akun Google yang sudah terdaftar | Dilaporkan lulus |
| L5: link tamu ke akun Google baru | Opsional (butuh akun Google yang belum pernah dipakai) |

## 9. Catatan untuk tahap berikutnya

- Tahap 4: TransactionRepository memakai `AuthRepository.session` untuk UID,
  dan listener transaksi dihentikan saat UID berubah/logout (bug B14).
- Tahap 5: `HomePlaceholderScreen` diganti dashboard asli.
- Tahap 8: info akun pindah ke bottom sheet profil; tambah pemindahan
  transaksi tamu ke akun yang sudah ada (lanjutan B05).
- Bug Flutter yang dibereskan lebih awal di tahap ini: B02, B03, B04, B07,
  B08, B09, B10, dan teks B06 (versi sementara).

## 10. Revisi setelah audit (7 Desember 2026)

Audit independen meminta pemeriksaan ulang. Hasil:

| Poin | Hasil | Tindakan |
|---|---|---|
| Manifest `android:name=".MoneyTrackerApplication"` | sudah ada sejak Tahap 2 | tidak diubah |
| Izin INTERNET | eksplisit di manifest + ikut dari library Firebase lewat manifest merger | tidak diubah |
| Referensi ke file diagnostik yang dihapus | tidak ada (dicek dengan pencarian teks) | — |
| `updatedCredential` bisa `null` | sebelumnya `?: throw e` (aman tapi pesannya tidak tepat) | dibedakan per kode error; lihat bawah |
| Linking gagal menghapus sesi tamu? | tidak: tidak ada `signOut`, dan Firebase tidak mengubah `currentUser` saat gagal | dicatat di KDoc |
| Password tersimpan permanen? | tidak: `remember` (bukan saveable), hanya di memori ViewModel, `toString()` disamarkan | dicatat di KDoc + test |
| `pendingGuestSwitch` dibersihkan saat sesi berubah / logout | sebelumnya hanya saat Batal/Tetap Masuk | diperbaiki |

Perubahan kode:

1. `AuthRepository.signInWithGoogle`: saat linking gagal dengan
   `FirebaseAuthUserCollisionException`:
   - `ERROR_CREDENTIAL_ALREADY_IN_USE` → `NeedsGuestSwitch` dengan
     `updatedCredential`, atau credential Google asal jika `null`. Tetap HANYA
     dipakai setelah pengguna menekan "Tetap Masuk".
   - Kode lain (mis. `ERROR_EMAIL_ALREADY_IN_USE`) → dilempar ulang; ViewModel
     menampilkan pesan dan TIDAK pindah akun.
2. `GuestSwitchRequest` menyimpan `guestUid` dan punya `isStillValidFor(user)`.
   ViewModel membuang permintaan (beserta password/credential) jika sesi
   berubah, saat logout, dan memeriksa ulang sebelum "Tetap Masuk" dijalankan.
3. `toSessionUser()` mengambil email/nama dari `providerData` jika field utama
   kosong (berguna setelah tamu di-link ke Google).
4. Test baru `GuestSwitchRequestTest` (3 test).

Rencana Tahap 8 (pemindahan transaksi tamu ke akun yang sudah ada) tetap,
tanpa melonggarkan Security Rules: data tamu dibaca SAAT MASIH login sebagai
tamu (hanya UID sendiri), lalu ditulis setelah login ke akun tujuan (juga
hanya UID sendiri). Tidak ada akses antar-UID.

### Skenario uji account linking (UID harus tetap)

Sebelum mulai: buka Firebase Console → Authentication → Users.

| No | Langkah | Cek di HP | Cek di Console |
|---|---|---|---|
| L1 | Clear storage → buka app | "Pengguna Tamu", catat UID (6 awal…4 akhir) | Ada baris baru tanpa Identifier, provider anonymous, UID cocok |
| L2 | Daftar Akun (data tamu ikut) → email BARU + password 6+ karakter | Snackbar hijau "Data tamu tetap tersimpan", UID SAMA dengan L1, metode "Email & password" | Baris yang SAMA kini punya Identifier email; jumlah user tidak bertambah |
| L3 | Keluar → Login dengan email L2 | UID tetap sama dengan L1 | — |
| L4 | Keluar → Lanjutkan sebagai Tamu → catat UID tamu baru | "Pengguna Tamu", UID berbeda dari L1 | Ada 1 baris anonymous baru |
| L5 | Daftar Akun → Lanjutkan dengan Google → pilih akun Google yang BELUM pernah dipakai di project ini | Snackbar "Akun Google terhubung…", UID SAMA dengan L4, metode "Google" | Baris L4 kini punya provider Google |
| L6 | Keluar → Lanjutkan sebagai Tamu → Masuk ke Akun yang Sudah Ada → Google → pilih akun Google dari L5 | Dialog "Tinggalkan akun Tamu?" muncul, BELUM pindah | — |
| L7 | Pada L6 tekan Batal | Tetap tamu, UID tamu tidak berubah | — |
| L8 | Ulangi L6, tekan Tetap Masuk | UID = UID L4/L5 | — |
| L9 | Tamu → Daftar Akun → email yang SUDAH terdaftar (email L2) | Snackbar merah "Email sudah terdaftar.", tetap tamu dengan UID sama | Tidak ada perubahan |
| L10 | Tamu → Daftar Akun → Google → tekan Back di lembar pilih akun | Tidak ada pesan error, tombol aktif lagi, tetap tamu | — |

## 11. Revisi 2: tombol Google "tidak merespons" (7 Desember 2026)

Gejala di HP uji (Infinix, Android 11 / API 30): tombol "Lanjutkan dengan
Google" tidak menampilkan apa pun. Logcat hanya menunjukkan Activity milik
aplikasi dibuka-tutup (log sistem `[LUCID]` XOS), tanpa pesan error.

Penyebab di kode: `GetCredentialCancellationException` selalu dianggap
"pengguna menekan Back" lalu diam. Padahal panduan troubleshooting Credential
Manager menyebut pengecualian ini juga bisa muncul jika akun Google di
perangkat belum diatur dengan benar, dan ada laporan nyata
"GetCredentialCancellationException: [16] Account reauth failed".

Perbaikan:
1. `GoogleCredentialDataSource`: setiap `GetCredentialException` dicatat ke
   Logcat (tag `MoneyTrackerAuth`, hanya nama kelas + pesan, tanpa token/email).
   Pembatalan yang pesannya berisi `28444`, "Developer console", atau
   "reauth" diteruskan sebagai error, bukan dianggap batal.
2. `FirebaseErrorMapper`: `isGoogleSetupProblem()` + pesan baru untuk
   "reauth" dan "dibatalkan".
3. `AuthViewModel`: pembatalan murni menampilkan Snackbar netral
   "Login Google dibatalkan.".
4. `LoginScreen`: tombol Google/Tamu tampak pudar (alpha 0,4) saat nonaktif.
5. Test baru: 2 test di `FirebaseErrorMapperTest` (total 28).

Penyebab sebenarnya (ditemukan setelah revisi 2 menampilkan error): pesan
Credential Manager `[16] Account reauth failed`. SHA-1 debug
`FD:F4:...:C8:25` ternyata hanya terdaftar di app Flutter lama
`com.example.money_tracker`, belum di app `com.example.moneytracker`.
Akibatnya `google-services.json` tidak memuat Android OAuth client
(`client_type 1`) untuk app baru. Setelah SHA-1 ditambahkan ke app yang
benar dan file diunduh ulang (lalu benar-benar menimpa `app/google-services.json`,
bukan tersimpan sebagai `google-services (2).json`), login Google berhasil.

Revisi 3: teks `MSG_GOOGLE_REAUTH` diganti agar menyebut SHA-1 lebih dulu.
