# Money Tracker — Tahap 4: Database Transaksi (revisi audit + final fix + penyempurnaan akhir)

Dokumen ini mencatat isi Tahap 4 setelah revisi audit dan final audit fix,
alasan keputusan, hasil pemeriksaan Security Rules, cara menangani pending
writes, daftar uji, dan keterbatasan yang tersisa.

Status (7 Desember 2026):
- Versi pertama Tahap 4 sudah di-build dan dijalankan di HP (57 transaksi
  lama dari Flutter terbaca), sebelum revisi ini.
- Final fix (sebelum penyempurnaan akhir) sudah di-build di Android Studio:
  `testDebugUnitTest` BUILD SUCCESSFUL dan uji HP sebagian lulus (bagian 10).
- **Penyempurnaan akhir (bagian 0B) BELUM di-build/diuji di Android Studio.**
  Pemeriksaan di luar Android Studio (Kotlin 2.4.21 + kotlinx-coroutines
  1.11.0, pengganti sederhana untuk JUnit, `ViewModel`, dan
  kotlinx-coroutines-test): 75/75 test terkait lulus, termasuk 34/34 test
  `TransactionViewModelTest.kt` (file yang sama persis). Hasil sebenarnya
  baru pasti dari Gradle.

## 0. Final audit fix (ringkas)

> Catatan: sebagian mekanisme di bagian 0–5 (mis. `awaitWrite`,
> `lateWriteResults`, `pendingWriteCount`, aksi berbasis UID) sudah
> DIGANTI oleh penyempurnaan akhir di bagian 0B. Bagian lama dibiarkan
> sebagai riwayat keputusan.

| No | Permintaan audit | Perubahan |
|---|---|---|
| 1 | Isolasi state UI per UID | UID diteruskan dari `AuthState.LoggedIn` (`expectedUid`). Daftar, ringkasan (`summary`), dan grup bulan (`monthlyGroups`) kini ada di DALAM satu state `Ready` yang immutable, jadi tidak mungkin campur antar-akun. `visibleFor(state, uid)` dipakai di ViewModel DAN di halaman diagnostik. Semua `rememberSaveable` di-key UID (dialog logout, centang akun uji, dialog hapus). Setiap aksi tulis membawa `ownerUid`; aksi dari layar akun lama ditolak (`MSG_STALE_ACTION`). Linking tamu → akun (UID sama) tidak memutus listener. |
| 2 | Snackbar terikat UID | Pesan transaksi = `TransactionMessage(ownerUid, message)`, disaring saat DIAMBIL (bukan saat dikirim), jadi pesan yang masih antre untuk akun A tidak sampai ke akun B. Di UI hanya ada SATU slot Snackbar (`SnackbarSlot`): pesan baru membatalkan pesan lama; saat UID berubah, Snackbar milik UID lain dibatalkan. Token tulis (`ActiveWrite(token, uid)`) mencegah coroutine lama menghapus status "menyimpan" milik operasi baru (kasus logout lalu login lagi dengan UID sama). |
| 3 | Pending writes saat logout | Dialog Keluar menampilkan jumlah perubahan yang belum dikonfirmasi server. Tamu: peringatan "tidak akan pernah terkirim". Akun biasa: "baru terkirim saat akun ini masuk lagi di HP ini". Tombol "Kirim dulu (maks. 10 detik)" memanggil `waitForPendingWrites` dengan timeout. Dialog "pindah dari tamu" juga memberi peringatan jumlah. Cache lokal TIDAK dihapus (`clearPersistence` tidak dipanggil di mana pun). |
| 4 | Pending delete terlacak; bug `awaitWrite` | Hapus yang berstatus `PENDING_SYNC` dicatat di `pendingDeleteIds` dan ikut `pendingCount`, lalu dihapus dari catatan saat hasil akhir datang. `awaitWrite` memasang listener SEBELUM menunggu dan memakai status atomik WAITING→DELIVERED / ABANDONED→REPORTED, sehingga hasil tetap tertangkap walau penungguan timeout/dibatalkan, termasuk celah "selesai persis di antara timeout dan `finally`". |
| 5 | Data lama & rules | `firestore.rules` disertakan (tidak diubah). Perbedaan nominal bulat vs `number` dijelaskan di bagian 4. Syarat dashboard Tahap 5 di bagian 4. |
| 6 | Tes tambahan | `TransactionViewModelTest` 14 → 21 test (lihat bagian 8). |

## 0B. Penyempurnaan akhir (audit ketiga)

