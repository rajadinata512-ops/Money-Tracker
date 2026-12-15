package com.example.moneytracker.data.model

import java.io.Serializable
import java.time.LocalDate

/** Hasil AI untuk PREFILL form, tidak pernah menyimpan Firestore otomatis. */
data class ScannedReceipt(
    val title: String,
    val amount: Long,
    val category: String,
    val date: LocalDate,
    val dateFromReceipt: Boolean,
    /** Rincian item/biaya yang benar-benar terbaca; dapat diubah pengguna. */
    val note: String = "",
) : Serializable {
    private companion object { private const val serialVersionUID = 1L }
}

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

class ReceiptScanException(val error: ReceiptScanError, cause: Throwable? = null) :
    Exception(error.name, cause)
