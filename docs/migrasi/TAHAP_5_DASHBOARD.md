# Money Tracker — Tahap 5: Dashboard dan Transaksi

Status (7 Desember 2026):
- **BELUM di-build/diuji di Android Studio.**
- Versi 2: dibangun di atas **penyempurnaan akhir Tahap 4** (identitas sesi
  `SessionKey`, pelacakan penulisan, `PendingWriteStatus`). Patch Tahap 4
  itu WAJIB dipasang lebih dulu.
- Logika murni + ViewModel sudah dijalankan di luar Android Studio (Kotlin
  2.4.21 + kotlinx-coroutines 1.11.0, pengganti sederhana untuk JUnit,
  `ViewModel`, kotlinx-coroutines-test): 99/99 test terkait lulus. Kode
  Compose (layar) belum bisa dikompilasi di luar Android Studio; hasil
  sebenarnya dari Gradle.
- Audit Tahap 4 yang tertunda (T9, T11c, T11d, tombol "Kirim dulu", build
  release, pengiriman ulang setelah login) ditunda ke audit akhir atas
  keputusan pemilik proyek.

## 0. Final fix (audit Tahap 5)

Status: **BELUM di-build/diuji di Android Studio.** Di luar Android Studio
(Kotlin 2.4.21 + kotlinx-coroutines 1.11.0, pengganti sederhana JUnit /
`ViewModel` / coroutines-test): 116/116 unit test terkait lulus. Tidak ada
test Compose/instrumentasi; perilaku layar diuji manual (bagian 4, U1–U10).

| No | Temuan | Valid? | Perbaikan |
|---|---|---|---|
| 1 | Form mengamati `formResult` dan `isSaving` terpisah; `isSaving` bisa jadi false sebelum hasil terlihat → form berhenti menunggu, hasil terlewat, pengguna bisa simpan lagi | **Ya** (dua StateFlow turunan, urutan pembaruannya tidak dijamin) | Satu sumber: `formRequests: Map<requestId, FormRequestState>` (`Running` → `Finished(status, errorMessage)`), dicatat SEBELUM ID dikembalikan. Form mencocokkan ID **dan** `SessionKey`, menutup lembar hanya saat `Finished` sukses, tetap terbuka (isian utuh) saat gagal. `Finished.status` membedakan SYNCED vs PENDING_SYNC. Submit ganda ditolak di form (`requestId` terisi) dan di ViewModel (operasi lain berjalan) |
| 2 | Simpan dari form selalu membuat ID baru | **Ya** (risiko dobel jika hasil sebelumnya belum pasti, terutama setelah proses dipulihkan, karena antrean Firestore tetap ada) | `reserveTransactionId()` sekali per form TAMBAH, disimpan di draf, dipakai di SETIAP percobaan simpan (`set()` ke ID sama = menimpa). Form baru = tindakan baru = ID baru |
| 3 | Dialog hapus di riwayat ditutup tanpa tahu aksinya dimulai | **Ya** (sibuk → `null` tanpa pesan) | Tombol Hapus nonaktif selama `isSaving` + keterangan; ViewModel kini SELALU memberi pesan jika aksi di luar form tidak bisa dimulai (`MSG_BUSY`, `MSG_STALE_ACTION`, `MSG_NOT_READY`); aksi terikat `ready.owner` (SessionKey) |
| 4 | Pemulihan state & pergantian akun | Sebagian sudah benar (state layar di-key sesi); celah: draf form tidak memeriksa pemilik, `requestId` lama bisa dianggap baru setelah proses dipulihkan | Draf form = satu `TransactionFormDraft` (Serializable) lewat `Saver` yang memulihkan HANYA jika `ownerUid` dan `targetId` sama. ID permintaan memuat ID instance ViewModel, jadi ID dari proses lama tidak pernah cocok → form menampilkan "hasil belum diketahui" dan TIDAK menyimpan ulang otomatis. `guestLoginMode` dan dialog keluar kini di-key `SessionKey` |
| 5 | `hasPendingWrites` true tetapi `pendingCount` 0 dianggap tersinkron | **Ya** | `Ready.hasUncountedPendingWrites` / `hasUnconfirmedChanges`; banner tetap tampil ("Ada perubahan yang masih menunggu konfirmasi server."); `PendingWriteStatus(isCertain = false, isLoaded = true)` sehingga peringatan keluar tetap muncul dengan teks "jumlah pastinya tidak diketahui" |
| 6 | Pull-to-refresh | Fitur Flutter (di Flutter hanya animasi) | `PullToRefreshBox` (Material 3) → `refresh()` memasang ulang listener untuk sesi aktif TANPA mengosongkan data; `flatMapLatest` melepas listener lama dulu (tidak ada listener ganda); indikator berhenti saat data/error dari listener baru tiba, sesi berganti, atau 10 detik |
| 7 | Persiapan Tahap 6/7 | — | Tidak ada implementasi. Tahap 6: `item(key = "chart")` setelah kartu saldo di `DashboardContent`, memakai `ready.summary`/`ready.monthlyGroups`. Tahap 7: `TransactionForm.initial` cukup ditambah parameter prefill (pola Flutter `existing ?? scannedData`), form tetap mode Tambah dengan ID yang dipesan |