### Masalah 1 — identitas sesi selain UID
**Temuan valid sebagian.** Sebelumnya semua pengaman memakai UID. Kasus
"keluar dari A lalu masuk lagi ke A" hanya aman jika nilai `null` saat
keluar sempat teramati; StateFlow hanya menyimpan nilai terakhir, jadi nilai
itu secara teori bisa terlewat, dan pesan sesi lama yang masih antre tetap
lolos karena UID-nya sama.

Perbaikan:
- `SessionUser.sessionId` + `SessionKey(uid, sessionId)`. Nomor sesi
  diberikan `AuthRepository.publishSession` (aturan di `SessionNumbering`):
  UID sama tanpa keluar (account linking tamu → email/Google) = nomor TETAP;
  masuk dari keadaan keluar atau UID lain = nomor BARU. Karena nomor ini
  ikut di nilai StateFlow, keluar-masuk ke UID yang sama tetap terdeteksi
  walaupun nilai `null` terlewat.
- ViewModel memakai `SessionKey` untuk: state (`TransactionListState.owner`),
  aksi (`addTransaction(owner: SessionKey, …)` dst.), status menyimpan,
  retry, dan pesan. Aksi dari tampilan sesi lama ditolak.
- Snackbar: `AppSnackbarVisuals.belongsTo(session)`; Snackbar sesi lama
  ditutup saat sesi berganti.
- **Keputusan yang disengaja:** hasil AKHIR server atas penulisan yang tadi
  tertunda (pesan "Perubahan yang tadi menunggu server ditolak…") terikat
  ke AKUN, bukan sesi (`TransactionMessage.sessionId = null`). Alasannya:
  Firestore baru mengirim penulisan akun A ketika A masuk lagi, jadi
  penolakannya memang muncul di sesi berikutnya; jika disembunyikan,
  pengguna tidak pernah tahu datanya ditolak. Pesan ini tetap TIDAK PERNAH
  tampil untuk UID lain. Pesan biasa (sukses, menunggu server, error aksi)
  terikat ke sesi.

### Masalah 2 — status pending sebelum keluar
**Temuan valid.** `pendingWriteCount` menjadi 0 saat state bukan `Ready`,
dan hapus tertunda hanya dilacak setelah fungsi tulis kembali.

Perbaikan:
- Semua tambah/ubah/hapus dilacak di ViewModel (`trackedWrites`) sejak
  diserahkan ke Firestore sampai hasil server datang (bukan hanya saat
  pemanggil masih menunggu).
- `pendingWriteCount` diganti `pendingWrites: PendingWriteStatus(count,
  isCertain)`. Saat Loading/Error: `count` = operasi yang dilacak,
  `isCertain = false`. UI memperlakukan "tidak pasti" sebagai PERLU
  PERINGATAN, bukan nol.
- Peringatan dipusatkan di `PendingWritesWarning` (dialog Keluar dan dialog
  pindah dari Tamu). Tamu tetap punya Batal, Daftar Akun, dan "Kirim dulu";
  dialog pindah dari tamu kini juga punya "Kirim dulu". Tombol keluar
  berlabel "Tetap Keluar" jika ada peringatan. Tidak ada data/cache yang dihapus.
- `syncPendingWrites`: `waitForPendingWrites` selesai juga untuk penulisan
  yang DITOLAK, jadi hasilnya bukan bukti sukses. Setelah selesai, hasil
  tiap operasi yang dilacak diperiksa: ada yang ditolak → pesan merah
  "… N ditolak"; hasil belum diterima → pesan netral; semua dikonfirmasi →
  hijau.

### Masalah 3 — race pending delete
**Temuan valid.** Urutan lama: repository menunggu (timeout) → kembali
`PENDING_SYNC` → ViewModel menandai pending. Jika hasil server datang di
antaranya, penanda dihapus SEBELUM ditambahkan, lalu tertinggal selamanya.

Perbaikan:
- Repository tidak lagi menunggu: `submitAdd/submitUpdate/submitDelete`
  memvalidasi, mengirim, lalu mengembalikan `Deferred` hasil server
  (`Task.asDeferred()`). `awaitWrite`, `lateWriteResults`, dan
  `LateWriteResult` dihapus.
- ViewModel (`performWrite`): kirim → CATAT operasi (kunci = ID operasi,
  bukan ID dokumen) → baru pasang penangan hasil. Penangan menghapus
  catatan tepat saat hasil datang, berhasil maupun ditolak. Urutan ini
  membuat catatan selalu ada sebelum penghapusnya bisa jalan.
- Hasil dilaporkan tepat sekali (status atomik WAITING → DELIVERED /
  ABANDONED → REPORTED), termasuk jika hasil tiba di antara batas waktu dan
  blok `finally`.
