# Money Tracker — Tahap 8: Profil & Pemindahan Transaksi Tamu

Status (12 Desember 2026, **Audit Akhir Tahap 8 — patch terarah**):
- **Belum build/test di Android Studio, Firebase sungguhan, atau HP.** Arsip
  yang tersedia adalah ZIP *patch* Tahap 8, bukan proyek Android lengkap;
  tidak ada `gradlew`/`build.gradle` untuk menjalankan Gradle di sini.
- **131 dari 131 unit test Tahap 8 lulus dalam kompilasi/jalankan JVM lokal**
  (`kotlinc` 1.9.0 + coroutines core; *test harness* memakai shim JUnit,
  `runTest`, model transaksi, dan validasi). Ini **bukan** pengganti Gradle,
  Android Keystore asli, Firebase, atau uji Compose/HP.
- Cakupan yang dieksekusi: `GuestTransferPlanTest` 9,
  `GuestTransferManagerTest` 48, `GuestTransferStoreTest` 25,
  `GuestTransferUiPolicyTest` 16, `GuestWriteBatchCoordinatorTest` 10,
  `GuestSafeWriteCoordinatorTest` 13, `GuestSnapshotReadPolicyTest` 4,
  `PendingTransferRecheckGateTest` 6. Semua 103 metode lama dipertahankan;
  dua uji pemulihan email lama kini harus memasok bukti `emailVerified=true`.
  Hasil tes lama Tahap 1–7 **tidak** dijalankan ulang dalam audit ini.
- Tahap 7 tetap menunggu build/unit test/scan struk di perangkat nyata;
  perubahan Final Complete tidak mengubah Gradle atau fitur Tahap 1–7.

## 0. Final fix (audit Tahap 8)

| No | Temuan | Valid? | Perbaikan |
|---|---|---|---|
| 1 | Salinan transaksi tamu hanya di memori: aplikasi tertutup setelah login = hilang | **Ya** | Salinan disimpan **terenkripsi** (AES-256-GCM, kunci Android Keystore) di penyimpanan internal SEBELUM pindah akun; dilanjutkan saat aplikasi dibuka lagi oleh akun tujuan (bagian 2a) |
| 2 | Timeout dianggap berhasil & snapshot dibuang | **Ya** (`writeToAccount` mengembalikan `false`, ViewModel tetap menampilkan "disalin") | Hasil dibedakan: `Confirmed` / `NotConfirmed` / `Failed(confirmedItems)`. Hanya `Confirmed` yang menghapus salinan dan menampilkan "sudah tersalin". Batch berhasil tidak disebut gagal |
| 3 | Baca Firestore: semua Exception -> cache | **Ya** | Audit sebelum ini hanya mengalihkan kesalahan sementara ke cache. **Audit Akhir menggantinya dengan Source.SERVER wajib**, tanpa fallback cache; metadata pending writes harus bersih. Gagal berarti tetap di Tamu. |
| 4 | `displayName` kosong/spasi -> judul profil kosong | **Ya** | `ProfileLabels.accountTitle`: nama tidak kosong -> email -> "-"; tamu "Pengguna Tamu" |

## 0b. Final polish (audit keamanan transfer)

| No | Temuan | Valid? | Perbaikan |
|---|---|---|---|
| 1 | Semua kegagalan baca dianggap "tidak bisa dipulihkan" -> file dihapus | **Ya** (gangguan I/O / Keystore sesaat menghapus salinan) | Hasil bertipe `StoreLoadResult`: `Missing` / `Found` / `Unavailable(IO \| KEYSTORE)` / `Corrupted(AUTHENTICATION_FAILED \| BAD_FORMAT \| KEY_LOST, deleted)`. Bahkan `Corrupted` **tidak dihapus otomatis** (`deleted=false`), hanya dihapus jika disetujui pengguna. Dekripsi tidak pernah membuat kunci baru |
| 2 | `pendingFor` / `prepare` menelan error | **Ya** | `pendingFor` -> `PendingTransferLookup` (None / Found / Unavailable / Corrupted / UnidentifiedLocal / CleanupFailed), pesan "coba lagi" atau "rusak". `prepare` -> `ExistingUnreadable` bila salinan lama tidak terbaca: TIDAK ditimpa |
| 3 | Hasil `bindTarget` diabaikan; resume tetap jalan | **Ya** | `GuestTransferBindResult` (Bound / SaveFailed / Unavailable / Corrupted / NotForThisAccount). Resume hanya setelah `Bound`; `resume` sendiri menolak dengan `NothingPending` bila UID tujuan belum tersimpan. Gagal -> dialog `BIND_FAILED`, Coba Lagi mengikat ulang (UID tamu asal disimpan di memori ViewModel). Salinan tamu lain tidak pernah diikat |
| 4 | Penggantian file tidak atomik | **Ya** | Enkripsi dulu -> tulis penuh `pending.bin.tmp` (folder sama) + `fsync` -> `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)` (java.nio, API 26). File lama tidak pernah dihapus dulu; gagal -> temp dicoba dibersihkan, kegagalannya dilaporkan, file lama utuh; sistem file tanpa rename atomik -> gagal (bukan cara tidak aman) |
| 5 | `clear()` / `discard()` tidak memeriksa hasil hapus; peringatan Buang tidak jujur soal antrean Firestore; batch terus dikirim setelah timeout | **Ya** | `clear()` -> `Boolean` terverifikasi; `discard()` -> `Discarded` / `NotAllowed` / `Unavailable` / `DeleteFailed`; gagal = dialog tetap terbuka, tanpa pesan sukses. Teks Buang menyebut antrean Firestore. Setelah satu batch lewat batas waktu, batch berikutnya TIDAK dikirim. Tidak ada "pembatalan Firestore" yang dikarang: SDK memang tidak menyediakannya |

## 0c. Final Complete (audit terakhir, perubahan terarah)