File final fix:
| File | Aksi |
|---|---|
| `viewmodel/TransactionViewModel.kt` | Diubah: `FormRequestState`/`formRequests`/`consumeFormRequest`, `reserveTransactionId`, `canStartWrite` + `MSG_BUSY`, `refresh`/`isRefreshing`, `hasUncountedPendingWrites`, `PendingWriteStatus.isLoaded`. Arsitektur `SessionKey` + `trackedWrites` Tahap 4 TIDAK berubah |
| `domain/TransactionForm.kt` | Diubah: `TransactionFormDraft`, `newDraft`, `restoreDraft` |
| `ui/transaction/TransactionFormSheet.kt` | Diubah: draf tunggal + `Saver`, cocokkan `formRequests`, ID dipesan, anti submit ganda |
| `ui/transaction/DeleteTransactionDialog.kt` | Diubah: `isBusy` |
| `ui/home/HomeScreen.kt` | Diubah: pull-to-refresh, dialog hapus menunggu `isSaving`, banner `hasUnconfirmedChanges`, catatan slot grafik |
| `ui/home/DashboardComponents.kt` | Diubah: `SyncStatusBanner(hasUncountedPending)` |
| `ui/home/DashboardTexts.kt` | Baru: `syncStatusParts` (bisa diuji) |
| `ui/home/AccountSheet.kt`, `ui/MoneyTrackerApp.kt` | Diubah: state di-key `SessionKey` |
| `ui/components/PendingWritesText.kt` | Diubah: teks untuk pending tak terhitung |
| Test | `TransactionViewModelTest` 38 → 46, `TransactionFormTest` 11 → 15, `PendingWritesTextTest` 4 → 5, `DashboardTextsTest` 4 (baru) |

Tidak ada file dihapus. Tidak ada perubahan dependency, rules, atau database.

## 0C. Pemeriksaan tiga skenario form (audit ke-3)

Ketiganya **valid** dan diperbaiki terfokus (tanpa mengubah arsitektur):

