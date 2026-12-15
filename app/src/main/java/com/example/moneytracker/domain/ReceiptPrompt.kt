package com.example.moneytracker.domain

/** Instruksi Gemini: semua nominal hanya dari teks struk, bukan inferensi pajak. */
object ReceiptPrompt {
    fun build(): String {
        val categories = TransactionCategories.EXPENSE.joinToString(", ")
        return """
            Baca foto struk/nota/bukti pembayaran untuk MENGISI form transaksi PENGELUARAN. Jawab dalam JSON sesuai schema.
            - "${ReceiptFields.IS_RECEIPT}": true bila gambar adalah struk/bukti pembayaran; false jika bukan.
            - "${ReceiptFields.TITLE}": NAMA TOKO/merchant jika terbaca. Jika tidak ada, beri ringkasan singkat. Nama toko lebih utama daripada nama item.
            - "${ReceiptFields.ITEMS}": daftar nama item yang benar-benar tertulis, tanpa SKU, urut seperti struk. Array kosong jika tidak tersedia. Ini hanya daftar nama untuk kompatibilitas; harga dan jumlah HARUS dibaca juga melalui rincianItem jika terlihat.
            - "${ReceiptFields.AMOUNT}": TOTAL AKHIR (grand total) yang harus dibayar, RUPIAH BULAT, bukan subtotal, bukan uang tunai yang diserahkan dan bukan kembalian.
            - "${ReceiptFields.CATEGORY}": hanya satu dari $categories; jika tidak cocok, "Lainnya".
            - "${ReceiptFields.DATE}": tanggal tercetak dalam format YYYY-MM-DD. Jika tidak terlihat/meragukan, isi string kosong.
            - Baca setiap baris barang dan bagian ringkasan biaya secara terpisah. Jangan berhenti setelah menemukan nominal akhir.
            - "rincianItem": WAJIB berupa array objek; satu objek untuk setiap baris barang yang terbaca, urut seperti struk. Gunakan field "nama", "jumlah", "hargaSatuan", "jumlahHarga" pada setiap objek. Ketiga angka wajib diisi dengan nilai yang tercetak jika terbaca, atau null jika tidak tersedia. Gunakan [] hanya jika tidak ada nama barang yang dapat dibaca. Jangan mengganti rincianItem dengan daftar nama saja jika angka item terbaca. Jangan memindahkan harga total ke harga satuan tanpa bukti.
            - Baca bagian bawah struk: "subtotal" untuk subtotal tercetak; "pajak" untuk Tax/Pajak; "pb1" untuk PB1; "ppn" untuk PPN; "biayaLayanan", "biayaAdministrasi", "biayaTambahan", "diskon", "pembulatan" sesuai label tercetak; "grandTotal" untuk total akhir yang tercetak.
            - "nominal" dan "grandTotal" harus sama jika grand total tercetak dan terbaca. Keduanya bukan subtotal atau jumlah uang yang diserahkan.
            - Semua nilai uang adalah integer Rupiah tanpa simbol Rp, pemisah ribuan atau persen. Baca nominal pajak, bukan persentase pajak. Jika hanya persentase yang terlihat, jangan menghitung sendiri nominal pajak.
            - Field opsional berarti boleh dihilangkan HANYA jika tidak tercetak atau tidak dapat dibaca dengan yakin. Jika angka tercetak jelas, WAJIB isi field terkait, termasuk harga item, subtotal, pajak dan grandTotal. Jangan menebak nilai yang hilang.
            - Untuk pajak, PB1, PPN, service charge, admin, diskon, pembulatan dan extra cost: jangan mencatat jenis yang sama dua kali. Gunakan nama biaya yang tercetak.
            - Diskon adalah pengurang (nilai positif atau negatif sesuai cetakan; aplikasi menampilkannya sebagai pengurang). Pembulatan dapat positif atau negatif.
            - Uang dibayar, uang kembalian, saldo GoPay, nomor transaksi/telepon, kode QR, serta tanggal BUKAN biaya tambahan.
            - Jangan menghitung ulang GRAND TOTAL dari subtotal+biaya, dan jangan mengganti subtotal tercetak karena selisih penjumlahan baris item.
            - Field "subtotal", "pajak", "pb1", "ppn", dan "grandTotal" WAJIB tersedia dalam JSON. Isi null apabila tidak tercetak atau tidak terbaca. Jangan mengganti null dengan nol.
            - Periksa secara khusus baris Tax, Pajak, PB1, PPN dan Grand Total pada bagian bawah struk.
            - Jangan menduplikasi pajak yang sama ke beberapa field.
            - Jangan menyimpulkan pajak dari selisih subtotal dan nominal.
            - Field biaya lainnya tetap opsional. Hilangkan biaya layanan, administrasi, tambahan, diskon atau pembulatan jika tidak tercetak. Jangan mengarang angka nol sebagai placeholder.
            - Sebelum menjawab, periksa kembali seluruh foto: setiap baris item, kolom jumlah/harga, subtotal, pajak, diskon, biaya lain, dan grand total. Pastikan angka yang terbaca tidak tertinggal hanya karena nominal akhir sudah diisi.
            - Jangan mengarang item, nominal, kategori, tanggal, atau nama merchant yang tidak terlihat.
        """.trimIndent()
    }
}