| Temuan | Penyelesaian |
|---|---|
| Google tanpa email | **Masuk & Salin dilarang sebelum login**, baik di dialog maupun `prepare()`. Firebase UID belum diketahui sebelum login; `targetLabel` bukan identitas. Tidak menyimpulkan UID dari nama akun atau token yang belum diverifikasi. **Tetap Masuk** tanpa salin masih diizinkan setelah peringatan. |
| Transfer versi lama tanpa `targetUid` dan `targetEmail` | Tidak pernah diikat atau ditampilkan isinya kepada akun lain. UI memperlihatkan **status generik**; pengguna bisa memilih Hapus file lokal hanya setelah dialog peringatan kedua. Penghapusan ini tidak melakukan operasi Firestore. Snapshot dengan UID tujuan diketahui tetap hanya dapat dibuang oleh UID itu. |
| Hapus `pending.bin` dan `pending.bin.tmp` | `clear()` memeriksa **keduanya**, termasuk sisa setelah `save()` gagal. Jika salah satu tertinggal, kembalikan `false` dan laporkan. Jika hanya `.tmp` tertinggal, `load()` memberi `StrayTemp` agar tidak dianggap kosong. |
| Keystore permanen vs sementara | `KeyLost` -> `StoreSaveResult.PermanentFailure(KEY_LOST)`; `KeystoreUnavailable` -> kegagalan sementara. Jika `pending.bin` atau `.tmp` ada, enkripsi **wajib** memakai kunci lama, tidak membuat kunci baru. File rusak/key hilang **tidak dihapus otomatis**. |
| `cancelBeforeLogin()` dan `pendingFor()` | Keduanya memeriksa hasil `clear()`. Jika gagal, kembalikan hasil `DeleteFailed` atau `CleanupFailed`, sehingga pembersihan dapat dicoba ulang. Tidak ada penghapusan ketika UID berbeda/Keystore sedang terganggu. |
| Progres Firestore saat sesi berubah | `GuestWriteBatchCoordinator` memeriksa sesi dan menangani **pembuatan, set, commit, await** per batch. `SessionChanged(confirmedItems, total)` menjaga angka konfirmasi sebelumnya, tidak dilaporkan sukses. `CancellationException` diteruskan, snapshot tetap ada, ID lama digunakan saat retry. |
| Dokumentasi dan pengujian | Bagian 8 bernomor urut; jumlah tes dihitung dari metode `@Test`; uji manual Google tanpa email, file temp, perubahan sesi, dan izin hapus ditambah. Tidak mengklaim ada uji HP. |

## 0d. Audit Akhir Tahap 8 — empat temuan perlindungan data (patch ini)

1. **Create-if-absent, bukan set ulang.** `GuestTransferRepository.writeSafely()` memakai
   `FirebaseFirestore.runTransaction` yang membaca semua target ID dari server
   sebelum menulis dokumen yang **belum ada**; transaksi diulang otomatis oleh
   Firestore jika dokumen yang dibaca berubah bersamaan. ID yang sudah ada,
   walau isinya sama, menjadi `conflictIds` dan tidak ditimpa. Tidak ada
   `SetOptions.merge()` dan tidak ada perubahan schema/rules.
2. **WAL + checkpoint persisten.** `GuestTransferCodec` v2 mencatat himpunan
   `attemptedIds` **sebelum** transaksi dikirim, lalu `confirmedIds` dan
   `conflictIds` hanya setelah transaksi sukses dan checkpoint berhasil
   disimpan dalam `pending.bin` terenkripsi melalui atomic replacement.
   Codec v1 tetap dapat dibaca. **Record v1 yang UID-nya sudah terikat
   dianggap attempted seluruhnya** karena riwayat batch sebelumnya tidak
   bisa dibuktikan. Dengan demikian transaksi yang telah dihapus pengguna
   tidak dibangkitkan lagi. Record v1 yang *belum* terikat tetap aman untuk
   diproses setelah UID diverifikasi karena versi lama belum menulis sebelum
   UID diikat. Hanya ID yang belum pernah dicoba yang dapat dikirim. ID confirmed tidak dikirim ulang ketika
   pengguna sudah mengedit/menghapusnya. Bila app mati setelah commit namun
   sebelum konfirmasi lokal, ID masuk kategori **uncertain** dan **tidak
   dibuat ulang otomatis**, sehingga penghapusan pengguna tidak dihidupkan
   lagi. Konflik/uncertain memunculkan `REVIEW_REQUIRED`, **bukan sukses**.
   Akibatnya, pada kondisi ambigu mungkin perlu peninjauan manual: untuk
   membedakan commit yang tidak pernah terjadi dari commit yang selesai lalu
   dihapus diperlukan tombstone/jurnal server terpisah dan persetujuan aturan
   keamanan, yang memang **tidak ditambahkan** pada patch ini.
3. **Pemulihan pascalogin dan pemrosesan busy.** `PendingTransferRecheckGate`
   menyimpan permintaan cek jika `uiState.busy` aktif, lalu memeriksa ulang
   setelah `runAction` selesai. Generasi sesi lama tidak boleh mengubah UI
   sesi baru, dialog ganda dicegah. Tombol **Periksa Transfer Tamu Tertunda**
   ada di lembar Akun untuk cek ulang setelah memilih Nanti. `retry` pada
   record `targetUid=null` harus melakukan lookup/bind lebih dahulu; tidak
   menganggap `NothingPending` sebagai bukti file tidak ada.
4. **Identitas terverifikasi.** `targetUid` yang telah tersimpan tetap bukti
   utama. Jika UID belum ada, saat proses login MASIH AKTIF hanya hasil
   autentikasi yang baru berhasil (dengan UID/guest asal + email cocok)
   boleh mengikat. **Setelah process death**, kecocokan email saja **tidak
   cukup**: Firebase user UID harus cocok dengan sesi sekarang,
   `isEmailVerified=true`, email saat ini sesuai, dan bukan anonymous.
   Email belum verified menghasilkan status `IDENTITY_UNVERIFIED` dan snapshot
   tetap tersimpan tanpa membuka isi. Klik **Periksa Verifikasi** mencoba
   `FirebaseUser.reload()` ketika online. Provider Google UID (`sub`) yang
   belum tersedia sebagai bukti tervalidasi sebelum login tidak digunakan.
5. **Hanya data lengkap server.** Tunggu `waitForPendingWrites().await()`
   berhasil (maksimal 10 detik), kemudian baca hanya `Source.SERVER`.
   Tolak `metadata.isFromCache=true` atau `metadata.hasPendingWrites()=true`. Cache kosong atau sebagian **bukan
   bukti transaksi kosong**. Jika server offline / antrean lokal belum sync,
   Masuk & Salin **dibatalkan sebelum pindah UID**; Masuk tanpa Salin tetap
   pilihan sadar dengan peringatan. Bahkan angka 0 di dashboard **tidak
   menyembunyikan pilihan Salin** karena bisa berasal dari cache. Pengembalian
   sukses `Task<Void>` adalah `null`, jadi hasil `waitForPendingWrites()`
   dibungkus Boolean non-null agar tidak salah dianggap timeout.