| No | Skenario | Masalah di kode sebelumnya | Perbaikan |
|---|---|---|---|
| 1 | Transaksi sedang dihapus dari form, lalu HP diputar | `HomeScreen` mengambil transaksi dengan `remember(target)` dari `ready.items`. Setelah rotasi, `remember` dihitung ulang; transaksi sudah hilang (Firestore menghapus lokal dulu) → form ditutup, draf & `requestId` hilang, hasil hapus (termasuk penolakan) tidak pernah tampil | Form memakai **`targetId`** sebagai identitas, bukan objek transaksi. Draf dipulihkan jika pemilik & `targetId` sama walaupun transaksinya tidak ada (`TransactionForm.restoreDraft/draftFor`). Form edit hanya ditutup karena transaksi hilang jika daftar termuat DAN tidak ada permintaan/pesan/penutupan berjalan (`shouldCloseForMissingTarget`) |
| 2 | Listener jadi Loading/Error pada sesi yang sama | Form hanya dipasang saat `ready != null`; keluar dari komposisi = state `rememberSaveable` dibuang (draf & `requestId` hilang) | Form dipasang selama ada target dan sesi aktif (`state != NoUser`), dengan `listLoaded = ready != null`. Saat Loading/Error, hilangnya transaksi tidak dianggap terhapus. Pergantian sesi tetap membuang semua draf (`formTarget` di-key `SessionKey`, `formRequests` sesi lain dibersihkan) |
| 3 | Hasil sukses diterima, lalu animasi tutup | `requestId` dikosongkan sebelum `hide()` selesai → tombol Simpan aktif lagi selama animasi; rotasi di tengah animasi membuat form muncul lagi (hasil sudah diambil) | Draf punya `closing` (ikut disimpan). Sukses → `closing = true`; form terkunci (`isLocked`) dan `LaunchedEffect(closing)` menjalankan `hide()` lalu menutup. Setelah rotasi, efek itu berjalan lagi dari draf yang dipulihkan, jadi form tetap berakhir tertutup |

File: `ui/home/HomeScreen.kt`, `ui/transaction/TransactionFormSheet.kt`,
`domain/TransactionForm.kt`, test `TransactionFormTest` (15 → 20),
`TransactionViewModelTest` (46 → 47). Di luar Android Studio: 122/122 test
terkait lulus; belum di-build di Android Studio.

Cakupan Tahap 5 (prompt proyek): dashboard, kartu saldo, pemasukan,
pengeluaran, riwayat transaksi, pengelompokan bulanan, form tambah, form
edit, konfirmasi hapus. **Tidak termasuk**: grafik (Tahap 6), Scan Struk
(Tahap 7), profil lengkap (Tahap 8).

## 1. Perubahan file

### File baru
| File | Fungsi | Padanan Flutter |
|---|---|---|
| `ui/home/HomeScreen.kt` | Dashboard: app bar, kartu saldo, status, riwayat per bulan, tombol +, form, dialog hapus, lembar akun | `home_screen.dart` (`HomeScreen`) |
| `ui/home/DashboardComponents.kt` | `BalanceCard`, `AutoShrinkText`, `SyncStatusBanner`, `SkippedDocumentsWarning`, `HistoryHeader`, `MonthHeader`, `TransactionTile`, `EmptyHistory`, `DashboardLoading`, `DashboardError` | `_BalanceCard`, `_SummaryItem`, `_MonthHeaderCard`, `_TransactionTile`, `_EmptyState` |
| `ui/home/AccountSheet.kt` | Lembar Akun (dari ikon profil): info akun, Daftar/Masuk untuk tamu, diagnostik (debug), Keluar dengan `PendingWritesWarning` | `profile_sheet.dart` (versi sederhana; dirapikan Tahap 8) |
| `ui/transaction/TransactionFormSheet.kt` | Form tambah/edit dalam bottom sheet + date picker | `add_transaction_sheet.dart` |
| `ui/transaction/DeleteTransactionDialog.kt` | Konfirmasi hapus | dialog "Hapus Transaksi?" |
| `ui/components/RupiahVisualTransformation.kt` | Tampilan titik ribuan di field nominal | `rupiah_input_formatter.dart` |
| `domain/TransactionForm.kt` | Logika form (isi awal, ganti jenis, kategori kustom, validasi) + `TransactionDatePolicy` (rentang date picker) | `_AddTransactionSheetState` |
| `utils/RupiahInput.kt` | Digit mentah, format titik, pemetaan posisi kursor | `RupiahInputFormatter` |
| `utils/DateLabels.kt` | "21 Sep 2026, 23.36" dan "Senin, 7 Desember 2026" | `DateFormat(..., 'id_ID')` |
| Test: `RupiahInputTest` (6), `DateLabelsTest` (3), `TransactionFormTest` (11) | | |

