# Money Tracker — Tahap 6: Grafik Keuangan

Status (7 Desember 2026, setelah Final Fix):
- **BELUM di-build/diuji di Android Studio.**
- Logika grafik (`FinancialChart`) sudah dijalankan di luar Android Studio
  (Kotlin 2.4.21, pengganti sederhana JUnit): 21/21 test lulus. Kode layar
  (Compose: animasi, layout, TalkBack) baru terbukti setelah build Gradle dan
  uji di HP — belum ada test Compose yang dijalankan.
- Dibangun di atas Tahap 5 (termasuk FinalFix, FinalFix2, dan perubahan gambar).

Cakupan (prompt proyek bagian 16): kartu "Ringkasan Keuangan" dua halaman
yang bisa digeser, donut pemasukan vs pengeluaran, donut pengeluaran per
kategori (3 terbesar + Lainnya), nominal & proporsi, legend, penanda halaman,
memakai data transaksi asli, menangani total nol / kategori kustom / data kosong.

## 1. File

| File | Aksi | Padanan Flutter |
|---|---|---|
| `domain/FinancialChart.kt` | Baru: `ChartSlice`, `ChartData` (+ `isApproximate`), `incomeVsExpense`, `expenseByCategory`, `percentages`, `fractions` | perhitungan di `summary_chart.dart` |
| `ui/home/SummaryChartCard.kt` | Baru: kartu, `HorizontalPager`, donut Canvas beranimasi, legend, penanda halaman | `SummaryChart`, `_IncomeExpenseDonutPage`, `_CategoryBreakdownDonutPage`, `_LegendRow`, `_PageDotIndicator` |
| `ui/home/HomeScreen.kt` | Diubah: kartu dipasang setelah kartu saldo, diberi `owner = ready.owner` | posisi `SummaryChart` di `home_screen.dart` |
| `test/.../domain/FinancialChartTest.kt` | Baru (21 test) | — |

Tidak ada file dihapus. **Tidak ada dependency baru**: donut digambar dengan
Compose Canvas, animasi memakai `Animatable` (compose-animation, sudah
terbawa Material 3), `HorizontalPager` dari `androidx.compose.foundation`.
Rules, database, gambar kucing, aset, dan tampilan riwayat kosong tidak berubah.

## 2. Asal angka & warna

| Nilai | Asal |
|---|---|
| Donut maks. 130dp; cincin 26/130, lubang 38/130 dari ukuran donut; celah 3dp | `SizedBox(130)`, `radius: 26`, `centerSpaceRadius: 38`, `sectionsSpace: 3` (fl_chart) |
| Donut maks. 42% lebar halaman jika legend di samping | supaya legend tetap dapat ± 58% − 20dp jarak |
| Legend pindah ke bawah donut jika lebar halaman < 280dp | 130 donut + 20 jarak + ± 130 legend minimum |
| 3 kategori + Lainnya (maks. 4 potongan) | `_explicitCategoryLimit = 3` |
| Animasi muncul 700ms, perubahan 450ms | dipilih (mendekati durasi standar Material: 300–700ms) |
| Area sentuh titik halaman 48 × 48dp | batas sentuh minimum Material |
| Warna halaman 1 | Chart Income #7D9D9C, Chart Expense #E08E86 (prompt proyek) |
| Warna halaman 2 | `_paletteFor`: coral, SlateBlue, DarkNavy 55%, GreyishBlue |
| Titik halaman: worm indicator, titik 8dp, jarak pusat 20dp | permintaan Balqis (penyempurnaan transisi); bagian 5c |
| Mulai dari arah jam 3, searah jarum jam | bawaan fl_chart (`startDegreeOffset = 0`) |

Contoh perhitungan (data asli akun utama dari Tahap 4):
pemasukan Rp1.122.000 + pengeluaran Rp1.068.100 = Rp2.190.100;
1.122.000 / 2.190.100 = 51,23% → 51%; 1.068.100 / 2.190.100 = 48,77% → 49%.

## 3. Aturan 3 kategori terbesar (Final Fix)

