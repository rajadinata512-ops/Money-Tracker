package com.example.moneytracker.ui.components

import com.example.moneytracker.viewmodel.PendingWriteStatus

/**
 * Teks peringatan perubahan tertunda untuk [PendingWritesWarning].
 * Dipisah dari file Compose supaya bisa diuji tanpa Compose.
 */
fun pendingWarningText(status: PendingWriteStatus, isGuest: Boolean): String {
    val situation = when {
        status.isCertain ->
            "Ada ${status.count} perubahan transaksi yang BELUM terkirim ke server."
        status.count > 0 ->
            "Ada setidaknya ${status.count} perubahan transaksi yang BELUM terkirim ke server " +
                "(data akun belum selesai dimuat, jadi jumlah pastinya belum diketahui)."
        else ->
            "Data transaksi belum selesai dimuat, jadi belum bisa dipastikan semua perubahan sudah terkirim."
    }
    val consequence = if (isGuest) {
        "Jika akun tamu ditinggalkan sekarang, perubahan yang belum terkirim tidak akan pernah terkirim."
    } else {
        "Jika keluar sekarang, perubahan yang belum terkirim baru dikirim saat akun ini masuk lagi di HP ini."
    }
    return "$situation $consequence"
}