- Dua operasi pada ID dokumen yang sama dilacak terpisah.
- Membatalkan coroutine (mis. sesi berganti) hanya menghentikan
  PENUNGGUAN; penulisan Firestore tetap berjalan dan tetap dilacak.
- Batas tunggu 10 detik dipindah dari repository ke ViewModel
  (`WRITE_TIMEOUT_MS`, bisa diatur untuk test).

### File patch
| File | Aksi |
|---|---|
| `data/model/SessionUser.kt` | Diubah: `sessionId`, `sessionKey`, kelas `SessionKey` |
| `data/repository/AuthRepository.kt` | Diubah: `publishSession` memberi nomor sesi (perilaku login lain tidak berubah) |
| `domain/SessionNumbering.kt` | Baru |
| `data/repository/TransactionStore.kt` | Diubah: `submit*` mengembalikan `Deferred`; `LateWriteResult` dihapus |
| `data/repository/TransactionRepository.kt` | Diubah: tanpa `awaitWrite`/timeout |
| `viewmodel/TransactionViewModel.kt` | Diubah: `SessionKey`, `trackedWrites`, `PendingWriteStatus`, sinkron per operasi |
| `ui/components/PendingWritesWarning.kt`, `ui/components/PendingWritesText.kt` | Baru |
| `ui/components/AppSnackbar.kt` | Diubah: pemilik = UID + nomor sesi |
| `ui/MoneyTrackerApp.kt`, `ui/home/HomePlaceholderScreen.kt`, `ui/auth/AuthDialogs.kt` | Diubah: memakai `PendingWriteStatus` / sesi |
| `app/src/debug/.../TransactionDiagnostics.kt`, `app/src/release/.../TransactionDiagnostics.kt` | Diubah: `expectedSession: SessionKey` |
| Test: `TransactionViewModelTest` (21 → 34), `SessionNumberingTest` (4, baru), `PendingWritesTextTest` (4, baru) | |

Tidak ada file yang dihapus. Dependency, rules, struktur Firestore, desain,
kalkulasi, dan pengelompokan tidak berubah.

## 1. Ringkasan perubahan revisi

### File baru
| File | Fungsi |
|---|---|
| `data/repository/SessionSource.kt` | Interface sesi (diimplementasikan AuthRepository) |
| `data/repository/TransactionStore.kt` | Interface repository + `WriteStatus`, `WriteOperation`, `SessionChangedException`, `submit*`, `waitForPendingWrites` (lihat 0B) |
| `domain/FinancialSummary.kt` | Total pemasukan, pengeluaran, saldo, jumlah, tanda overflow |
| `domain/MonthlyTransactionGroup.kt` | Satu kelompok bulan |
| `domain/TransactionCalculator.kt` | Perhitungan total (padanan getter `TransactionProvider` Flutter) |
| `domain/TransactionGrouping.kt` | Pengelompokan per bulan + label Indonesia (padanan `transaction_grouping.dart`) |
| `app/src/debug/.../ui/diagnostics/TransactionDiagnostics.kt` | Halaman diagnostik, HANYA build debug |
| `app/src/release/.../ui/diagnostics/TransactionDiagnostics.kt` | Versi kosong untuk build release |
| Test: `TransactionCalculatorTest`, `TransactionGroupingTest`, `TransactionViewModelTest` | Unit test baru |

### File diubah
| File | Perubahan |
|---|---|
| `data/model/TransactionModel.kt` | `hasPendingWrites`, `SkipReason`, `SkippedDocument`, snapshot membawa `uid` |
| `data/remote/TransactionMapper.kt` | `MapResult` dengan alasan; pecahan/over-limit/NaN tidak dibulatkan |
| `data/repository/TransactionRepository.kt` | `MetadataChanges.INCLUDE`, ID stabil, cek sesi, kegagalan setelah timeout |
| `domain/TransactionValidator.kt` | Validasi ID dokumen, rentang tanggal, judul/kategori satu baris |
| `viewmodel/TransactionViewModel.kt` | State terikat UID, `Eagerly`, tulis terikat UID, retry tanpa duplikat, ringkasan & grup bulan, coba lagi listener |
| `data/repository/AuthRepository.kt` | Hanya `: SessionSource` + `override val session` (perilaku auth tidak berubah) |
| `AppContainer.kt` | Repository menerima `currentUid` dari Firebase Auth |
| `ui/MoneyTrackerApp.kt` | Memanggil `TransactionDiagnostics(viewModel, expectedUid)`; satu slot Snackbar terikat UID; meneruskan jumlah pending ke Home |
| `ui/home/HomePlaceholderScreen.kt` | Dialog Keluar: peringatan pending writes + tombol "Kirim dulu" |
| `ui/auth/AuthDialogs.kt` | Dialog pindah dari tamu: peringatan pending writes |
| `ui/components/AppSnackbar.kt` | `AppSnackbarVisuals.ownerUid` |
| `utils/RupiahFormatter.kt` | `Long.MIN_VALUE` kini tepat |
| `utils/FirebaseErrorMapper.kt` | Pesan NOT_FOUND, `SessionChangedException` |
| `gradle/libs.versions.toml`, `app/build.gradle.kts` | `testImplementation` kotlinx-coroutines-test 1.11.0 |
| Test: `TransactionMapperTest`, `TransactionValidatorTest`, `RupiahFormatterTest` | Kasus baru |

