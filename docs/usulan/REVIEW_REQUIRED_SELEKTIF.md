# Desain peninjauan selektif Guest Transfer — belum diimplementasikan

**Kondisi:** snapshot terenkripsi dapat menyimpan `attemptedIds` yang hasil penulisannya belum dapat dipastikan. Menyalin ulang otomatis bisa membuat dokumen yang pernah dihapus sengaja pengguna. Desain ini **tidak** mengubah GuestTransferManager, GuestSafeWriteCoordinator, checkpoint, KeyStore, ataupun Rules.

### Alur yang disarankan

1. Setelah login, verifikasi **UID terikat** dan sesi terbaru; jika tidak cocok, jangan decrypt/tampilkan snapshot.
2. Tampilkan daftar hanya ID yang berstatus REVIEW_REQUIRED dengan informasi minimum dari snapshot milik UID tersebut. Pengguna memilih satu atau beberapa ID secara sadar.
3. Untuk setiap ID pilihannya, lakukan pembacaan `Source.SERVER` pada `users/{uid}/transactions/{id}`; bila server gagal, **jangan** memakai cache sebagai bukti tidak ada dokumen.
4. Jika dokumen ada, tandai `Sudah ada` dan **jangan update/merge/overwrite**. Jika isinya berbeda, konflik perlu ditinjau.
5. Jika tidak ada, tampilkan peringatan: “Transaksi ini mungkin pernah disalin lalu sengaja dihapus. Menyalin kembali dapat mengembalikan transaksi yang tidak Anda inginkan.” Pilihan default adalah **Jangan salin**.
6. Hanya setelah pengguna memilih **Salin kembali transaksi ini**, lakukan Firestore **transaction** pada UID terikat, baca keberadaan dokumen server, dan `set` hanya bila masih tidak ada; jika sudah muncul saat bersamaan, berhenti sebagai konflik. Jangan mengubah ID.
7. Sebelum mengirim, persist pilihan dan intent per ID ke snapshot terenkripsi dengan atomic replacement. Setelah respons server, persist hasil; kegagalan Keystore/I/O tidak boleh dianggap berhasil. Jika aplikasi mati setelah server commit sebelum checkpoint, ulangi verifikasi **tanpa otomatis mengirim ulang**. Jangan menghapus snapshot seluruhnya otomatis.
8. Pada restart, tampilkan ulang status yang belum pasti dan keputusan sebelumnya sebagai catatan; untuk tindakan baru mintalah konfirmasi ulang (jangan mengandalkan persetujuan lama sebagai izin replay tak terbatas).
9. Jika snapshot tidak dapat diakses karena Keystore sementara, sediakan Retry, tidak reset kunci atau hapus.
10. Tombol Buang hanya untuk snapshot lokal dengan penjelasan bahwa tidak membatalkan Firestore; konfirmasi eksplisit wajib.

### Keputusan yang dibutuhkan sebelum implementasi

- Bentuk dialog untuk tiap konflik, batas maksimal item peninjauan, dan penyimpanan riwayat persetujuan.
- Strategi `DataStore`/snapshot encrypted record versi baru dan migrasi record lama; jangan memecahkan kompatibilitas checkpoint.
- Apakah perlu bukti tambahan bahwa dokumen pernah dibuat lalu dihapus? Firestore absennya dokumen **tidak** dapat membedakan "belum pernah dibuat" dari "pernah dibuat lalu dihapus" tanpa audit trail.

Tidak tersedia baseline `tag tahap-9` untuk memverifikasi serialisasi record atau antarmuka asli. Implementasi penuh **ditunda** demi mencegah salah UID, duplikasi dan kehilangan data.