6. **Transfer sekarang memerlukan internet.** Firestore `runTransaction`
   tidak mendukung penulisan offline. Timeout dapat meninggalkan Task yang
   sedang berjalan; WAL mencegah pengiriman ulang otomatis dan UI meminta
   pemeriksaan manual. `GuestWriteBatchCoordinator` lama tetap dipertahankan
   untuk kesesuaian dengan 10 unit test, tetapi jalur produksi memakai
   `GuestSafeWriteCoordinator`.

**Validasi yang sudah dilakukan:** 131/131 unit test pada harness Kotlin/JVM
lokal, kompilasi sintaks ViewModel dan repository dengan stub. **Belum ada
build Android Studio, uji Firebase Emulator, uji HP, ataupun uji integrasi
Firestore/Security Rules asli.** Tidak ada perubahan Gradle, dependency,
Security Rules, Firebase Auth, ataupun fitur Tahap 1–7.

**Identitas Google tanpa email.** Google ID token secara konseptual mempunyai
`sub` (subject provider yang stabil), tetapi alur `GuestSwitchRequest.Google`
yang tersedia hanya menyediakan `AuthCredential` dan email opsional sebelum
Firebase login. Tanpa mekanisme terpisah untuk **memverifikasi** subject
secara kriptografis serta mengikatnya kembali ke Firebase UID tujuan setelah
login, `sub`, label, nama, atau UID dugaan **tidak boleh** dipakai untuk
menetapkan pemilik transfer. Final Complete memilih *fail closed*: tidak
memulai salinan saat email kosong. Jika email ada, `bindTarget()` juga
memeriksa email yang berasal dari sesi Firebase Auth **setelah** login dan
menolak ketidakcocokan. Snapshot yang sudah memiliki `targetUid` tetap
menggunakan pencocokan UID persis saat dipulihkan.

Keputusan tampilan (dialog/pesan) dipindah ke `GuestTransferUiPolicy`
(Kotlin murni) supaya bisa diuji; `AuthViewModel` hanya menerapkannya.

Dialog "Transaksi tamu belum tersalin" (versi awal) diganti
`PendingGuestTransferDialog`: Coba Lagi / Lanjutkan, Nanti, Buang (dengan
peringatan kedua).

Cakupan (Tahap 1: F13, bug B05; Tahap 3 bagian 9): lembar profil final dan
**penyalinan transaksi tamu ke akun yang SUDAH terdaftar**. B06, B07, B08
sudah diperbaiki sejak Tahap 3–5 (lihat bagian 5).

## 1. Masalah B05

Tamu yang masuk ke akun yang sudah terdaftar (email atau Google) berganti
UID. Transaksi tamu tersimpan di `users/{uidTamu}/transactions`, jadi tidak
terlihat lagi, dan akun tamu (anonymous) tidak bisa dibuka kembali.
Tahap 3 baru memberi peringatan; Tahap 8 menambahkan pilihan menyalin.

## 2. Alur baru

```
Tamu -> Login ke akun yang sudah ada (email / Google)
  -> dialog "Tinggalkan akun Tamu?"
       [x] Salin N transaksi tamu ke akun ini   (dicentang otomatis)
       [Batal]  [Masuk & Salin]   (jika tidak dicentang: [Tetap Masuk])
  -> 1. BACA transaksi tamu (masih login sebagai tamu) lalu SIMPAN TERENKRIPSI
        server tidak tersedia / data cache / ada pending writes -> tetap tamu
        izin ditolak -> "Akses ke transaksi tamu ditolak server…" tetap tamu
        gagal simpan -> "Salinan … gagal disimpan aman di HP…" tetap tamu
        masih ada penyalinan lain yang tertunda -> ditolak (lihat 2a)
  -> 2. MASUK ke akun tujuan
        gagal -> pesan error login; sisa persiapan tamu dibersihkan hanya jika
                 UID tamu cocok; keberhasilan hapus kedua file dicek & gagal dilaporkan
  -> 3. CATAT UID tujuan, checkpoint WAL attempted, Firestore transaction (≤500)
        baca semua ID target di server -> HANYA create jika belum ada
        commit dikonfirmasi -> checkpoint confirmed/conflict sebelum batch lain
        semua confirmed -> salinan dihapus, jika clear dua file benar-benar sukses
        ID bentrok/commit ambigu -> salinan dipertahankan; REVIEW_REQUIRED
        gagal/timeout          -> salinan dipertahankan; jumlah confirmed tetap valid
        Dialog: [Coba Lagi]  [Nanti]  [Buang penyalinan… -> peringatan -> Buang]
```

### 2a. Pemulihan setelah aplikasi tertutup

Salinan sementara = satu file terenkripsi berisi UID tamu, UID tujuan (setelah
diketahui), email tujuan, dan transaksi. Saat sesi berubah / aplikasi dibuka:

| Yang login | UID tujuan di file | Tindakan |
|---|---|---|
| Akun tujuan | sama | Dialog "Lanjutkan penyalinan?"; `resume()` hanya untuk UID yang tersimpan tersebut |
| Akun dengan **email terverifikasi** = email snapshot | belum tercatat | Cek UID Firebase User aktif dan `isEmailVerified=true`, email cocok; baru ikat UID dan tawarkan dialog; tidak langsung menyalin |
| Email sama tetapi `isEmailVerified=false` | belum tercatat | `IDENTITY_UNVERIFIED`, snapshot dipertahankan; lakukan verifikasi kemudian Periksa Verifikasi, tidak ada akses isi atau salin otomatis |
| Tamu asal | belum tercatat, email tujuan tersedia | Persiapan yang tidak jadi login boleh dibersihkan karena data asli masih ada; jika gagal -> `CleanupFailed`, **bukan** `None` |
| Akun lain | UID tujuan berbeda | Tidak melihat isi, tidak menyalin/menghapus; snapshot tetap disimpan |
| Akun apa pun, file legacy tanpa UID dan email tujuan | belum tercatat | `UnidentifiedLocal`: **tidak boleh bind/transfer**. Dialog generik "File pemulihan lokal perlu ditangani", opsi Nanti / Hapus Lokal dengan peringatan eksplisit |
| File rusak atau kunci tidak ada | tidak bisa diverifikasi | Dialog generik `LOCAL_UNRECOVERABLE`; file tetap disimpan sampai pengguna **menyetujui penghapusan lokal** |
| Tidak ada `pending.bin`, tetapi ada `.tmp` | tidak diketahui | `StrayTemp`, bukan `Missing`; penanganan lokal dengan peringatan, tidak dianggap sukses atau hilang |

