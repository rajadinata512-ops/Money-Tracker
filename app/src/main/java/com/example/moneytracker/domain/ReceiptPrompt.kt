package com.example.moneytracker.domain

/**
 * Teks perintah untuk AI — disalin dari `_buildPrompt` Flutter lalu disesuaikan:
 * - Bentuk JSON kini DIPAKSA oleh schema (lihat ReceiptScannerRepository),
 *   jadi prompt fokus pada ARTI tiap field.
 * - B18: tanggal tidak terbaca -> string KOSONG (dulu "perkiraan hari ini";
 *   model tidak tahu hari ini). Aplikasi yang mengisi hari ini.
 * - B21: field [ReceiptFields.IS_RECEIPT] untuk "bukan struk".
 * - "nominal" bilangan bulat rupiah (struk Indonesia tanpa sen).
 */
object ReceiptPrompt {

    fun build(): String {
        val categories = TransactionCategories.EXPENSE.joinToString(", ")
        return """
            Kamu membaca foto struk belanja (nota/receipt) dan mengisi data transaksi pengeluaran.

            Isi setiap field:
            - "${ReceiptFields.IS_RECEIPT}": true jika gambar adalah struk / nota / bukti pembayaran; false jika bukan (mis. foto acak, orang, pemandangan).
            - "${ReceiptFields.TITLE}": nama toko atau ringkasan singkat belanja, mis. "Belanja Indomaret". Dipakai hanya jika "${ReceiptFields.ITEMS}" kosong.
            - "${ReceiptFields.ITEMS}": nama tiap barang/jasa yang dibeli, urut sesuai struk, diringkas (tanpa kode SKU, harga, atau jumlah). Array KOSONG jika struk tidak merinci barang (mis. SPBU, tagihan listrik/air, tiket, parkir, transfer). Jangan mengarang barang.
            - "${ReceiptFields.AMOUNT}": TOTAL AKHIR yang dibayar (termasuk pajak/service), bilangan bulat rupiah tanpa titik, koma, atau "Rp". BUKAN subtotal, BUKAN harga satu barang.
            - "${ReceiptFields.CATEGORY}": SATU dari: $categories. Jika tidak ada yang cocok, "Lainnya".
            - "${ReceiptFields.DATE}": tanggal transaksi yang TERCETAK di struk, format YYYY-MM-DD. Jika tidak tercetak atau tidak terbaca jelas, isi string kosong "". Jangan menebak.

            Jika bukan struk: "${ReceiptFields.IS_RECEIPT}" false, "${ReceiptFields.TITLE}" "Bukan struk belanja", "${ReceiptFields.ITEMS}" [], "${ReceiptFields.AMOUNT}" 0, "${ReceiptFields.CATEGORY}" "Lainnya", "${ReceiptFields.DATE}" "".
        """.trimIndent()
    }
}
