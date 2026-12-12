# Usulan terpisah — Firestore nominal Rupiah integer bernilai bulat

**Status: BELUM DIUJI DI FIREBASE EMULATOR DAN BELUM DI-DEPLOY. JANGAN SALIN KE PRODUCTION.**

Temuan: `amount is number` mengizinkan 150000.5, sedangkan `TransactionMapper` Native Kotlin sengaja melewati pecahan. Namun Flutter lama mengirim `150000.0` sebagai `Double`, yang harus tetap sah. `amount is int` saja tidak cocok.

## Ekspresi kandidat

```rules
function isWholeRupiah(v) {
  return v is number
    && v > 0
    && v <= 999999999999
    && v % 1 == 0;
}
```

`%` merupakan operator dalam bahasa Firebase Rules; nilai float yang secara matematis bulat diharapkan bersisa nol. **Perilaku tepatnya untuk Float vs Int harus diverifikasi dengan Firebase Emulator** sesuai SDK dan Rules versi proyek. Dalam **kedua** cabang `allow create` dan `allow update`, ganti hanya syarat validasi nominal yang lama dengan `isWholeRupiah(request.resource.data.amount)` setelah mengecek `amount` tersedia. Pertahankan validasi `request.auth.uid == userId`, `title`, `type`, `date`, `category`, dan kebijakan untuk dokumen lama sesuai `firestore.rules` **aktual**. Jangan memperlonggar read/delete.

## Matriks wajib Emulator

| Skenario | Harapan |
|---|---|
| UID A membuat nominal 150000 (integer) untuk dirinya | Allow |
| UID A membuat nominal 150000.0 (double Flutter) | Allow |
| UID A membuat 150000.5 (double) | Deny |
| UID A membuat 0, -1, 999999999999.5, 1000000000000 | Deny |
| String "150000" | Deny |
| Tanpa autentikasi | Deny |
| UID A akses koleksi UID B (read/create/update/delete) | Deny |
| Update dokumen lama tanpa kategori, jika skema lama mengizinkan | Tidak merusak kompatibilitas |
| Create/update valid data lengkap dan timestamp | Sesuai Rules aktual |

Jangan menganggap table sebagai hasil tes. Dokumentasi: https://firebase.google.com/docs/rules/rules-language dan https://firebase.google.com/docs/firestore/security/test-rules-emulator.
