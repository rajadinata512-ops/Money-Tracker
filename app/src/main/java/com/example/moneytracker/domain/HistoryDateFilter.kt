package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import java.time.YearMonth
import java.time.ZoneId

/**
 * Filter riwayat lokal. [day] = 0 berarti seluruh tanggal bulan terpilih.
 * Instant dikonversi hanya pada saat ditampilkan dengan zona yang sama
 * seperti dashboard, sehingga batas tanggal tidak bergeser karena UTC.
 * Tidak pernah mengubah transaksi asli ataupun listener Firestore.
 */
data class HistoryDateFilter(val month: YearMonth, val day: Int = 0) {
    init {
        require(day in 0..month.lengthOfMonth()) { "Tanggal tidak valid untuk $month" }
    }

    fun applyTo(items: List<TransactionModel>, zoneId: ZoneId): List<TransactionModel> =
        items.asSequence()
            .filter { transaction ->
                val date = transaction.date.atZone(zoneId).toLocalDate()
                YearMonth.from(date) == month && (day == 0 || date.dayOfMonth == day)
            }
            .sortedWith(compareByDescending<TransactionModel> { it.date }.thenBy { it.id })
            .toList()
}