### File dihapus
- `app/src/main/java/com/example/moneytracker/ui/home/TransactionTestSection.kt`
  (diganti halaman diagnostik debug-only).

`firestore.rules` **tidak diubah** (lihat bagian 4).

## 2. Masalah dari audit dan perbaikannya

| No | Temuan | Valid? | Perbaikan |
|---|---|---|---|
| 1 | `WhileSubscribed(5000)` menyimpan nilai terakhir tanpa batas (replay cache), dan `Ready` tidak punya UID | Ya. Jika layar transaksi tidak diamati lalu akun berganti, nilai lama akun sebelumnya bisa tampil sesaat saat layar mengamati lagi | UID aktif diamati `Eagerly`; semua state membawa `ownerUid`; `listState` disaring `visibleFor(state, uidAktif)`; dialog diagnostik di-key UID |
| 2 | Hasil operasi akun lama bisa muncul di akun baru | Ya | Operasi terikat UID awal; repository menolak jika sesi berubah; pesan hanya ditampilkan jika UID masih sama; penungguan dihentikan saat UID berubah; hapus massal berhenti jika sesi berubah |
| 3 | Pending writes tidak dibedakan; kegagalan setelah 10 detik hilang | Ya | `MetadataChanges.INCLUDE`, `hasPendingWrites` per transaksi, `isFromCache`; pesan pending berjenis INFO (bukan sukses); hasil setelah timeout dikirim lewat `lateWriteResults` |
| 4 | Retry membuat ID baru (risiko duplikat) | Ya | ID dibuat sekali; "Ulangi" memakai ID sama (`set` idempoten); aksi tambah baru = ID baru |
| 5 | `roundToLong()` membulatkan pecahan lama diam-diam | Ya | Pecahan tidak dibulatkan: dokumen dilewati dengan alasan "pecahan" dan dilaporkan |
| 6 | Kalkulasi saldo & pengelompokan bulan belum ada | Ya (permintaan) | `TransactionCalculator`, `TransactionGrouping`, `FinancialSummary`, `MonthlyTransactionGroup` |
| 7 | Validasi ID, tanggal, dan keterangan `orderBy` | Ya | Validasi ditambah; catatan `orderBy` di bawah |
| 8 | Halaman uji ikut build release | Ya | Pindah ke `src/debug`; `src/release` berisi fungsi kosong |
| 9 | Rules perlu diaudit | Ya | Diaudit, tidak perlu diubah (bagian 4) |
| 10 | `Long.MIN_VALUE` salah 1 rupiah; pesan NOT_FOUND; listener tidak bisa dicoba lagi | Ya | Diperbaiki semua |

## 3. Kompatibilitas data Flutter

| Field | Flutter | Kotlin |
|---|---|---|
| `title` | String, tidak ada -> "" | sama |
| `amount` | `double` | `Long`. Double bulat dibaca TEPAT (semua bilangan bulat ≤ 999.999.999.999 terwakili tepat oleh Double, karena batas presisi Double 2^53 ≈ 9 kuadriliun). Ditulis sebagai bilangan bulat; Flutter membacanya sebagai `num` |
| `date` | Timestamp | `Instant`; ditulis sebagai `java.util.Date` → disimpan sebagai Timestamp |
| `type` | "income"/"expense" (teks lain dianggap expense) | enum; teks lain dilewati |
| `category` | tidak ada -> "Lainnya" | sama (juga untuk kategori kosong/spasi) |
| Urutan | `orderBy('date', descending: true)` | sama |