### File diubah
| File | Perubahan |
|---|---|
| `viewmodel/TransactionViewModel.kt` | `FormResult(requestId, owner: SessionKey, …)` + `formResult` (hanya untuk sesi aktif); `addTransaction` / `updateTransaction` / `deleteTransaction` menerima `fromForm` dan mengembalikan ID permintaan. Perilaku lama (diagnostik, test Tahap 4) tidak berubah karena `fromForm` default `false` |
| `ui/MoneyTrackerApp.kt` | Memanggil `HomeScreen`; diagnostik pindah ke lembar Akun |
| `test/.../TransactionViewModelTest.kt` | +4 test form (34 → 38) |

### File dihapus
- `app/src/main/java/com/example/moneytracker/ui/home/HomePlaceholderScreen.kt`
  (layar sementara Tahap 3–4; isinya pindah ke `AccountSheet.kt`).

Tidak ada perubahan dependency, versi Gradle/AGP/Kotlin/SDK, `firestore.rules`,
maupun database.

## 2. Bug Flutter yang diperbaiki di tahap ini

| Kode (Tahap 1) | Masalah Flutter | Perbaikan |
|---|---|---|
| B11 | Error simpan/update ditelan; sheet selalu ditutup | Sheet hanya ditutup jika berhasil (atau tersimpan di HP menunggu server). Gagal → pesan merah di dalam form, isian tetap. Selama menyimpan sheet tidak bisa ditutup |
| B12 | Error stream tampil sebagai "Belum ada transaksi" | `DashboardError` terpisah dari `EmptyHistory`, dengan tombol "Coba lagi" |
| B16 | Backspace setelah titik "macet" | Field menyimpan digit mentah; titik hanya tampilan (`VisualTransformation`) |
| B22 | Tanggal sebelum 2000 → assertion date picker | Rentang pilih 1 Jan 2000 s.d. hari ini + 365 hari; tanggal lama di luar rentang membuat picker dibuka di bulan ini tanpa pilihan (tidak crash) dan tanggal lama tetap tersimpan kecuali diganti |
| B23 | Saldo 30sp bisa terpotong | `AutoShrinkText`: mengecil 10% per langkah sampai muat, minimal 18sp (saldo) / 10sp (pemasukan & pengeluaran) |

## 3. Keputusan desain

1. **Hasil form lewat `formResult`.** Setiap aksi form mendapat ID permintaan
   (token tulis Tahap 4). Form menunggu `formResult` dengan ID yang sama;
   hasil milik UID lain disembunyikan. Error form TIDAK dikirim ke Snackbar
   (Snackbar tertutup lembar form), sukses tetap dikirim ke Snackbar
   supaya terlihat setelah form tertutup.
2. **Offline**: penyimpanan menunggu konfirmasi server paling lama 10 detik
   (batas Tahap 4). Saat offline, tombol berputar ±10 detik, lalu form
   tertutup dengan Snackbar netral "Tersimpan di HP, menunggu konfirmasi
   server". Ini disengaja: form tidak mengaku "berhasil" sebelum ada
   kepastian, tapi juga tidak menunggu selamanya.
3. **Hapus**: tekan lama tile → dialog konfirmasi (sama dengan Flutter;
   swipe tidak dipakai). Di form edit ada ikon tempat sampah → dialog yang
   sama.
4. **Peringatan dokumen dilewati (syarat Tahap 4)**: jika ada dokumen yang
   tidak bisa dibaca, dashboard menampilkan "N transaksi tidak ikut dihitung
   … saldo mungkin belum lengkap" beserta alasan dan jumlahnya.
5. **Status sinkron**: banner "Menampilkan data yang tersimpan di HP" saat
   data dari cache, dan "N perubahan menunggu konfirmasi server" (termasuk
   hapus tertunda). Tile transaksi yang belum dikonfirmasi diberi
   "· menunggu server".
6. **Kategori kustom**: chip "Lainnya" + field nama kategori (boleh kosong
   → disimpan "Lainnya"). Kategori data lama di luar daftar (mis. "bensin")
   otomatis tampil di chip "Lainnya" saat diedit.
