# Money Tracker — Tahap 9 UI/UX (source lengkap kumulatif)

**Tambahan audit pada paket ekspor ini (12 Desember 2026):** Paket ini berisi delapan file Kotlin lengkap dan dokumentasi, dibentuk menggunakan installer asli Work terhadap arsip `MoneyTracker_Native_Kotlin_Tahap8.zip` yang tersedia dalam percakapan ini (154 file, CRC ZIP valid). Ketiga hash baseline dan kelima transformasi lolos, 8/8 unit test Python installer lulus; penerapan pada salinan baseline dan pemeriksaan ulang juga berhasil (0 perubahan tersisa). Semua file Kotlin dalam ZIP ekspor sama persis dengan keluaran installer. Tidak ada perubahan tambahan pada kode Kotlin. Baseline tersebut merupakan rekonstruksi arsip Tahap 1–8, bukan verifikasi langsung terhadap tag `tahap-8` di laptop pengguna. Cadangkan dan periksa perbedaan source lokal sebelum menyalin delapan file. Build Gradle, lint, serta pengujian Android/Firebase/perangkat belum dijalankan. 

**Catatan membaca laporan:** Bagian di bawah adalah laporan Work asli untuk kit installer `MoneyTracker_Tahap9_FinalComplete.zip`. Keterangan mengenai kegagalan akses arsip, struktur kit, dan instruksi Python merujuk pada lingkungan Work sebelumnya, bukan paket source lengkap ini. Installer tidak perlu dijalankan untuk memakai ZIP ekspor ini.

---

# Money Tracker — Tahap 9 UI/UX (paket kumulatif dengan validasi baseline)

**Tanggal audit:** 12 Desember 2026  
**Status:** PERBAIKAN KODE TERARAH DISEDIAKAN; **build Android, regresi Firebase, dan pengujian perangkat BELUM dilakukan.**  
**PENTING:** hasilnya memakai installer yang memeriksa baseline sebelum mengubah kode. Jangan mengekstrak ZIP langsung menimpa project tanpa langkah pemeriksaan di bawah. Pembuatan ZIP penuh secara langsung dari baseline lokal tidak dimungkinkan karena arsip TAR.GZ tidak ter-mount ke runtime ini.

## 1. Akses sumber dan tingkat kepercayaan

Langkah pertama yang sudah **benar-benar dijalankan**:

- Memeriksa isi `/mnt/data` dengan container serta Python, dan membaca dua path yang diberikan persis:
  - `/mnt/data/MoneyTracker_Native_Kotlin_Tahap8.tar.gz`: **tidak ada pada filesystem aktif**.
  - `/mnt/data/MoneyTracker_Flutter_Reference.tar.gz`: **tidak ada pada filesystem aktif**.
- Menemukan `MoneyTracker_Tahap9.zip` lama, `MoneyTracker_Tahap8_FinalComplete.zip`, dan berkas patch Tahap 8; memeriksa berkas terkait.
- Mengakses source alternatif dari File Library:
  - `MoneyTracker_Kotlin_Tahap8_dan_Patch9_Source.txt` dengan penanda `BEGIN FILE` / `END FILE`.
  - `MoneyTracker_Flutter_Source.txt` dengan penanda path asli.
- Sumber TXT menyebut secara eksplisit bahwa Native Kotlin **rekonstruksi dari paket-paket lama**, bukan ekspor langsung dari tag lokal `tahap-8`. Aset biner/secret tidak disertakan dalam TXT.

**Tidak bisa diverifikasi:** CRC TAR.GZ terbaru, hitungan fisik **154 file Kotlin/Android** dan **26 file Flutter** yang disebutkan pengguna, semua aset biner, commit/tag laptop asli, serta kompatibilitas bit-identik terhadap semua file di tag tersebut. Source TXT berguna untuk audit kode dan transformasi terarah, **bukan** untuk mengklaim ekstraksi atau build proyek penuh.

## 2. Audit sebelum perubahan dan perbandingan referensi Flutter