### Nominal pecahan lama
Form Flutter hanya menerima digit (`RupiahInputFormatter`, maks 12 digit,
`int.parse`), jadi aplikasi Flutter tidak pernah menulis pecahan. Pecahan
hanya mungkin dari luar aplikasi (misalnya saat database terbuka publik
Agustus–September 2026). Strategi:
- Tidak dibulatkan, tidak dipotong, tidak ditulis ulang. Dokumen tetap utuh di Firestore.
- Dokumen dilewati dengan alasan "nominal berisi pecahan", dan jumlahnya
  tampil di halaman diagnostik.
- Dampak saldo: dokumen yang dilewati TIDAK ikut dihitung. Karena itu
  jumlahnya selalu ditampilkan, supaya selisih saldo tidak tersembunyi.
- Dampak edit: dokumen yang dilewati tidak muncul di daftar, jadi tidak bisa
  diedit dari aplikasi. Pemilik data bisa memperbaikinya di Firebase Console.

Alasan dokumen dilewati (`SkipReason`): bukan angka, NaN/tak hingga, nol/negatif,
pecahan, melebihi Rp999.999.999.999, tanggal bukan Timestamp, jenis tidak dikenal.

### Catatan `orderBy`
Query memakai `orderBy("date")`. Firestore TIDAK mengembalikan dokumen yang
tidak punya field `date` sama sekali. Dokumen seperti itu tidak terlihat oleh
aplikasi dan TIDAK ikut dihitung di "dokumen dilewati". Angka dilewati hanya
mencakup dokumen yang dikembalikan query (mis. `date` bertipe teks).

## 4. Audit Security Rules (`firestore.rules`, tidak diubah)