1. Hanya pengeluaran; dikelompokkan per nama (spasi awal/akhir diabaikan,
   nama kosong = "Lainnya", "lainnya"/"LAINNYA" = "Lainnya"). Nama di Firestore
   tidak diubah.
2. **Semua** kategori asli — termasuk "Lainnya" — diurutkan dari nominal
   terbesar (sama besar → urut nama), diambil 3 teratas. Ini sama dengan Flutter.
3. Sisanya dijumlah.
4. Jika "Lainnya" asli ada di 3 teratas, sisa digabung ke potongan itu di
   posisinya → tidak pernah ada dua label "Lainnya". Jika tidak, sisa menjadi
   potongan "Lainnya" terakhir.

Contoh: Lainnya 90.000, Makanan 50.000, Belanja 40.000, Tagihan 30.000,
Hiburan 10.000 → 3 teratas Lainnya, Makanan, Belanja; sisa 30.000 + 10.000 =
40.000 masuk Lainnya → Lainnya Rp130.000 (59%), Makanan Rp50.000 (23%),
Belanja Rp40.000 (18%). Total 220.000 = total pengeluaran.
(130/220 = 59,09; 50/220 = 22,73; 40/220 = 18,18 → 59 + 22 + 18 = 99, sisa
1 ke pecahan terbesar ,73 → Makanan 23.)

Versi Tahap 6 pertama memisahkan "Lainnya" asli SEBELUM diurutkan, sehingga
kategori "Lainnya" yang besar tidak pernah tampil di urutan pertama — itu
berbeda dari Flutter dan sudah diperbaiki.

## 4. Perbedaan disengaja dari Flutter

1. **Persen selalu berjumlah 100%** (metode sisa terbesar). Flutter
   membulatkan tiap baris sendiri (`toStringAsFixed(0)`), jadi 1/3 + 1/3 + 1/3
   tampil 33% + 33% + 33% = 99%. Di sini 34% + 33% + 33%.
2. **Porsi < 0,5% tampil "<1%"**, bukan "0%". Ini label hasil PEMBULATAN;
   sudut donut tetap dari nominal sebenarnya (porsi 0,1% tetap tergambar tipis,
   min. 1°). TalkBack membaca "kurang dari 1 persen".
3. **Label "Lainnya" tidak pernah ganda** (lihat bagian 3). Di Flutter bisa
   muncul dua baris "Lainnya".
4. **Kartu tidak tampil saat riwayat kosong** (Flutter menampilkan kartu berisi
   "Belum ada data"). Ajakan + gambar kucing sudah menjelaskan keadaan itu.
   Jika ada transaksi tetapi belum ada pengeluaran, halaman 2 menampilkan
   "Belum ada data pengeluaran…".
5. **Animasi** (Flutter/fl_chart tanpa animasi di app lama): lihat bagian 5.
6. **Penanda halaman = worm indicator** (Flutter: titik aktif menjadi garis
   permanen 20dp). Di sini titik aktif tetap bulat; hanya memanjang selama
   digeser, lalu kembali bulat (bagian 5c).
7. Tiap halaman diberi subjudul, titik penanda bisa diketuk, dan semua
   bagian punya teks untuk TalkBack.
8. Total melampaui batas `Long` → kartu menampilkan "…adalah perkiraan".

## 5. Animasi, sesi, responsif, aksesibilitas

