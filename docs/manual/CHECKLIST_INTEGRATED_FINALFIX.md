# Checklist manual tambahan sebelum Android Studio final

**Status seluruh cek berikut: BELUM DIUJI.** Checklist ini melengkapi dan tidak mengubah **179 skenario manual sebelumnya**.

| ID | Pemeriksaan yang harus dilakukan | Hasil yang diharapkan |
|---|---|---|
| FF-01 | Mulai Simpan dengan koneksi lambat, usap sheet ke bawah atau tekan Back | Sheet menolak penutupan; spinner tampil; tak ada submit ganda. |
| FF-02 | Putar HP ketika ada request, lalu terima hasil gagal/berhasil | Input utuh; request yang sama diperiksa; tidak muncul transaksi duplikat. |
| FF-03 | Form edit: ganti kategori ke Lainnya lalu kosongkan/isi kategori custom tidak valid | Pesan kategori terlihat; tombol tetap memakai desain/warna asli. |
| FF-04 | Pilih tanggal ekstrem lalu putar layar | Hanya rentang aman; jam transaksi tidak berubah; tanggal lama di luar rentang tidak crash. |
| FF-05 | Masuk Google / Tamu pada jaringan lambat | Spinner SecondaryButton tampil; tombol nonaktif tanpa layout berubah. |
| FF-06 | Ketik huruf pertama email, lalu pindah fokus, lalu submit | Pesan email tidak muncul saat mengetik awal; muncul setelah blur/submit jika salah. |
| FF-07 | Baca dokumen Firestore dengan note angka/objek/array dan nilai valid | Transaksi tetap terlihat; nominal dihitung; catatan tak bocor di Logcat. |
| FF-08 | Edit kategori/nominal dari dokumen dengan note salah tipe | Note server tidak otomatis terhapus; pengguna diberi peringatan. |
| FF-09 | Scan struk Gemini nama merchant multiline + code fence JSON | Judul satu baris; rincian biaya terisi; Grand Total tepat, tanpa pajak dua kali. |
| FF-10 | Scan struk dengan catatan > 3000 karakter | Rincian tidak dipotong; form menampilkan batas dan alasan Simpan ditolak. |
| FF-11 | Emulator Firestore: create/update/delete note serta dokumen lama 5 field | Seluruh operasi yang diizinkan sesuai usulan Rules; tidak ada perubahan Rules production. |
| FF-12 | Buka riwayat dan grafik, geser worm, pindah bulan/tahun | Implementasi sebelumnya tidak berubah dan tetap responsif. |