File aktual (yang dipublish lewat Console di Tahap 2):

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function isOwner(userId) {
      return request.auth != null && request.auth.uid == userId;
    }
    function isValidTransaction(data) {
      return data.keys().hasOnly(['title', 'amount', 'date', 'type', 'category'])
        && data.keys().hasAll(['title', 'amount', 'date', 'type', 'category'])
        && data.title is string && data.title.size() > 0 && data.title.size() <= 100
        && data.amount is number && data.amount > 0 && data.amount <= 999999999999
        && data.date is timestamp
        && data.type in ['income', 'expense']
        && data.category is string && data.category.size() > 0 && data.category.size() <= 50;
    }
    match /users/{userId} {
      allow read, write: if isOwner(userId);
      match /transactions/{transactionId} {
        allow read, delete: if isOwner(userId);
        allow create, update: if isOwner(userId) && isValidTransaction(request.resource.data);
      }
    }
  }
}
```
(Komentar dipangkas; isi aturan sama dengan file di repo.)

| Syarat audit | Hasil | Dasar |
|---|---|---|
| Tanpa login ditolak | ✅ | `request.auth != null` di `isOwner` |
| Antar-UID ditolak | ✅ | `request.auth.uid == userId` |
| Pemilik bisa baca & hapus | ✅ | `allow read, delete: if isOwner(userId)` |
| Create = update | ✅ | Keduanya `isValidTransaction(request.resource.data)` |
| Data lama tanpa `category` tetap terbaca | ✅ | Read tidak memvalidasi isi |
| Tepat 5 field saat tulis | ✅ | `hasOnly` + `hasAll` |
| Kompatibel Flutter lama | ✅ | Flutter menulis 5 field; judul wajib di form; nominal digit ≤ 12 |
| Tidak ada akses terbuka | ✅ | Path lain default ditolak |

Catatan: edit dokumen LAMA tanpa `category` lewat Flutter lama akan ditolak
karena `update` mewajibkan 5 field. Aplikasi Kotlin selalu menulis 5 field
(kategori lama diisi "Lainnya"), jadi edit dari aplikasi baru aman.

### Nominal: aplikasi Kotlin vs rules
- Rules menerima `amount is number`, artinya int MAUPUN double (mis. 1500.5)
  lolos rules selama > 0 dan ≤ 999.999.999.999.
- Aplikasi Kotlin lebih ketat: hanya MENULIS bilangan bulat (`Long`, lewat
  `TransactionValidator`), dan saat MEMBACA hanya menerima nilai bulat.
  Double bulat (mis. 150000.0 dari Flutter) dibaca tepat sebagai 150000.
- Jadi dokumen dengan pecahan (hanya mungkin ditulis dari luar aplikasi)
  diizinkan rules tetapi DILEWATI aplikasi (bagian 3). Rules sengaja tidak
  diperketat (`amount is int`) di tahap ini karena: (a) Flutter menulis
  `double`, sehingga `is int` akan menolak tulis dari aplikasi Flutter lama;
  (b) mengubah rules = deploy, yang butuh persetujuan pemilik.

### Syarat untuk dashboard Tahap 5
Dashboard Tahap 5 WAJIB menampilkan peringatan jika `Ready.skipped` tidak
kosong, misalnya "N transaksi tidak dihitung karena datanya tidak valid".
Tanpa peringatan itu, saldo di dashboard bisa terlihat benar padahal ada
dokumen yang tidak ikut dihitung. Daftar alasannya (`SkipReason`) sudah
tersedia di state.

Rules tidak di-deploy oleh siapa pun di tahap ini. Uji rules otomatis butuh
Firebase Emulator + `@firebase/rules-unit-testing` (Node.js); belum disiapkan.

## 5. Keamanan pergantian akun dan pending writes

1. `TransactionViewModel` mengamati UID aktif terus-menerus (`Eagerly`).
   Saat UID berubah: listener lama dilepas, state menjadi Loading(UID baru)
   atau NoUser, ringkasan kembali 0.
2. Setiap state membawa `ownerUid`; UI hanya menerima state milik UID aktif.
3. Operasi tulis menyimpan UID saat dimulai. Repository menolak operasi jika
   UID itu bukan pengguna Firebase saat ini. Jika UID berubah saat operasi
   berjalan, penungguan dihentikan dan pesan hasilnya tidak ditampilkan.
4. **Menghentikan penungguan tidak membatalkan penulisan.** Penulisan yang
   sudah diserahkan ke Firestore tetap di antrean lokal.
5. **Pending writes saat logout/ganti akun:** SDK Firestore memisahkan
   antrean penulisan lokal per pengguna. Kode sumber SDK menukar antrean saat
   pengguna berganti, dan referensi API `waitForPendingWrites` menyebut
   "pending writes for the active user". Ada juga laporan pengembang: penulisan
   offline akun A tidak terkirim saat akun B login, dan baru terkirim setelah A
   login lagi. Artinya penulisan akun lama tidak pernah dikirim atas nama akun
   baru. Untuk akun TAMU yang sudah logout, akun itu tidak bisa login lagi,
   jadi penulisan tertundanya praktis tidak pernah terkirim. Perilaku ini
   belum diuji langsung di proyek ini.
6. Hasil server setelah 10 detik (sukses maupun ditolak) dikirim lewat
   `lateWriteResults` bersama UID asalnya. Penolakan ditampilkan hanya ke
   pemilik UID itu. Firestore juga membatalkan perubahan lokal yang ditolak,
   sehingga daftar kembali seperti semula.
7. **Aksi dari layar lama ditolak.** Setiap aksi (tambah, ulangi, edit,
   hapus, hapus data uji) mengirim `ownerUid` = UID yang sedang ditampilkan
   layar. Jika berbeda dari UID aktif, aksi tidak dijalankan dan muncul pesan
   "Akun sudah berganti…".
8. **Pesan berpemilik.** Pesan transaksi membawa UID pemilik dan disaring
   saat diambil UI. Di UI hanya ada satu Snackbar; saat UID berubah,
   Snackbar milik UID lain langsung ditutup.
9. **Token tulis.** Setiap operasi tulis mendapat token unik. Hanya operasi
   pemilik token terbaru yang boleh mematikan status "menyimpan", jadi
   operasi lama (misalnya dari sebelum logout lalu login lagi dengan UID yang
   sama) tidak mengganggu operasi baru.
10. **Hapus tertunda.** Hapus berstatus `PENDING_SYNC` dicatat
    (`pendingDeleteIds`) dan ikut dihitung di `pendingCount` sampai hasil
    akhirnya datang.
11. **Logout dengan pending writes.** Dialog Keluar menampilkan jumlahnya,
    memberi peringatan sesuai jenis akun, dan menawarkan "Kirim dulu"
    (`waitForPendingWrites`, maks. 10 detik). Hasilnya dilaporkan jujur:
    "sudah dikonfirmasi" atau "belum semua terkirim". Cache tidak dihapus.

## 6. Keputusan desain lain

- **Batas tunggu 10 detik** (keputusan Tahap 4): penulisan normal < 1 detik.
- **ID tambah stabil**: `newTransactionId()` sekali per aksi pengguna;
  "Ulangi" memakai ID yang sama → `set()` menimpa dokumen yang sama.
- **Grup bulan memakai zona HP** (bisa diganti di test). Contoh: 30 Nov 17.30
  UTC = 1 Des 00.30 WIB → masuk Desember.
- **Overflow**: total ditahan di batas `Long` dan diberi tanda `hasOverflow`
  (butuh > 9,2 juta transaksi bernominal maksimum, praktis tidak terjadi).
- **Interface** `SessionSource` dan `TransactionStore` supaya ViewModel bisa
  diuji dengan versi palsu tanpa Firebase.

## 7. Halaman diagnostik (debug-only)

- Ada di `app/src/debug`; build release memakai versi kosong `app/src/release`.
- Menampilkan ringkasan `TransactionCalculator` (pemasukan, pengeluaran,
  saldo), 3 bulan terbaru `TransactionGrouping`, status listener (server/
  cache, pending, dokumen dilewati beserta alasannya), dan tombol "Coba lagi".
- Pengaman tulis berlapis: build debug saja; centang "Saya memakai akun uji"
  (reset setiap ganti akun); Edit/Hapus hanya untuk `[UJI]`; tidak ada hapus
  semua transaksi; pembersih data uji memakai konfirmasi berisi jumlah; hasil
  sebagian dilaporkan; tidak ada data yang dibuat otomatis.
- Uji dijalankan di akun uji khusus (mis. email alias `+mt1`), bukan akun
  berisi data asli.

## 8. Daftar uji

### Unit test (`.\gradlew testDebugUnitTest --rerun`)
Target **100 test**: 28 dari Tahap 3 + 72 dari Tahap 4 (Mapper 8, Validator 8,
Rupiah 3, Calculator 5, Grouping 6, ViewModel 34, SessionNumbering 4,
PendingWritesText 4).

Test baru penyempurnaan akhir: keluar-masuk UID sama (aksi sesi lama
ditolak; terdeteksi walau nilai keluar terlewat; pesan antre sesi lama
dibuang; token lama tidak mengganggu); hasil akhir server tetap sampai ke
akun yang sama tetapi tidak ke akun lain; status pending TIDAK PASTI saat
data belum termuat; operasi yang sedang dikirim terhitung walau listener
error; `waitForPendingWrites` selesai tapi ada penolakan → bukan sukses;
hasil tiba sebelum pemanggil lanjut → tidak ada sisa pending; penolakan
menghapus pending; dua hapus pada ID sama dilacak terpisah; pembatalan
penungguan tidak menghapus pelacakan.

Test ViewModel baru di final fix: aksi akun lama ditolak; pesan antre akun A
tidak tampil di B; login ulang UID sama tidak merusak status menyimpan;
hapus tertunda dihitung lalu hilang; pending dari metadata snapshot; tamu
"Kirim dulu" yang timeout; ringkasan & grup bulan dari state yang sama;
ViewModel dibersihkan menghentikan listener. Semua ViewModel uji dibersihkan
di `@After`.

### Uji manual di HP (akun uji)
| No | Langkah | Harapan |
|---|---|---|
| T1 | Login akun uji | Kartu "Diagnostik Transaksi (debug)"; ringkasan; "Sumber: server" |
| T2 | Tanpa centang "akun uji" | Tombol tambah, Edit, Hapus nonaktif |
| T3 | Centang → + Pemasukan | Snackbar hijau; baris +Rp150.000; ringkasan pemasukan +Rp150.000 |
| T4 | Firestore Console | Dokumen 5 field: amount 150000 (number), date (timestamp), type, category, title |
| T5 | + Pengeluaran | Saldo = pemasukan − pengeluaran (mis. Rp125.000) |
| T6 | Edit +Rp1.000 | Nominal & ringkasan berubah; Console ikut berubah |
| T7 | Ubah `amount` dari Console | HP berubah tanpa refresh |
| T8 | Mode pesawat → + Pemasukan | Baris "· menunggu server", "Sumber: cache HP"; ±10 detik → Snackbar netral "Tersimpan di HP, menunggu konfirmasi server…" (bukan hijau). Online lagi → tanda hilang, "Sumber: server" |
| T9 | Keluar → login akun berisi data asli | Data akun uji tidak tampil sesaat pun; centang "akun uji" kosong lagi |
| T10 | Kembali ke akun uji → Hapus data uji | Dialog berisi jumlah; semua [UJI] terhapus |
| T11a | Mode pesawat → Hapus 1 data uji → tunggu ±10 detik | Snackbar netral (bukan hijau); status "N perubahan menunggu konfirmasi server (termasuk 1 hapus)"; online lagi → angka turun ke 0 |
| T11b | Mode pesawat → + Pemasukan → menu Keluar | Dialog berisi jumlah perubahan belum terkirim + tombol "Kirim dulu (maks. 10 detik)". Tekan → ±10 detik → pesan "belum semua terkirim". Tekan Batal (jangan keluar), online lagi |
| T11c | Login TAMU → mode pesawat → + Pemasukan (jika tombol uji tersedia) → Keluar | Peringatan merah "tidak akan pernah terkirim" |
| T11d | Tambah data uji lalu segera Keluar dan masuk akun lain sebelum Snackbar muncul | Snackbar akun sebelumnya tidak muncul di akun baru |
| T13 | Keluar → masuk lagi ke akun uji YANG SAMA secepatnya, saat Snackbar transaksi masih tampil | Snackbar dari sebelum keluar hilang dan tidak muncul lagi |
| T14 | Mode pesawat → + Pemasukan → Keluar → masuk lagi ke akun yang sama (masih offline) → buka dialog Keluar sebelum data termuat | Peringatan tetap muncul (jumlah atau "belum bisa dipastikan"), bukan kosong |
| T15 | Lanjutan T14: online lagi | Data uji terkirim, tanda menunggu hilang; jika ditolak muncul pesan merah untuk akun ini saja |
| T12 | Build release (opsional: Build → Generate Signed/Unsigned, atau ganti Build Variant ke release) | Kartu diagnostik tidak ada |

## 9. Keterbatasan yang tersisa

1. **Proses aplikasi dimatikan.** `trackedWrites` (termasuk hapus
   tertunda) hanya ada di memori. Jika aplikasi ditutup paksa / dimatikan
   sistem sebelum server menjawab: (a) pesan penolakan tidak pernah tampil;
   (b) hapus tertunda tidak lagi dihitung setelah aplikasi dibuka lagi,
   sehingga peringatan keluar bisa menyebut 0 padahal masih ada hapus di
   antrean. Penulisannya sendiri TIDAK hilang: Firestore menyimpannya di
   antrean lokal dan mengirimnya saat aplikasi aktif lagi dengan akun yang
   sama. Tambah/edit tertunda tetap terlihat lewat `hasPendingWrites`, dan
   "Kirim dulu" (`waitForPendingWrites`) tetap menunggu penulisan dari
   sesi aplikasi sebelumnya.
2. Penulisan tertunda milik akun tamu yang sudah logout praktis tidak akan
   terkirim (bagian 5).
3. Dokumen tanpa field `date` tidak terlihat sama sekali (bagian 3).
4. Dokumen yang dilewati tidak ikut saldo dan tidak bisa diedit dari aplikasi.
5. Security Rules belum diuji otomatis (butuh Firebase Emulator).
6. `TransactionViewModelTest` belum pernah dijalankan dengan
   kotlinx-coroutines-test asli; file yang sama lulus dengan pengganti
   sederhana di luar Android Studio.
7. `waitForPendingWrites` menunggu SEMUA penulisan pengguna aktif; batas
   10 detik hanya membatasi tunggu di aplikasi, bukan membatalkan kiriman.
   Hasil per operasi hanya diketahui untuk operasi yang dilacak di proses
   aplikasi saat ini.
8. Nomor sesi dimulai dari 1 setiap aplikasi dibuka (tidak disimpan).
   Ini cukup karena semua yang dibandingkan (pesan, aksi, operasi) juga
   hanya hidup selama proses aplikasi.

## 10. Hasil uji

Diuji oleh pemilik proyek pada 7 Desember 2026 (HP Infinix, build debug):

| Uji | Hasil |
|---|---|
| `.\gradlew testDebugUnitTest --rerun` | BUILD SUCCESSFUL (semua test lulus; jumlah 79 belum dihitung dari laporan XML) |
| Build debug + jalan di HP | Berhasil |
| Data lama | 57 transaksi Flutter terbaca; Pemasukan Rp1.122.000, Pengeluaran Rp1.068.100, Saldo Rp53.900 |
| T8 tambah saat offline | Lulus: Snackbar netral "Tersimpan di HP…", "Sumber: cache HP", 1 perubahan menunggu |
| T11a hapus saat offline | Lulus: "0 dihapus, 1 menunggu server (dari 1)"; online → "Sumber: server", data uji hilang |
| T11b Keluar saat ada perubahan tertunda | Lulus: dialog menampilkan "Ada 1 perubahan… BELUM terkirim" + tombol "Kirim dulu" |
| T9 / T11d pindah akun, tombol "Kirim dulu", T11c tamu, T11 build release | **Belum diuji** (ditunda ke audit akhir atas keputusan pemilik proyek) |
| Pengiriman ulang perubahan tertunda setelah login ulang akun yang sama | **Belum diverifikasi** |

Catatan: uji dilakukan di akun yang berisi data asli. Data lama tidak
berubah; satu data `[UJI]` Rp150.000 yang ditambah saat offline sebelum
keluar masih di antrean lokal HP dan harus dihapus lewat "Hapus data uji"
setelah login ulang.