| Layar/komponen | Temuan berbasis source yang tersedia | Keputusan Tahap 9 |
|---|---|---|
| `LoginScreen.kt` | Login sudah mempunyai validasi, scroll, focus/IME actions, serta Google/Tamu. Tombol utama memakai `.height(54.dp)` dan root belum mempertimbangkan `imePadding()`. | Tinggi minimum 54dp; tambahkan padding IME, **tanpa** mengubah mekanisme autentikasi. |
| `TransactionFormSheet.kt` | Form menyimpan draf, mengunci penyimpanan ganda, memiliki kategori kustom/date picker/scroll. Tombol Simpan/Update masih `.height(52.dp)`. | Ubah tinggi tetap menjadi minimum 52dp; semua event dan validasi tetap sama. |
| `ReceiptScanComponents.kt` | Pilihan kamera/galeri belum memberi pemberitahuan pemrosesan AI; sheet belum scrollable; deskripsi berkonstras relatif rendah. | Tambah catatan privasi sebelum pilihan sumber, scroll, tingkatkan kontras, dan scroll untuk teks error. |
| `SummaryChartCard.kt` | Ada dua donut, layout legenda responsif, data top-3 + Lainnya, worm indicator animasi titik → memanjang → titik; teks kosong memakai alpha 0,45. | Tingkatkan opasitas pesan kosong menjadi 0,82; **animasi worm, algoritma, dan halaman grafik tidak diubah**. |
| `DashboardComponents.kt` | Sudah memakai `AutoShrinkText` untuk Rupiah panjang, empty/loading/error terpisah. | Pertahankan, pengujian visual tetap perlu. |
| `HomeScreen.kt` | Sudah memuat `LazyColumn`, pull-to-refresh, pengelompokan bulan, FAB plus/scan, avatar/akun; state dipisah menurut sesi. | Pertahankan; tidak ada bukti yang cukup untuk perubahan logika/animasi. |
| `DashboardTexts.kt` | Utilitas teks terkait sinkronisasi/perubahan tertunda tersedia dalam referensi. | Pertahankan; penggunaan di perangkat perlu diperiksa. |
| `DeleteTransactionDialog.kt` | Peringatan memasukkan judul transaksi yang bisa panjang; konten dialog belum scrollable. | Tambah scroll pada konten teks, tanpa mengubah aksi Hapus/Batal. |
| `MoneyTrackerApp.kt` | Patch Tahap 9 terdahulu menambah tinggi minimum pemulihan dan kontras loading. | Pertahankan kode lengkap patch sebelumnya. |
| `AuthDialogs.kt` | Patch terdahulu membuat isi peringatan panjang scrollable dan dialog reset password ramah keyboard. | Pertahankan pesan penting/konfirmasi. |
| `AccountSheet.kt` | Patch terdahulu mengatur wrapping identitas, tombol tinggi minimum, dialog logout. | Pertahankan. |
| `Color.kt`, `Theme.kt`, `Type.kt`, `Shape.kt` | Palet Flutter/navy-slate-greyish-offwhite, terang tetap, Roboto bundel, dan radius bersama sudah tersedia. | **Tidak diubah**. Warna tetap sesuai identitas Money Tracker. |
| `MainActivity.kt` | Sudah memakai `enableEdgeToEdge` dan `SystemBarStyle.light` dengan scrim navigasi. | **Tidak diubah**; pengujian status/nav bar nyata diperlukan. |
| `ui/components/` | Snackbar dan peringatan tertunda memiliki struktur state/UID; tidak ada bukti yang membenarkan penggantian. | Dipertahankan. |

**Referensi Flutter:** `lib/screens/login_screen_custom.dart`, `home_screen.dart`, `add_transaction_sheet.dart`, `summary_chart.dart`, `profile_sheet.dart`, `lib/utils/app_colors.dart`. Kesamaan yang dipertahankan meliputi lembar masukan/pengeluaran, dua donut, masker Rupiah, warna, label Bahasa Indonesia, foto struk → form manual-review, serta maskot kucing. Source TXT tidak menyediakan hasil rendering/screenshot; ini **perbandingan implementasi, bukan uji visual**.

## 3. Perubahan yang dirancang

Ada **8 source Kotlin UI** yang terkena penyempurnaan (3 source lengkap dari patch parsial, 5 file hasil penggantian pola terverifikasi). Semua perubahan hanya berada di `ui/`.