Jenis kegagalan file (Final Complete):

| Keadaan | Contoh | File | Yang dilihat pengguna |
|---|---|---|---|
| A. Tidak ada | `pending.bin` dan `.tmp` tidak ada | — | tidak ada dialog |
| B. I/O sementara | baca/tulis gagal | **tetap** | gangguan sementara; coba lagi |
| C. Keystore sementara | layanan Keystore sibuk | **tetap** | tidak ada penghapusan; coba lagi |
| D. Rusak | tag AES-GCM gagal, header/JSON rusak | **tetap sampai persetujuan** | tidak bisa dipulihkan; dialog hapus lokal berperingatan |
| E. Kunci hilang | alias kunci lenyap / invalidated permanen | **tetap sampai persetujuan** | kegagalan permanen, **bukan** "coba lagi beberapa saat" |
| F. Simpan gagal, temp masih ada | penulisan ke `.tmp` gagal dan penghapusan `.tmp` juga gagal | file utama tetap, `.tmp` mungkin ada | kegagalan pembersihan disebut; `clear()` harus menghapus keduanya |


**Konsekuensi Buang:** menghapus salinan pemulihan di HP. Transaksi yang
belum tersalin tidak bisa dipulihkan lagi. **Transaction Firestore versi baru
harus online**, tetapi task yang sudah dikirim mungkin tetap berlanjut setelah
timeout. **Batch versi lama** mungkin masih ada dalam antrean offline dan
tersinkron belakangan; menghapus file lokal tidak membatalkan keduanya.

- "Nanti" menutup dialog; ditawarkan lagi saat aplikasi dibuka / masuk lagi,
  atau pengguna menekan **Periksa Transfer Tamu Tertunda** pada lembar Akun.
- File lokal hanya dihapus ketika semua batch dikonfirmasi server,
  pengguna memilih Buang/Hapus Lokal setelah dialog kedua, atau pembersihan
  persiapan tamu yang UID-nya cocok setelah login gagal/belum terlaksana.
  Data transaksi asli di akun tamu tidak dihapus. File rusak atau KeyLost
  tidak dihapus otomatis. Gangguan sementara tidak menghapus file.
  `clear()` memverifikasi `pending.bin` **dan** `pending.bin.tmp`.
- Hanya SATU penyalinan tertunda pada satu waktu: "Masuk & Salin" berikutnya
  ditolak dengan pesan, supaya salinan yang belum selesai tidak tertimpa.
- Coba Lagi hanya memproses ID yang BELUM pernah dicoba. `confirmedIds`
  dilewati, sehingga edit/hapus pengguna tidak tertimpa; `uncertainIds` dan
  `conflictIds` ditahan untuk peninjauan, tidak di-create ulang otomatis.

Membuat akun BARU tetap lewat **Daftar** (account linking Tahap 3: UID dan
data tamu tetap, tanpa salin). Dialog menyebutkan pilihan ini.

## 3. Keamanan (Security Rules TIDAK diubah)

- Membaca: `users/{uidTamu}/transactions` saat yang login = tamu itu.
- Menulis: `users/{uidTujuan}/transactions` saat yang login = akun tujuan.
- Tidak ada akses antar-UID, tidak ada Cloud Function, tidak ada deploy rules.
  Sebelum membaca/menulis, repository memeriksa UID yang sedang login
  (`SessionChangedException` jika berbeda) — pola yang sama dengan Tahap 4.
- Setiap transaksi divalidasi ulang dengan `TransactionValidator` (= aturan
  Rules) sebelum disalin; yang tidak lolos dihitung dan dilaporkan.
- Salinan sementara (final fix):
  - **AES-256-GCM**, kunci di **Android Keystore** (alias
    `moneytracker_guest_transfer_v1`, tidak bisa diekspor dari HP), IV acak
    per penyimpanan, tag 128 bit, AAD `MoneyTracker.GuestTransfer.v1`:
    file yang diubah / dibuka dengan kunci lain gagal didekripsi.
  - File `noBackupFilesDir/guest_transfer/pending.bin`: penyimpanan internal
    aplikasi, tidak ikut Auto Backup. Ditulis atomik melalui `pending.bin.tmp`,
    `fsync`, dan `ATOMIC_MOVE`; kedua file dicek saat penghapusan. Jika salah
    satu gagal dibersihkan, hasil **bukan** sukses hapus.
  - Tidak pernah ada versi teks biasa di disk; tidak memakai Bundle,
    SavedStateHandle, maupun SharedPreferences. State UI hanya berisi jumlah
    & label, bukan isi transaksi. `toString()` tidak memuat isi / UID utuh.
- Pembacaan Firestore: hanya `Source.SERVER`, `metadata.isFromCache=false`
  dan `metadata.hasPendingWrites()=false` yang diterima. Cache dapat tidak
  lengkap walau tampak berisi 0 transaksi; pending local writes harus
  disinkronkan terlebih dahulu. Jika belum lengkap, pilihan Masuk & Salin
  dibatalkan saat masih sebagai tamu.
- Data di akun tamu **tidak dihapus**: menghapus sebelum pindah berisiko
  kehilangan data jika login gagal, dan sesudah pindah akun tamu tidak bisa
  diakses lagi. Akun anonymous lama + datanya tetap ada di project (bisa
  dibersihkan pemilik project lewat Console jika perlu).

## 4. File

