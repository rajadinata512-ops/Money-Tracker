# Bukti perubahan dan hash baseline

Hash menggunakan SHA-256 berkas dalam ZIP patch sebelumnya, **bukan** source branch pengguna.

| File | SHA-256 sumber | SHA-256 hasil |
|---|---|---|
| `HomeScreen.kt` | `cc7da69d3b02d9afb6f93ff5f9a601de3c077e59b0757cde03206d54acc7d502` | `381f4b7171057637adffe0a9bd4152ca5ec09658fc49527dd59ce4326a5ec378` |
| `AuthDialogs.kt` | `092f0c8656e8590e2e112f3ff7f45c956cb709a20221cf9498223d7888ca6f75` | `f6bc730f8ffa3365847bb7b5e4e31fbcc514f5aa9d8ea14e3ad1b3f1edd972d4` |

Sumber `HomeScreen.kt`: `MoneyTracker_Tahap10_FinalFix.zip` (32 entri).
Sumber `AuthDialogs.kt`: `MoneyTracker_Tahap9_FinalComplete.zip` (7 entri).

**PENTING**: Jika SHA file tujuan tidak sama dengan hash sumber, **jangan** timpa. Pembaruan lokal terbaru tidak terjamin tercakup.

## Jaminan statis terbatas

- Blok kode `HomeScreen.kt` sebelum `@Composable private fun DashboardContent` dipertahankan secara identik kecuali impor tiga kelas (`YearMonth`, `HistoryDateFilter`). Kode kamera/galeri/sesi/scan/viewmodel/form/akun/logout tidak diedit.
- `AuthDialogs.kt` diubah hanya pada dua baris teks informasi jumlah tamu. Kode checkbox dan jalur transfer tidak diedit.
- Perubahan `HistoryDateFilter` bersifat murni dan tidak melakukan operasi jaringan, mutasi transaksi, atau pemanggilan repository.
- Tidak ada perubahan ke grafik asli karena tidak ada file grafik versi aktif yang bisa dibandingkan.

**Tidak ada bukti bahwa file terbaru dalam branch memiliki hash sama.**