7. **Jam transaksi**: memilih tanggal mempertahankan jam:menit, detik
   dinolkan (sama dengan Flutter). Jam tidak bisa diubah di form (sama
   dengan Flutter).
8. **Lembar Akun sementara**: tombol Keluar dan info akun pindah dari layar
   sementara ke lembar Akun (ikon profil di kanan atas), termasuk peringatan
   perubahan tertunda dari Tahap 4. Diagnostik transaksi (debug saja) juga
   ada di lembar ini.
9. **Pull-to-refresh** (final fix): memasang ulang listener, bukan animasi
   palsu (lihat bagian 0). Jika listener gagal, ada juga tombol "Coba lagi".
10. **Format tanggal manual** (`DateLabels`), sama alasannya dengan
    `RupiahFormatter`: hasil sama di semua HP dan bisa diuji.

## 4. Daftar uji

### Unit test (`.\gradlew testDebugUnitTest --rerun`)
Target **147 test**: 100 (Tahap 3–4, termasuk penyempurnaan akhir) + 47
Tahap 5 (RupiahInput 6, DateLabels 3, TransactionForm 20, DashboardTexts 4,
ViewModel +13 (form, retry, submit ganda, hapus saat sibuk, metadata
pending, refresh, hasil bertahan saat reload), PendingWritesText +1).

Pengujian unit (JVM, `testDebugUnitTest`) TERPISAH dari pengujian layar.
Belum ada test Compose/instrumentasi (butuh perangkat/emulator);
perilaku layar diuji manual dengan tabel D dan U di bawah.

### Uji manual di HP (pakai AKUN UJI)
| No | Langkah | Harapan |
|---|---|---|
| D1 | Login akun uji | Dashboard: kartu saldo gradient, "Riwayat Transaksi · 0 transaksi", maskot kucing, tombol + |
| D2 | + → simpan tanpa isi | Error di field Judul dan Nominal; sheet tetap terbuka |
| D3 | Ketik nominal 1500000 lalu backspace beberapa kali | Tampil 1.500.000; backspace selalu menghapus 1 digit (tidak macet di titik) |
| D4 | Ketik lebih dari 12 digit | Digit ke-13 ditolak |
| D5 | Simpan Pengeluaran "Makan siang" Rp25.000 kategori Makanan | Sheet tertutup, Snackbar hijau; kartu saldo −Rp25.000; muncul header bulan Desember 2026 |
| D6 | Ketuk transaksi → ubah ke Pemasukan, chip Lainnya, kategori "Uji", tanggal 1 Nov | Form edit terisi; setelah Update pindah ke grup November 2026; saldo berubah |
| D7 | Buka tanggal → coba pilih tahun 1999 / lebih dari 1 tahun ke depan | Tidak bisa dipilih |
| D8 | Tekan lama transaksi → Hapus | Dialog "Hapus Transaksi?"; setelah Hapus hilang dari daftar, Snackbar hijau |
| D9 | Mode pesawat → + simpan | Tombol berputar ±10 detik → sheet tertutup, Snackbar netral, banner cache + "1 perubahan menunggu", tile "· menunggu server". Online → banner & tanda hilang |
| D10 | Edit lalu ikon tempat sampah di form | Dialog hapus; setelah Hapus sheet tertutup |
| D11 | Nominal besar (mis. 999.999.999.999) | Saldo mengecil otomatis, tidak terpotong |
| D12 | Ikon profil → lembar Akun → Keluar | Dialog keluar (dengan peringatan jika ada perubahan tertunda) |
| D13 | Putar HP saat form terbuka & terisi | Isian tidak hilang |
| U1 | Form tambah → isi → putar HP → simpan | Isian tidak hilang; tersimpan SEKALI |
| U2 | Mode pesawat → form tambah → simpan → saat tombol berputar putar HP | Setelah ±10 detik form tertutup, Snackbar netral; hanya 1 transaksi |
| U3 | Form tambah, ketuk Simpan berkali-kali cepat | Hanya 1 transaksi |
| U4 | Developer options → "Don't keep activities" ON → form tambah → isi → simpan → tekan Home → buka lagi | Form/hasil tidak menyimpan ulang otomatis; jika form masih ada, pesan "hasil belum diketahui"; simpan lagi tidak membuat dobel. Matikan opsi ini setelah uji |
| U5 | Tekan lama transaksi saat penyimpanan lain sedang berjalan (mode pesawat) | Tombol Hapus nonaktif + "Menunggu perubahan lain…" |
| U6 | Tarik daftar ke bawah (online) | Indikator muncul sebentar lalu hilang; data tetap tampil, tidak kembali ke spinner |
| U7 | Tarik ke bawah saat mode pesawat | Indikator berhenti (data cache / maks. 10 detik); tidak crash |
| U8 | Form edit terbuka → keluar → masuk akun lain | Form/draf akun lama tidak muncul |
| U9 | Keluar lalu masuk lagi ke akun yang sama | Dialog/form dari sesi sebelumnya tidak muncul |
| U10 | Edit transaksi, gagal (mis. dokumen dihapus dari Console lalu Update) | Form tetap terbuka, pesan merah, isian utuh |
| U11 | Mode pesawat → edit transaksi uji → ikon hapus → Hapus → saat tombol berputar putar HP | Form tetap terbuka & terkunci; ±10 detik kemudian tertutup dengan Snackbar netral; transaksi hilang |
| U12 | Form edit terbuka → Akun → (debug) matikan internet lalu tarik refresh / tunggu listener error | Form tetap terbuka dengan isian utuh |
| U13 | Simpan (online) lalu segera ketuk Simpan lagi / putar HP saat lembar sedang menutup | Tidak ada simpan kedua; setelah rotasi lembar tetap tertutup, tidak muncul lagi |
| D14 | (akun berisi data asli, HANYA LIHAT) | 57 transaksi, saldo Rp53.900, grup September & Agustus 2026; kategori lama seperti "bensin" tampil di tile |