| File | Aksi | Isi |
|---|---|---|
| `domain/GuestTransferPlan.kt` | Diperbarui Audit Akhir | Status tambahan `REVIEW_REQUIRED`, `IDENTITY_UNVERIFIED`, `CHECKPOINT_FAILED`, pesan progres akurat |
| `domain/GuestTransferRecord.kt` | Diperbarui Audit Akhir | `GuestTransferProgress` WAL + `GuestTransferCodec` v2 yang masih membaca v1 |
| `data/local/GuestTransferStore.kt` | Diperbarui Final Complete | Kegagalan KeyLost permanen, retry Keystore sementara, dua file diverifikasi, sisa temp terdeteksi, injeksi kegagalan ATOMIC_MOVE untuk tes |
| `data/local/AndroidKeystoreKeys.kt` | Diperbarui Final Complete | Penyebab `KeyPermanentlyInvalidatedException` / `UnrecoverableKeyException` (termasuk yang dibungkus) -> `KeyLost`; gangguan lain -> sementara |
| `viewmodel/GuestTransferUiPolicy.kt` | Diperbarui Final Complete | Dialog generik legacy/rusak dan pesan kegagalan pembersihan, progres sesi berubah, kegagalan permanen |
| `data/repository/GuestTransactionTransfer.kt` | Diperbarui Audit Akhir | API `writeSafely` default fail-closed; mempertahankan `GuestWriteBatchCoordinator` lama untuk 10 tes |
| `data/repository/GuestTransferManager.kt` | Diperbarui Audit Akhir | `pendingFor(..., emailVerified)`, checkpoint durable, UID bound prioritas, no overwrite/replay |
| `utils/SimpleJson.kt` | Diubah (final fix) | `stringify` (kebalikan `parse`) |
| `data/repository/GuestTransferRepository.kt` | Diperbarui Audit Akhir | `waitForPendingWrites` + `Source.SERVER`, metadata write/cache, `runTransaction` create-if-absent, API lama fail-closed |
| `viewmodel/AuthViewModel.kt` | Diperbarui Audit Akhir | Post-auth recovery antre saat busy, validasi FirebaseUser verified email untuk recovery, manual check tanpa restart |
| `viewmodel/AuthUiModels.kt` | Diperbarui Audit Akhir | `isIdentityUnverified` dan pengamanan UI recovery |
| `ui/auth/AuthDialogs.kt` | Diperbarui Final Complete | Menonaktifkan salin tanpa identitas, konfirmasi dua langkah hapus file lokal |
| `ui/MoneyTrackerApp.kt` | Diperbarui Final Complete | Hanya meneruskan `copyAllowed` ke dialog; navigasi tidak diubah |
| `ui/home/AccountSheet.kt` | Diubah | Avatar huruf awal; judul profil dengan cadangan email; catatan tamu |
| `domain/ProfileLabels.kt` | Baru | Huruf avatar, judul profil, email baris kedua |
| `AppContainer.kt` | Diubah | `guestTransferManager` (store terenkripsi + repository) |
| `test/.../domain/GuestTransferPlanTest.kt` | Baru (9 test) | |
| `test/.../domain/GuestTransferManagerTest.kt` | Diperbarui: **48 test** | Tidak menyalin ke UID salah, legacy tanpa email, pemulihan, pembersihan gagal, progres sesi berubah, cancel/retry |
| `test/.../data/local/GuestTransferStoreTest.kt` | Diperbarui: **25 test** | Hapus dua file, hapus gagal, temp tertinggal, KeyLost/Keystore/I/O, atomik gagal |
| `test/.../data/local/TestKeys.kt` | Baru (final polish) | Kunci perangkat lunak + saklar Keystore bermasalah; `FlakyClearStore` (hapus gagal) |
| `test/.../viewmodel/GuestTransferUiPolicyTest.kt` | Diperbarui: **16 test** | Dialog legacy tanpa isi, alasan hapus, progres & pesan kesalahan |
| `test/.../data/repository/GuestWriteBatchCoordinatorTest.kt` | **Ditambahkan: 10 test** | Batch 1 sukses lalu sesi berubah/commit gagal/timeout, cancellation, retry ID lama, exception saat buat batch |

Tidak ada dependency baru; Gradle, Rules, database, dan fitur Tahap 1–7
lain tidak berubah. Nama file profil tetap `AccountSheet.kt` (rencana Tahap 1:
`ui/profile/ProfileSheet.kt`) supaya tidak ada file yang perlu dihapus.

Tambahan file pada Audit Akhir:
- `data/repository/GuestSafeWriteCoordinator.kt`: WAL + conditional result + count persisted.
- `data/repository/GuestSnapshotReadPolicy.kt`: kebijakan server-only yang bisa diuji JVM.
- `viewmodel/PendingTransferRecheckGate.kt`: antre lookup after busy dan filter generasi sesi.
- `ui/MoneyTrackerApp.kt`: tombol **Periksa Transfer Tamu Tertunda**.
- `ui/auth/AuthDialogs.kt`: selalu beri opsi Masuk & Salin walau cache/dashboard menampilkan 0.
- `test/.../data/repository/GuestSafeWriteCoordinatorTest.kt`: 13 uji termasuk kompatibilitas v1 yang sudah/belum bound.
- `test/.../data/repository/GuestSnapshotReadPolicyTest.kt`: 4 uji.
- `test/.../viewmodel/PendingTransferRecheckGateTest.kt`: 6 uji.

## 5. Profil (F13) & bug terkait

| Item | Status |
|---|---|
| F13 lembar profil: avatar, nama/email atau "Pengguna Tamu", metode login, UID pendek, Daftar/Masuk (tamu), Keluar | Sejak Tahap 5; Tahap 8 menambah avatar huruf awal (mis. "balqis fadhilah" → **B**; tamu → ikon orang) |
| B06 teks "data hanya di device ini" (salah) | Sejak Tahap 3/5: "disimpan di Cloud Firestore berdasarkan UID anonymous"; Tahap 8 menambah dua jalan aman |
| B07 logout tamu tanpa peringatan | Sejak Tahap 3/5: dialog khusus tamu + tombol "Daftar Akun" |
| B08 aksi pada context yang sudah dilepas | Sejak Tahap 3: logout lewat ViewModel |
| B05 data tamu hilang saat masuk ke akun lain | **Tahap 8** (bagian 2) |

## 6. Asal angka

| Nilai | Asal |
|---|---|
| AES-256, GCM, IV dari Cipher (12 byte), tag 128 bit | Standar AES-GCM yang didukung Android Keystore (API 23+, minSdk proyek 26) |
| Maksimal 500 tulisan dalam transaction | Batas operasi tulis Firestore; setiap grup memeriksa eksistensi seluruh ID terlebih dahulu |
| Tunggu `waitForPendingWrites()` maksimal 10 detik, kemudian baca `Source.SERVER` maksimal 10 detik | Jika gagal/timeout atau ada pending local writes, transfer DIBATALKAN; tidak pernah fallback cache |
| Tunggu transaksi server 15 detik per grup ≤500 ID | Timeout -> WAL attempted tetap, grup berikutnya TIDAK dikirim; transaksi itu mungkin masih berjalan, replay otomatis dilarang |
| `pending.bin.tmp` | Nama file sementara = nama file + `.tmp`, di folder yang sama supaya rename atomik (satu sistem file) |
| Angka di dialog ("Salin N transaksi tamu") | Perkiraan dari `TransactionListState.Ready`; bisa cache, jadi walau 0 opsi Salin tidak disembunyikan. Jumlah sebenarnya dari Source.SERVER |