| File Kotlin | Tindakan |
|---|---|
| `ui/MoneyTrackerApp.kt` | Salin source lengkap patch parsial Tahap 9. |
| `ui/auth/AuthDialogs.kt` | Salin source lengkap patch parsial Tahap 9. |
| `ui/home/AccountSheet.kt` | Salin source lengkap patch parsial Tahap 9. |
| `ui/auth/LoginScreen.kt` | `.height(54.dp)` → `.heightIn(min = 54.dp)` dan `imePadding()` pada kontainer. |
| `ui/transaction/TransactionFormSheet.kt` | `.height(52.dp)` → `.heightIn(min = 52.dp)`. |
| `ui/scanner/ReceiptScanComponents.kt` | Pemberitahuan privasi, scroll sheet/dialog error, kontras keterangan. |
| `ui/home/SummaryChartCard.kt` | Kontras empty state ditingkatkan; animasi worm sama. |
| `ui/transaction/DeleteTransactionDialog.kt` | Konten teks dialog dapat discroll untuk judul panjang/font besar. |

**DILARANG TERUBAH** dan tidak ditargetkan installer: `AppContainer`, semua `viewmodel/`, `data/`, `domain/`, `SessionKey`, `GuestTransferManager`, `GuestSafeWriteCoordinator`, `ReceiptParser`, Gemini, Firebase Auth/Firestore, Keystore, Rules, Gradle, seluruh test lama, gambar kucing, font, maskot, dan aset lainnya.

## 4. Penerapan aman pada tag Tahap 8 asli

ZIP ini adalah **kit pembentuk patch**, bukan ZIP yang boleh langsung ditimpa ke project. Alasannya: hanya 3 source Kotlin utuh Tahap 8 yang tersedia sebagai file runtime. Untuk 5 source Kotlin lainnya tersedia TXT sehingga perubahan dibuat **dari file asli di project pengguna** menggunakan `tools/apply_tahap9.py`. Installer menolak jika pola kode tidak persis sama atau jika hash tiga file lama berbeda.

**Windows PowerShell (tidak memakai Git atau mengakses GitHub):**

1. Cadangkan folder project Android Studio lokal.
2. Ekstrak `MoneyTracker_Tahap9_FinalComplete.zip` **ke folder terpisah**, misalnya `C:\Temp\MoneyTracker_Tahap9_Patch`. **Jangan** langsung menimpa root project.
3. Dari folder hasil ekstraksi, jalankan pemeriksaan:

   ```powershell
   python .\tools\apply_tahap9.py --project "D:\AndroidStudioProjects\MoneyTracker" --check
   ```

4. Jika lolos dan ingin file final dalam struktur Android Studio, jalankan ekspor (tidak mengubah project):

   ```powershell
   python .\tools\apply_tahap9.py --project "D:\AndroidStudioProjects\MoneyTracker" --export-zip "D:\MoneyTracker_Tahap9_KodeLengkap.zip"
   ```

   Ekspor memuat **8 Kotlin full source dan dokumentasi** yang telah diterapkan terhadap source target yang benar, sehingga bisa diaudit sebagai paket patch bersih.

5. Jika memilih langsung menerapkan ke proyek:

   ```powershell
   python .\tools\apply_tahap9.py --project "D:\AndroidStudioProjects\MoneyTracker" --apply
   ```

6. Jika `--check` menolak, **jangan memaksa menimpa**. Itu menunjukkan beda versi/tag atau perubahan lokal; periksa kode dulu. Tidak ada solusi otomatis yang aman untuk menebak perbedaan bisnis.

## 5. Hasil pemeriksaan yang benar-benar dijalankan