## 4B. Perubahan gambar (permintaan pemilik proyek)

- Riwayat kosong memakai foto kucing yang duduk tegak dan menunjuk ke
  kanan-bawah (ke tombol +), sesuai contoh tampilan dari pemilik proyek:
  gambar diambil dari contoh itu, latar dibuat transparan, potongan bawah
  dipudarkan, diperbesar 2× -> `res/drawable-nodpi/cat_pointing.webp`
  (924×946 px), tampil maks. 210dp di tengah di atas teks "Belum ada transaksi…".
- Kucing memegang uang menjadi IKON APLIKASI:
  `res/drawable-nodpi/ic_launcher_cat_foreground.png` (432×432 px, isi di
  zona aman adaptive icon) + latar `@color/ic_launcher_background`
  (#DDE6ED = OffWhite). `mipmap-*/ic_launcher(.webp|_round.webp)` dibuat ulang
  dari gambar yang sama. Ikon template Android (`drawable/ic_launcher_*.xml`)
  dihapus. Lapisan monochrome (ikon bertema Android 13+) tidak dipakai.
- Hak gambar: gambar kucing menunjuk dipasok pemilik proyek; jika aplikasi
  dirilis publik, pastikan izin penggunaannya.

## 5. Keterbatasan

1. Kode Compose belum pernah dikompilasi; ada kemungkinan kecil error
   kompilasi karena perbedaan API Material 3 pada BOM 2026.02.01.
2. Saat offline, simpan butuh ±10 detik sebelum form tertutup (bagian 3 no. 2).
3. Jam transaksi tidak bisa diubah (sama dengan Flutter).
4. `AutoShrinkText` menghitung ulang hanya saat teks berubah; jika lebar
   layar berubah (putar HP) ukuran huruf tidak membesar lagi sampai teks
   berubah.
5. Lembar Akun masih sederhana; tampilan profil final di Tahap 8.

## 6. Hasil uji

Belum ada — diisi setelah pengujian di Android Studio.
