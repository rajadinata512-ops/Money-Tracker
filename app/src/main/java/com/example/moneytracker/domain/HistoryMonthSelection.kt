package com.example.moneytracker.domain

import java.time.YearMonth

/**
 * Pilihan periode RIWAYAT saja. Tidak menyentuh transaksi, saldo, atau grafik.
 *
 * Snapshot cache dapat kosong/sebagian, jadi tidak boleh mengunci bulan awal.
 * Periode yang dipilih pengguna secara eksplisit selalu diutamakan.
 * Setelah snapshot server pertama yang dianggap lengkap, auto-selection berhenti:
 * tambah/edit/hapus transaksi tidak boleh membuat pengguna tiba-tiba pindah bulan.
 *
 * Simpan tiga field ini via rememberSaveable dengan key SessionKey agar rotasi aman,
 * tanpa membawa filter dari sesi lain (termasuk login ulang UID sama).
 */
data class HistoryMonthSelection(
    val month: YearMonth,
    val manuallyChosen: Boolean = false,
    val serverSnapshotAccepted: Boolean = false,
) {
    fun onSnapshot(latestTransactionMonth: YearMonth?, serverVerified: Boolean): HistoryMonthSelection {
        if (manuallyChosen || serverSnapshotAccepted) return this
        return copy(
            month = latestTransactionMonth ?: month,
            serverSnapshotAccepted = serverVerified,
        )
    }

    fun chooseManually(month: YearMonth): HistoryMonthSelection =
        copy(month = month, manuallyChosen = true)
}