Contoh: 1.001 transaksi tamu → 500 + 500 + 1 = 3 grup. Jika grup 1
terkonfirmasi dan grup 2 timeout, checkpoint 500 tetap tersimpan; grup 3
belum dikirim. Grup 2 dianggap *uncertain* karena Task mungkin tetap
berjalan. Coba Lagi **tidak** mengirim ulang grup 1 atau grup 2; grup 3
boleh dicoba saat koneksi kembali, tetapi penyelesaian tetap `REVIEW_REQUIRED`
selama ada ID yang hasilnya belum pasti. Jumlah akhir tidak bisa diklaim
sebelum seluruh item terkonfirmasi; UI meminta peninjauan manual.

## 7. Daftar uji

### Unit test (Android Studio: `./gradlew testDebugUnitTest --rerun`)

**Dihitung dari metode `@Test` pada patch Audit Akhir:**

| Kelas | Jumlah `@Test` | Pokok uji |
|---|---:|---|
| `GuestTransferPlanTest` | 9 | Validasi, batch, pesan & profil |
| `GuestTransferManagerTest` | 48 | UID, Google tanpa email, file legacy, recovery, cleanup, pemindahan sesi |
| `GuestTransferStoreTest` | 25 | AES-GCM, KeyLost, temp, clear dua file, atomik, I/O |
| `GuestTransferUiPolicyTest` | 16 | Pesan sukses/gagal, orphan, konfirmasi penghapusan |
| `GuestWriteBatchCoordinatorTest` | 10 | Progres batch, timeout, sesi berubah, cancel, retry |
| `GuestSafeWriteCoordinatorTest` | 13 | Edit/hapus target setelah commit, collision, crash, WAL, timeout, perubahan sesi |
| `GuestSnapshotReadPolicyTest` | 4 | Cache kosong/parsial, pending writes, server |
| `PendingTransferRecheckGateTest` | 6 | Busy, generasi sesi, manual cek ulang |
| **Total Tahap 8** | **131** | **131/131 lulus pada harness JVM lokal** |

Dibanding jumlah baseline Tahap 3–7 yang tertulis di dokumentasi lama
(224), proyeksi total dalam proyek adalah **355 test** (224+131),
**bukan klaim 355 test sudah dijalankan**. Kompilasi/unit test sesungguhnya
di proyek Android wajib dijalankan di Android Studio karena patch ini
hanya mencakup file Tahap 8.

Contoh kasus yang dipastikan oleh pengujian lokal:
- `pending.bin` terhapus tetapi `.tmp` tidak bisa dihapus -> `clear=false`.
- File utama gagal dihapus, temp berhasil dihapus -> `clear=false`.
- Tidak ada kedua file -> `clear=true`; keduanya terhapus -> `clear=true`.
- Tulis gagal dengan temp tertinggal -> `tempCleaned=false`; file lama utuh.
- KeyLost -> **permanen**, tanpa reset kunci atau mengganti snapshot lama.
- KeystoreUnavailable / IOException -> **sementara**; tidak hapus data.
- Google tanpa email -> `IdentityUnverifiable`, belum ada file/batch baru.
- Legacy tanpa UID+email -> tidak pernah `bind` atau `resume` ke akun lain;
  hapus lokal butuh tindakan terpisah (UI peringatan eksplisit).
- Batch 1 terkonfirmasi lalu sesi berubah sebelum batch 2 -> `500/1001`
  terkonfirmasi, tanpa mengirim batch 2.
- Batch 2 gagal, timeout, atau cancellation -> jumlah konfirmasi lama tetap,
  cancellation diteruskan, file pemulihan tetap tersimpan.
- Retry **melewati** ID yang sudah attempted/confirmed, membuat dokumen
  baru hanya jika transaksi server memastikan ID belum ada; konflik/uncertain
  tidak ditimpa dan tidak diklaim sukses.

Tidak bisa diuji di JVM (diuji manual): Android Keystore asli, Firestore
asli (termasuk metadata server dan transaksi online), login Firebase, dialog Compose.

### Uji manual di HP (akun UJI; siapkan akun email uji yang SUDAH terdaftar)
| No | Langkah | Harapan |
|---|---|---|
| P1 | Buka profil sebagai akun email / Google | Avatar huruf awal; nama/email; metode login; UID pendek |
| P2 | Buka profil sebagai tamu | Ikon orang, "Pengguna Tamu", catatan Daftar vs Masuk |
| P3 | Tamu dengan 3 transaksi → Masuk (email uji yang sudah ada) | Dialog: "Salin 3 transaksi tamu ke akun ini" tercentang, tombol "Masuk & Salin" |
| P4 | Tekan "Masuk & Salin" | Masuk ke akun uji; snackbar "… 3 transaksi tamu disalin …"; ketiganya muncul di dashboard (tanggal, nominal, kategori sama) |
| P5 | Firebase Console → Firestore → `users/{uidTujuan}/transactions` | 3 dokumen dengan ID sama seperti di `users/{uidTamu}/transactions`; data tamu lama masih ada |
| P6 | Ulangi P3 tetapi hapus centang → "Tetap Masuk" | Masuk tanpa menyalin (perilaku Tahap 3) |
| P7 | Tamu dengan dashboard 0 transaksi (boleh berupa cache belum lengkap) → Masuk | Pilihan Salin tetap ada; jika server juga 0 dan tanpa pending writes, baru lanjut login tanpa menyalin transaksi |
| P8 | Masuk & Salin dengan password SALAH | Pesan "Email atau password salah."; tetap tamu; tidak ada yang tersalin |
| P9 | Login Google ke akun Google yang sudah terdaftar sebagai tamu | Dialog yang sama; Masuk & Salin menyalin transaksi |
| P10 | Mode pesawat setelah dialog tampil → Masuk & Salin | Login gagal (perlu internet) → tetap tamu, data tamu utuh |
| P11 | Tamu → Daftar (email baru) | Account linking Tahap 3: UID sama, transaksi tetap (tanpa salin) |
| P12 | Setelah P4: tambah/edit/hapus, grafik, scan, logout/login | Semua fitur Tahap 1–7 tetap berjalan |

