# Temuan high-priority: peninjauan ID transfer `REVIEW_REQUIRED`

**Status:** rancangan untuk pengambilan keputusan, **tidak diimplementasikan** karena perubahan alur produk dan risiko data memerlukan persetujuan. Tidak ada patch Kotlin atau Rules dalam Tahap 10 ini.

## Mengapa status tidak pasti muncul

Pada source patch Tahap 8, `GuestSafeWriteCoordinator` mencatat ID di `attemptedIds` **sebelum** transaksi Firestore dikirim. Jika aplikasi tertutup atau timeout setelah server membuat dokumen tetapi sebelum checkpoint `confirmedIds` tersimpan, record itu tidak dapat dipastikan. Jika user telah menghapus dokumen tujuan sesudahnya, retry otomatis bisa menghidupkannya kembali; karena itu kode sengaja **tidak mengirim ulang** attempted IDs.

`uncertainIds = attemptedIds - confirmedIds - conflictIds` pada `GuestTransferRecord.kt`. `REVIEW_REQUIRED` tampil saat transfer belum terkonfirmasi seluruhnya. Ini perilaku *fail-closed*, bukan bukti transfer berhasil/selesai.

## Solusi yang aman untuk dievaluasi

1. Pastikan pengguna terautentikasi dengan **UID tujuan yang sudah terikat**. Jangan gunakan label/email belum terverifikasi sebagai bukti.
2. Gunakan koneksi server untuk membaca dokumen tujuan satu per satu. Jangan gunakan cache sebagai bukti ketiadaan data.
3. Untuk ID yang ada: tandai `Sudah ada`, bandingkan bila memungkinkan; jangan edit/overwrite dan jangan klaim salinan sumber identik.
4. Untuk ID yang tidak ada: tampilkan peringatan **kemungkinan belum pernah berhasil disalin atau telah sengaja dihapus**. Tawarkan `Biarkan` sebagai default. Opsi `Salin kembali` hanya setelah persetujuan eksplisit terhadap ID **yang dipilih** dan pemberitahuan risiko.
5. Jika opsi eksplisit diizinkan, buat dokumen menggunakan precondition `create-if-absent` melalui Firestore transaction, bukan `set` tanpa cek. Catat keputusan dan kemajuan secara aman sebelum request, pertahankan stable ID, dan tangani restart/sesi berubah.
6. Jangan menghapus file snapshot lokal kecuali seluruh status selesai sesuai kebijakan yang disetujui dan pembersihan kedua file terverifikasi.
7. Uji race condition: pengguna edit/hapus dokumen saat dialog terbuka; tutup app setelah create, klik dua kali, pindah UID, jaringan mati, Keystore unavailable/lost, masuk ulang.

## Keputusan produk yang perlu disetujui

- Apakah pengguna boleh mengaktifkan kembali ID yang mungkin pernah dihapus?
- Apakah tiap ID perlu konfirmasi individual, atau bisa pilih beberapa dengan ringkasan?
- Apa definisi `selesai` saat pengguna memilih *Biarkan*?
- Apakah audit keputusan perlu jurnal server/tombstone? Ini dapat membutuhkan perubahan Rules/schema, sehingga **tidak boleh dilakukan** tanpa persetujuan.

**Larangan:** auto-replay attempted IDs, menimpa existing docs, reset Keystore, auto-delete snapshot, atau menyebut pembersihan lokal sebagai rollback Firestore.
