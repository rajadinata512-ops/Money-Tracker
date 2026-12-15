# Usulan Rules — field `note` opsional pada transaksi Money Tracker

**STATUS: hanya usulan, BUKAN file aturan siap deploy.** Rules produksi aktual tidak disertakan dalam ekspor `app/src`. Pengguna harus menyetujui dan menguji aturan lengkap dalam Firebase Emulator sebelum perubahan.

## Kontrak yang harus dipertahankan

Path tetap `users/{uid}/transactions/{transactionId}`. Hanya UID pemilik dapat membaca/menulis. `title`, `amount`, `date`, `type`, `category` tetap wajib; `note` opsional dan tidak mengubah validasi lama. Batasi panjang catatan maksimum **3000 karakter**, sama dengan `TransactionValidator.MAX_NOTE_LENGTH` pada patch Kotlin. Batasi tipe catatan `string`; jika tidak ada, dokumen lama tetap valid.

### Contoh potongan predicate (gabungkan ke Rules ASLI, jangan deploy langsung)

```firestore-rules
function hasValidTransactionNote(data) {
  return !data.keys().hasAny(['note']) ||
    (data.note is string && data.note.size() <= 3000);
}

function hasValidTransactionKeys(data) {
  return data.keys().hasAll(['title','amount','date','type','category']) &&
    data.keys().hasOnly(['title','amount','date','type','category','note']);
}
```

Pemakaian wajib digabungkan dengan kondisi **sudah ada** yang memeriksa `request.auth.uid == uid`, batas & bentuk nominal, jenis `income|expense`, validasi judul/kategori/tanggal, serta syarat yang semula berlaku untuk create/update/delete. Jangan mengganti kondisi akun atau mengizinkan `write: if true`. Validasi update harus dilakukan pada `request.resource.data` setelah perubahan, sehingga menghapus `note` tetap diperbolehkan.

## Pengujian Firebase Emulator yang masih wajib

1. Akun A menambah transaksi lima field (harus boleh).
2. Akun A menambah enam field termasuk note valid (harus boleh).
3. Akun A mengedit note, mengosongkan lalu menghapus note (harus boleh).
4. Akun A mengirim note lebih dari 3000 karakter / note non-string (harus ditolak).
5. Akun A menambah field tak dikenal (harus ditolak).
6. Akun B mencoba membaca/menulis transaksi akun A (harus ditolak).
7. Nominal pecahan, negatif, melebihi batas, tipe transaksi tidak valid tetap ditolak; `Double` bulat Flutter lama diperlakukan sesuai policy lama.
8. Transfer tamu dari UID sah, termasuk snapshot lama tanpa note, setelah aturan disetujui.

Tanpa sumber Rules aktif dan emulator, kompatibilitas penulisan catatan di server **BELUM TERBUKTI**. Tidak ada Firebase deploy.