**Animasi** (`AnimatedDonut`, tanpa library tambahan):
- Muncul pertama: cincin tumbuh 0° → 360° saat halamannya PERTAMA kali
  dibuka (halaman 2: saat geseran lewat tengah; sejak PR #6). Tanda "sudah
  muncul" disimpan `rememberSaveable` di tingkat halaman → putar HP atau
  geser bolak-balik tidak mengulang.
- Nominal berubah: tiap potongan bergerak halus ke proporsi baru. Kunci
  animasi = peta label → proporsi. Snapshot Firestore yang hanya mengubah
  metadata (mis. `hasPendingWrites`) menghasilkan peta yang SAMA → tidak ada
  animasi (diuji: `metadataOnlyChange_producesEqualChartData`). Recomposition
  biasa juga tidak memicu.
- Jumlah kategori berubah: kategori baru tumbuh dari 0, kategori hilang
  mengecil ke 0 lalu dibuang; nilai dinormalkan sehingga cincin selalu 360°.
- "Skala durasi animator" = 0 (Opsi pengembang / setelan aksesibilitas
  "Hapus animasi") → nilai langsung dipasang tanpa animasi.

## 5c. Worm page indicator (penyempurnaan transisi)

Urutan: **titik bulat → memanjang seperti strip → berpindah → kembali titik
bulat**. Tidak ada strip permanen; saat diam semua penanda bulat, yang aktif
berwarna SlateBlue, yang lain GreyishBlue 40%.

Mekanisme (di `WormPageIndicator`, digambar di `drawBehind`):
1. Posisi jari `p = currentPage + currentPageOffsetFraction` (0 = halaman 1,
   1 = halaman 2). Berubah setiap frame selama jari bergerak.
2. Ujung DEPAN cacing = titik asal → titik tujuan pada separuh pertama
   geseran (p 0 → 0,5); ujung BELAKANG menyusul pada separuh kedua
   (p 0,5 → 1). Tiap ujung memakai kurva FastOutSlowIn.
3. Cacing = `drawRoundRect` dari ujung kiri − jari-jari sampai ujung kanan +
   jari-jari, tinggi tetap 8dp, sudut bulat 4dp → saat kedua ujung di tempat
   yang sama bentuknya lingkaran sempurna 8dp.
4. Geser balik: rumus yang sama dengan p menurun, sehingga ujung kiri yang
   memimpin. Batal: pager kembali ke halaman semula, p kembali, cacing
   menyusut kembali ke titik asal.
5. Ketuk titik: pager pindah halus (pegas bawaan), cacing ikut merayap.

Panjang cacing dari posisi jari (pusat-ke-pusat 20dp, diameter 8dp):

| Geseran | Ujung depan | Ujung belakang | Panjang |
|---|---|---|---|
| 0% | 0 | 0 | 8dp (titik) |
| 10% | 0,134 | 0 | 0,134 × 20 + 8 = 10,7dp |
| 25% | 0,776 | 0 | 23,5dp |
| 50% | 1 | 0 | 20 + 8 = **28dp** (strip penuh) |
| 75% | 1 | 0,776 | 12,5dp |
| 100% | 1 | 1 | 8dp (titik di halaman 2) |

(Angka ujung = FastOutSlowIn dari separuh geseran; mis. 25% → 0,25 / 0,5 =
0,5 → kurva(0,5) = 0,776.)

Parameter (bagian atas `SummaryChartCard.kt`):

| Konstanta | Nilai | Fungsi |
|---|---|---|
| `WORM_DOT_SIZE` | 8.dp | diameter titik = tinggi cacing |
| `WORM_DOT_SPACING` | 20.dp | jarak pusat ke pusat (celah 12dp); panjang maks. = spacing + diameter |
| `WORM_TOUCH_SIZE` | 48.dp | area sentuh per titik |
| `WORM_ACTIVE_COLOR` | SlateBlue | warna titik aktif / cacing |
| `WORM_INACTIVE_COLOR` | GreyishBlue 40% | warna titik lain |
| `WORM_STRETCH_SPLIT` | 0.5f | bagian geseran untuk tiap ujung; 0,4 = kedua ujung sedikit tumpang tindih |
| `WORM_EASING` | FastOutSlowInEasing | kurva gerak tiap ujung; `LinearEasing` = lurus mengikuti jari |

Area sentuh: dua kotak 48 × 48dp berdampingan (lebar total 96dp) di tengah;
titik berada di dalam kotaknya masing-masing (pusat ±10dp dari tengah),
jadi tidak bertumpuk walaupun titiknya berdekatan.

Tidak ada efek skala, fade, parallax, atau perubahan ukuran kartu: efek
skala & fade dari PR #6 (transisi pertama) DIHAPUS atas permintaan Balqis;
hanya penanda halaman yang beranimasi. Animasi donut, pager, dan angka tidak berubah.

## 5d. Sesi, responsif, aksesibilitas (lanjutan bagian 5)

**Sesi**: isi kartu dibungkus `key(owner)` (`SessionKey` dari state Ready).
Logout / ganti akun / sesi baru → pager kembali ke halaman 1, semua `remember`
dan animasi mulai dari awal; tidak ada animasi yang terbawa dari sesi lama.
Putar HP pada sesi yang sama → halaman pager tetap. Account linking
(SessionKey sama) tidak mereset. Tidak ada listener Firestore tambahan:
grafik memakai `ready.summary` dan `ready.items` yang sudah ada.

**Loading / Error**: kartu hanya dipasang dari cabang `Ready`, jadi saat
Loading / Error tidak ada angka nol seolah data final. Peringatan cache,
pending, dan dokumen dilewati (Tahap 5) tetap di tempatnya, tidak diubah.

**Responsif**: tinggi tetap 230dp dihapus (tinggi mengikuti isi); donut
mengecil di layar sempit; di bawah 280dp legend pindah ke bawah donut. Nama
kategori boleh 2 baris lalu "…"; nominal tidak dipotong. Tidak ada scroll
di dalam kartu → scroll dashboard dan tarik-untuk-refresh tetap jalan.

**TalkBack**: donut dibaca "Grafik donat: Makanan 37 persen, …"; tiap baris
legend dibaca sebagai satu kesatuan "Makanan: Rp50.000, 37 persen"; titik
halaman dibaca "Halaman 1 dari 2: Pemasukan vs Pengeluaran" + status terpilih,
dan bisa diketuk ganda untuk pindah.

**Nominal ekstrem**: nominal transaksi selalu > 0 (aturan Tahap 4), nilai
negatif diabaikan, penjumlahan memakai `Math.addExact` dan ditahan di batas
`Long` + ditandai `isApproximate`; persen/proporsi dihitung dengan `Double`
dari nilai ≥ 0 sehingga tidak ada NaN/Infinity (diuji).

## 6. Daftar uji

### Unit test (`.\gradlew testDebugUnitTest --rerun`)
Target **168 test**: 147 (Tahap 3–5) + 21 `FinancialChartTest`.

`FinancialChartTest` (21): data asli 51/49, total nol, hanya pemasukan 100/0,
hanya pengeluaran 0/100, sama besar 50/50, ringkasan overflow ditandai
perkiraan, persen selalu 100, "<1%", proporsi terbatas & tanpa NaN, 3 terbesar
+ Lainnya, Lainnya terbesar, Lainnya di luar 3 besar, tepat 3 kategori,
banyak kategori (maks. 4, total tetap), seri deterministik, tanpa pengeluaran,
nama dirapikan, overflow kategori, tambah/edit/hapus, perubahan metadata saja,
skenario G4.

Belum ada test Compose (UI test butuh emulator/HP); bagian 5 diuji manual (G9–G14).

### Uji manual di HP (akun uji)
| No | Langkah | Harapan |
|---|---|---|
| G1 | Akun uji kosong | Kartu Ringkasan Keuangan TIDAK tampil; ajakan + kucing tampil seperti Tahap 5 |
| G2 | Tambah Pemasukan Rp150.000 | Kartu tampil, donut tumbuh sekali; halaman 1: Pemasukan 100% Rp150.000, Pengeluaran 0% Rp0. Halaman 2: "Belum ada data pengeluaran…" |
| G3 | Tambah Pengeluaran Rp50.000 (Makanan) | Halaman 1 bergerak halus ke 75% / 25%; halaman 2: Makanan 100% Rp50.000 |
| G4 | Tambah pengeluaran Transportasi 40.000, Belanja 30.000, Hiburan 10.000, Tagihan 5.000 | Halaman 2: Makanan 37% · Transportasi 30% · Belanja 22% · Lainnya 11% (Rp15.000) |
| G5 | Geser kiri-kanan, ketuk titik penanda | Lihat W1–W10 di bawah |
| G6 | Edit / hapus transaksi | Potongan bergerak halus ke nilai baru; kategori yang hilang mengecil lalu hilang |
| G7 | Putar HP saat di halaman 2 | Tetap di halaman 2; animasi muncul tidak diulang; layout landscape rapi |
| G8 | (Akun data asli, HANYA LIHAT) | Halaman 1: Pemasukan 51% Rp1.122.000, Pengeluaran 49% Rp1.068.100; halaman 2: 3 kategori pengeluaran terbesar + Lainnya |
| G9 | Tambah pengeluaran kategori "Lainnya" Rp200.000 (akun uji G4) | "Lainnya" jadi urutan pertama, hanya SATU baris Lainnya |
| G10 | Logout → login akun lain | Kartu mulai dari halaman 1, tanpa sisa angka akun sebelumnya |
| G11 | Setelan → Aksesibilitas → Ukuran font maksimum | Kartu memanjang, legend tidak terpotong / bertumpuk |
| G12 | Opsi pengembang → Skala durasi animator: Nonaktif | Donut langsung tampil tanpa animasi |
| G13 | TalkBack aktif, sentuh donut, legend, titik | Dibacakan kategori, nominal, persen, dan halaman aktif |
| G14 | Mode pesawat, tambah transaksi | Grafik berubah; peringatan pending Tahap 5 tetap tampil |

### Uji worm indicator (W1–W10)
| No | Langkah | Harapan |
|---|---|---|
| W1 | Diam di halaman 1 | Dua titik bulat; kiri gelap, kanan abu |
| W2 | Geser pelan ke halaman 2 | Titik gelap memanjang ke kanan mengikuti jari (strip penuh ± di tengah geseran), lalu ekor menyusul; tiba di kanan sebagai titik bulat |
| W3 | Geser balik pelan ke halaman 1 | Sama, arah sebaliknya |
| W4 | Geser ± 30% lalu lepas | Cacing menyusut kembali ke titik kiri dengan halus |
| W5 | Kibas cepat | Cacing bergerak cepat, berhenti sebagai titik bulat |
| W6 | Ketuk titik kanan, lalu kiri | Halaman pindah halus, cacing ikut merayap |
| W7 | Geser kiri-kanan berulang cepat | Tidak macet / crash; selalu berhenti sebagai titik bulat |
| W8 | Tarik melewati tepi (halaman 1 ke kanan) | Cacing tetap titik bulat di kiri |
| W9 | Putar HP di halaman 2 | Titik kanan tetap aktif |
| W10 | TalkBack: sentuh titik | Dibaca "Halaman 2 dari 2: Pengeluaran per Kategori", terpilih / tidak |

Asal angka G4: total pengeluaran 50.000 + 40.000 + 30.000 + 10.000 + 5.000 =
135.000; Makanan 37,04% → 37, Transportasi 29,63% → 30 (sisa terbesar),
Belanja 22,22% → 22, Lainnya (10.000 + 5.000) 11,11% → 11; 37+30+22+11 = 100.

Asal angka G9: setelah G4 + Lainnya 200.000, total 335.000. Urutan: Lainnya
200.000, Makanan 50.000, Transportasi 40.000; sisa Belanja 30.000 + Hiburan
10.000 + Tagihan 5.000 = 45.000 digabung ke Lainnya → Rp245.000.
245/335 = 73,13; 50/335 = 14,93; 40/335 = 11,94 → 73 + 14 + 11 = 98, sisa 2
ke pecahan terbesar (,94 dan ,93) → Lainnya 73%, Makanan 15%, Transportasi 12%.

## 7. Keterbatasan

1. Kode Compose belum dikompilasi; kemungkinan kecil ada beda API
   (`HorizontalPager(beyondViewportPageCount = …)`, semantics `Role.Tab`)
   pada BOM 2026.02.01.
2. Setelan animasi dibaca saat kartu dibuat; jika diubah saat app terbuka,
   berlaku setelah layar dibuka ulang.
3. Tinggi kartu bisa sedikit berubah saat digeser jika dua halaman berbeda
   tinggi (mis. halaman 2 kosong).
4. Grafik hanya memakai transaksi valid (dokumen yang dilewati tidak ikut,
   sama dengan kartu saldo; peringatannya sudah ada di dashboard).

## 8. Hasil uji

Belum ada — diisi setelah pengujian di Android Studio.