| P13 | Mulai transfer online, lalu putus koneksi ketika server transaction diproses | Checkpoint attempted tersimpan, tidak ada batch selanjutnya; pulihkan koneksi, ID ambigu **tidak otomatis dibuat lagi**, dialog dapat meminta peninjauan manual |
| P14 | Saat dialog tertunda tampil, pilih Nanti, tutup aplikasi dari Recent Apps, buka lagi | Dialog "Lanjutkan penyalinan?" muncul lagi untuk akun tujuan → Lanjutkan → tersalin, tanpa ganda |
| P15 | Saat ada penyalinan tertunda, keluar lalu masuk ke akun LAIN | Tidak ada dialog / isi penyalinan di akun lain; masuk lagi ke akun tujuan → dialog muncul |
| P16 | Dialog tertunda → Buang penyalinan… → Buang | Peringatan kedua tampil dulu; setelah Buang, dialog tidak muncul lagi |
| P17 | Device Explorer: `/data/data/com.example.moneytracker/no_backup/guest_transfer/` | `pending.bin` ada selama tertunda, isinya tidak terbaca (biner acak), hilang setelah tersalin / dibuang |
| P18 | Profil akun Google dengan nama kosong (jika ada) | Judul = email, bukan kosong |
| P19 | Transfer 1001 item, timeout transaksi kedua | 500 konfirmasi pertama dipertahankan; Task kedua mungkin tetap berjalan, grup ketiga belum dikirim; retry melewati ID attempted tanpa overwrite |
| P20 | Dialog tertunda → Buang penyalinan… | Peringatan memuat kalimat "Menghapus salinan pemulihan di HP tidak membatalkan penulisan yang sebelumnya sudah masuk antrean Firestore…" |
| P21 | Mode pesawat sebelum baca Tamu → Masuk & Salin | Source.SERVER gagal → tetap di Tamu; snapshot baru tidak dibuat dan tidak ada transaksi ke target |
| P22 | Saat ada penyalinan tertunda: tutup aplikasi, buka lagi, langsung dialog muncul | Tidak pernah ada pesan "rusak"/"dihapus" pada pembukaan normal |
| P23 | Login Google ke akun lama + Masuk & Salin (normal) | Tersalin seperti P9 (alur Google tetap jalan) |
| P24 | Setelah semua selesai, Device Explorer `no_backup/guest_transfer/` | **Kedua file** `pending.bin` dan `pending.bin.tmp` tidak ada; jika salah satu masih ada UI tidak boleh menyebut bersih |

| P25 | Simulasikan Google tanpa email (akun uji/stub yang tidak mengembalikan email) dari akun Tamu | Dialog menolak Masuk & Salin dengan alasan identitas akun tujuan tidak dapat dipastikan; **Tetap Masuk** masih tersedia setelah peringatan |
| P26 | Gunakan snapshot legacy **khusus perangkat uji** dengan `targetUid=null`, `targetEmail=null`, lalu login sebagai akun lain | Tidak ada isi/angka transaksi yang dibuka, tidak ada operasi tulis Firestore; muncul dialog file lama anonim dengan tombol Nanti / Hapus Lokal |
| P27 | Dari P26 pilih Hapus file lokal… | Harus muncul peringatan eksplisit kedua; pilih Kembali -> file tetap ada; pilih Ya -> file lokal dapat dihapus tanpa menghapus transaksi Firestore |
| P28 | Simulasikan penghapusan `pending.bin` sukses tapi `.tmp` masih tertinggal | Aplikasi **tidak** menyebut pembersihan berhasil; penanganan ulang aman sampai kedua file hilang |
| P29 | Simulasikan `pending.bin` tidak dapat dihapus atau `pending.bin.tmp` tidak dapat dihapus | Dialog tetap tersedia, pesan gagal hapus dan opsi coba lagi; tidak ada penghapusan cloud |
| P30 | Jalankan transfer >500 dokumen, ubah sesi Firebase segera setelah batch pertama terkonfirmasi | Hitungan 500 tetap di pesan, tidak disebut berhasil penuh; tidak ada batch lanjutan dikirim; file tetap ada |
| P31 | Masuk lagi ke akun tujuan dari P30, tekan Coba Lagi | 500 ID confirmed tidak dikirim lagi; sisa yang belum pernah dicoba dapat dibuat bersyarat; akun lain tidak dapat mengakses snapshot |
| P32 | Ganggu Android Keystore sementara dengan perangkat uji/instrumentation | Pesan sementara; file tidak dihapus; tidak ada reset alias baru |
| P33 | Uji kunci hilang permanen **hanya pada perangkat/data uji** | Pesan permanen (bukan "coba lagi beberapa saat"); file lama tetap ada sampai penghapusan disetujui |
| P34 | Periksa proses hapus file melalui Device Explorer dan Firebase Console | Hapus lokal tidak menghapus data di `users/{uid}/transactions`; antrean commit Firestore yang sudah dikirim bisa tetap selesai |

| P35 | Salin 3 ID, edit satu dokumen di akun tujuan, paksa retry/clear lokal gagal | Edit tidak ditimpa, ID yang sudah dikonfirmasi tidak dikirim ulang |
| P36 | Salin 3 ID, hapus satu dokumen di akun tujuan, paksa retry | Dokumen terhapus tidak muncul lagi secara otomatis |
| P37 | Sebelum salin, buat dokumen target dengan ID sama dan isi berbeda | Dokumen akun tujuan tidak tertimpa, UI menunjukkan konflik/REVIEW_REQUIRED |
| P38 | Salin >500 ID, matikan aplikasi setelah 500 terkonfirmasi dan checkpoint tersimpan | Buka lagi: konfirmasi 500 dipulihkan dan hanya ID yang belum pernah dicoba yang dikirim |
| P39 | Matikan aplikasi sesudah transaksi dikirim tetapi sebelum checkpoint confirmed | ID attempted menjadi uncertain, tidak di-create ulang (terutama jika sudah diedit/dihapus) |
| P40 | Login awal saat busy=EMAIL/GOOGLE, kemudian login selesai | Lookup otomatis berjalan setelah busy selesai; tidak ada dialog ganda |
| P41 | Pilih Nanti pada dialog transfer, lalu buka Akun → Periksa Transfer Tamu Tertunda | Dialog bisa muncul lagi tanpa restart/logout |
| P42 | Buat record unbound, masuk ke email yang belum verified | UID tidak terikat, isi transaksi tidak ditampilkan; setelah verifikasi + reload baru tawarkan resume |
| P43 | Ganti sesi UID A → UID B selama lookup dan kembali ke A | Lookup lama tidak boleh menampilkan dialog di sesi baru; hanya UID yang terikat boleh resume |
| P44 | Tamu offline dengan dashboard/cache kosong atau parsial, tekan Masuk & Salin | Snapshot Source.SERVER gagal, tetap di Tamu; tidak menyimpulkan data nol atau sebagian lengkap |
| P45 | Ada local pending writes pada Tamu, coba Masuk & Salin | Tunggu konfirmasi `waitForPendingWrites`; jika belum selesai sampai timeout tetap di Tamu; hanya boleh pindah setelah semua antrean lama sudah diakui dan query server valid |
| P46 | Buka snapshot kode v1 yang UID tujuannya sudah terikat, lalu sebelumnya pernah menyalin dan pengguna menghapus dokumen tujuan | Seluruh ID v1 bound dianggap uncertain; tidak ada penulisan otomatis yang membangkitkan transaksi yang dihapus. UI meminta peninjauan manual |
| P47 | Buat kegagalan I/O sementara saat pencarian `pending.bin`, lalu buka Akun → Periksa Transfer Tamu Tertunda | Dialog generik STORAGE_UNAVAILABLE menawarkan Coba Lagi, tidak mengungkap isi, tidak dapat Buang tanpa kepastian pemilik |