| Pemeriksaan | Hasil | Catatan |
|---|---|---|
| Membuka TAR.GZ Native/Flutter | **Tidak tersedia** | Dua path unggahan tidak ter-mount. CRC dan hitungan 154/26 tidak bisa diverifikasi. |
| Pencarian source alternatif TXT | **Berhasil** | Kode UI dan referensi Flutter dapat dibaca sebagai teks berpath; tidak ada aset biner. |
| Unit test Python perubahan UI (installer) | **8/8 lulus** | Ini menguji transformasi string yang dijaga konteks; **bukan** Android unit test. |
| Simulasi `--check` lalu `--apply` dengan fixture | **Lulus** | File baseline 3 source dari patch Tahap 8 yang tersedia; 5 source tambahan adalah fixture pola terarah. |
| Simulasi idempotensi | **Lulus** | Pemeriksaan ulang sesudah penerapan menyatakan 0 perubahan. |
| Simulasi konflik/hash lokal | **Lulus: ditolak aman** | Installer tidak menimpa file dengan hash tak dikenal. |
| `testDebugUnitTest --rerun-tasks` | **Belum** | Android project lengkap dan Gradle wrapper tidak ter-mount. |
| `assembleDebug` | **Belum** | Sama. |
| `lintDebug` | **Belum** | Sama. |
| Firebase, AI, emulator, HP fisik | **Belum** | Tidak ada bukti integrasi/perangkat. |
| Unit test Tahap 8 (klaim 131) | **Tidak dijalankan ulang** | Test lama tidak disentuh; jangan menganggap 131/131 telah diverifikasi di sini. |

## 6. Checklist pengujian manual (SEMUA BELUM DILAKUKAN)

Lakukan pada lebar 320dp, 393dp, 600dp; font scale 100%, 130%, 150%, 200%; dan IME terbuka/tertutup.

- [ ] Login, registrasi: tombol tidak memotong teks; bisa scroll dengan IME, Google/Tamu/reset password tetap bekerja.
- [ ] Reset password dan dialog transfer: peringatan panjang lengkap, tombol Batal/Konfirmasi terjangkau.
- [ ] Profil: nama, email, UID panjang membungkus; tombol 48dp+, peringatan tamu/log out tidak terpotong.
- [ ] Dashboard: nominal sangat panjang, saldo/pemasukan/pengeluaran, pengelompokan bulan, loading/error/empty state, maskot kucing, FAB tambah/scan, tarik refresh.
- [ ] Dua donut chart: data kosong, nol, kategori sedikit/banyak, top 3 + Lainnya; legenda tidak terpotong, worm berubah bulat–memanjang–bulat, animasi bisa dibatasi sistem.
- [ ] Form: keyboard tampil, nominal Rupiah panjang, kategori custom, date picker, edit/hapus, error validasi, simpan/update dan loading, rotasi selama submit.
- [ ] Scan: catatan privasi terlihat sebelum memilih kamera/galeri; baca foto, batal, error bukan-struk/koneksi; hasil hanya *prefill*, tidak auto-save.
- [ ] Dialog hapus: judul transaksi sangat panjang dan font 200%; pesan bisa dibaca dan aksi aman.
- [ ] TalkBack: tombol ikon punya label, state tidak hanya dibedakan warna, setiap area klik relevan ≥48dp.
- [ ] Status bar, navigation bar, gesture bar dan edge-to-edge pada API 26, 29, 35+.
- [ ] Sesi tamu → login Google/email → pemulihan transfer; periksa checkpoint/conflict dan tidak ada data lintas UID.
- [ ] `gradlew.bat testDebugUnitTest --rerun-tasks`, `gradlew.bat assembleDebug`, `gradlew.bat lintDebug` dari project asli.

## 7. Batasan dan keputusan final teknis

- Karena TAR asli tidak tersedia, **belum terbukti patch bisa diterapkan ke project lokal tag Tahap 8**. Installer sengaja memeriksa kompatibilitas dan menghentikan proses jika tidak cocok.
- Source alternatif Kotlin adalah rekonstruksi paket sebelumnya menurut dokumentasinya sendiri; tidak digunakan sebagai pengganti project Android Studio asli.
- **Tidak ada klaim** bahwa UI sudah diuji pada emulator atau HP. Tidak ada screenshot dari build APK.
- Jika semua guard lolos, `--export-zip` membuat ZIP berisi kode lengkap **sesuai kondisi asli project pengguna** tanpa menyentuh repository GitHub ataupun data transaksi.
- Tidak ada langkah Tahap 10.
