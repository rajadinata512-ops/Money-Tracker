package com.example.moneytracker.data.model

import java.io.Serializable
import java.time.LocalDate

/**
 * Hasil baca struk oleh AI (Tahap 7) — padanan `ScannedReceiptData` Flutter.
 *
 * Ini BUKAN transaksi: belum punya ID dan belum tentu benar (tebakan AI).
 * Hanya dipakai untuk MENGISI form Tambah Transaksi; pengguna tetap harus
 * memeriksa lalu menekan "Simpan" sendiri. Tidak ada yang disimpan otomatis.
 *
 * @property amount rupiah utuh (Flutter memakai `double`; di sini `Long`
 *   seperti seluruh aplikasi, jadi tidak ada pembulatan desimal).
 * @property category salah satu kategori PENGELUARAN bawaan (hasil
 *   dicocokkan; yang tidak cocok menjadi "Lainnya").
 * @property dateFromReceipt `false` = tanggal tidak terbaca / tidak masuk
 *   akal, jadi [date] diisi HARI INI dan form memberi tahu pengguna.
 */
data class ScannedReceipt(
    val title: String,
    val amount: Long,
    val category: String,
    val date: LocalDate,
    val dateFromReceipt: Boolean,
) : Serializable {
    private companion object {
        private const val serialVersionUID = 1L
    }
}

/**
 * Jenis kegagalan scan. Pesannya Bahasa Indonesia dan aman ditampilkan
 * langsung (tidak memuat isi struk maupun detail teknis).
 */
enum class ReceiptScanError(val message: String) {
    IMAGE_UNREADABLE("Foto tidak bisa dibaca. Coba ambil atau pilih foto lagi."),
    EMPTY_RESPONSE("AI tidak memberikan hasil. Coba foto struk yang lebih jelas dan terang."),
    UNREADABLE_RESPONSE("Hasil AI tidak bisa dibaca. Coba foto ulang dengan pencahayaan yang lebih baik."),
    NOT_RECEIPT("Foto ini sepertinya bukan struk belanja. Coba foto struk yang lebih jelas, atau isi transaksi secara manual."),
    AMOUNT_UNREADABLE("Nominal di struk tidak terbaca dengan jelas. Coba foto ulang, atau isi nominal secara manual."),
    AMOUNT_TOO_LARGE("Nominal di struk melebihi batas Rp999.999.999.999. Periksa fotonya atau isi secara manual."),
    NETWORK("Gagal menghubungi AI. Periksa koneksi internet, lalu coba lagi."),
    TIMEOUT("AI terlalu lama menjawab. Periksa koneksi internet, lalu coba lagi."),
    APP_CHECK("Aplikasi belum berhasil diverifikasi oleh App Check. Periksa konfigurasi keamanan aplikasi atau coba lagi nanti."),
    NOT_ENABLED("Fitur AI belum diaktifkan di project Firebase. Lihat panduan Tahap 7 (aktifkan Firebase AI Logic)."),
    QUOTA("Kuota AI sedang habis. Coba lagi beberapa saat lagi."),
    BLOCKED("AI menolak memproses foto ini. Coba foto struk lain, atau isi transaksi secara manual."),
    UNKNOWN("Terjadi kesalahan saat memproses struk. Coba lagi, atau isi transaksi secara manual."),
}

/** Pengecualian pembawa [ReceiptScanError]; dilempar repository scan. */
class ReceiptScanException(val error: ReceiptScanError, cause: Throwable? = null) :
    Exception(error.name, cause)