## 8. Keterbatasan

1. **Build Android Studio belum dijalankan**, karena berkas input hanya patch,
   tidak memuat wrapper Gradle/proyek utama. Perbedaan versi API atau
   dependensi yang belum ada di patch harus diperiksa saat integrasi.
2. **Uji HP belum dilakukan**. Android Keystore nyata, Google Sign-In,
   Firebase Auth/Firestore, security rules yang sedang diterapkan, serta
   state/rekomposisi dialog Compose memerlukan pengujian di perangkat.
3. Kunci Android Keystore yang hilang permanen membuat snapshot lama tidak
   bisa didekripsi. Aplikasi **tidak membuat kunci baru** ketika snapshot
   lama masih ada, dan tidak otomatis menghapus file. Pengguna harus
   menyetujui penghapusan lokal setelah membaca peringatan.
4. Task transaksi Firestore yang terlanjur dipanggil **mungkin tetap berjalan**
   meskipun penunggu Kotlin timeout. ID grup itu ditandai attempted di disk
   sebelum dipanggil, dan tidak dikirim ulang otomatis. Proses baru memerlukan
   internet; jalur batch lama SDK bisa menyisakan tulisan antrean dari versi
   sebelum patch, sehingga pesan Buang tetap memperingatkan risikonya.
5. Pemulihan ketika aplikasi tertutup sebelum `targetUid` tersimpan
   memerlukan email tujuan yang cocok **dan `FirebaseUser.isEmailVerified=true`**
   pada sesi Firebase Auth (selain UID Firebase yang sama).
   Google tanpa email tidak boleh memulai Masuk & Salin. `sub` Google tidak
   digunakan karena belum tersedia sebagai bukti terverifikasi di kontrak
   kode ini. Snapshot legacy tanpa UID/email hanya bisa ditangani dengan
   penghapusan file lokal setelah persetujuan, **tanpa akses transaksi**.
6. `ATOMIC_MOVE` perlu dukungan filesystem penyimpanan internal HP.
   Jika tidak didukung, simpan gagal (I/O), file lama tetap, pembersihan
   `.tmp` diperiksa. Tidak ada fallback yang berisiko mengganti file lama.
7. Hanya ada **satu** snapshot transfer tertunda di perangkat pada satu
   waktu. Snapshot rusak, belum terikat, atau sisa `.tmp` tidak ditimpa
   diam-diam; pengguna harus menanganinya secara eksplisit bila perlu.
8. Dokumen tamu yang tidak lolos validasi tidak disalin dan jumlahnya
   dilaporkan. Data Firestore milik akun anonymous lama tidak pernah
   dihapus otomatis oleh fitur transfer ini.
9. **Keterbatasan tanpa tombstone server:** setelah task transaction dimulai,
   kegagalan/kematian proses sebelum ack durable tidak dapat dibedakan dari
   commit sukses kemudian dokumen dihapus. Karena itulah attempted tanpa
   confirmed akan tampil REVIEW_REQUIRED dan tidak direplay otomatis.
   Pemulihan otomatis sempurna dalam kondisi ambigu memerlukan jurnal server
   yang dikoordinasikan dengan Security Rules, **tidak dilakukan tanpa izin**.

## 9. Hasil pengujian yang benar-benar dijalankan

- **Dijalankan:** kompilasi Kotlin/JVM lokal terhadap logika transfer,
  penyimpanan AES-GCM di `java.io.File`, koordinator batch/conditional,
  policy server snapshot dan gate UI, dan 131 metode `@Test`.
  Hasil **131 lulus, 0 gagal** pada harness lokal.
- **Lingkungan uji:** Kotlin/JVM 1.9.0, coroutines core, JCA AES-GCM,
  berkas sementara sungguhan; pengganti minimal dipakai untuk JUnit,
  `kotlinx.coroutines.test.runTest`, dan kelas project yang tidak ada di
  ZIP parsial (model transaksi / validator / `SessionChangedException`).
  Koordinator batch diuji lewat callback yang menyimulasikan kegagalan,
  **bukan** SDK Firestore yang berjalan sungguhan.
- **Pemeriksaan kompilasi tambahan:** `AuthViewModel.kt` dan
  `GuestTransferRepository.kt` juga dikompilasi dengan `kotlinc` memakai
  *stub* Android Lifecycle/Firebase SDK; kedua pemeriksaan sintaks lulus,
  **bukan** bukti integrasi atau fungsi SDK Android/Firebase nyata.
- **Pembatalan saat login:** jika coroutine login dibatalkan karena Activity
  berhenti/aplikasi tertutup, snapshot yang sudah disiapkan **tidak**
  dibersihkan otomatis. Pembersihan hanya dicoba sesudah kesalahan login
  yang benar-benar dikembalikan, ketika akun masih UID tamu asal.
  Jika kegagalan hapus menyertai login, pengguna menerima satu pesan yang
  menyatakan keduanya tanpa ditimpa Snackbar lain.
- **Privasi informasi:** ketika snapshot milik UID tamu berbeda masih ada,
  penolakan persiapan memakai label generik “akun lain” (email/label
  pemilik sebelumnya tidak ditampilkan).
- **Belum dijalankan:** `./gradlew testDebugUnitTest`, `assembleDebug`,
  `lint`, instrumentation test, Google Sign-In/Firebase di perangkat nyata,
  dan semua skenario manual P1–P47. Hasil Android **belum boleh** disebut lulus.
