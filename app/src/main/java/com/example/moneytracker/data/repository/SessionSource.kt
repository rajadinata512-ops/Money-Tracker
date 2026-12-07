package com.example.moneytracker.data.repository

import com.example.moneytracker.data.model.SessionUser
import kotlinx.coroutines.flow.StateFlow

/**
 * Sumber sesi login yang dibutuhkan fitur transaksi. Diimplementasikan oleh
 * [AuthRepository] (Tahap 3). Dipisah sebagai interface supaya
 * `TransactionViewModel` bisa diuji dengan sesi palsu tanpa Firebase.
 */
interface SessionSource {
    /** Pengguna yang sedang login, atau `null`. */
    val session: StateFlow<SessionUser?>
}
