package com.example.moneytracker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.viewmodel.PendingWriteStatus

/**
 * Peringatan perubahan transaksi yang belum dikonfirmasi server, dipakai
 * dialog Keluar dan dialog pindah dari akun Tamu (Tahap 4).
 *
 * Tidak tampil sama sekali jika status PASTI nol. Jika data akun belum
 * termuat, status dianggap TIDAK DIKETAHUI (bukan nol) dan tetap
 * diperingatkan. Tombol "Kirim dulu" hanya menunggu (maks. 10 detik);
 * tidak ada data atau cache yang dihapus.
 *
 * @param isGuest akun tamu: perubahan tertunda tidak akan pernah terkirim
 *   setelah akun ditinggalkan, karena akun tamu tidak bisa dimasuki lagi.
 */
@Composable
fun PendingWritesWarning(
    status: PendingWriteStatus,
    isGuest: Boolean,
    isSyncing: Boolean,
    onSync: () -> Unit,
) {
    if (!status.needsWarning) return
    Column {
        Spacer(Modifier.height(12.dp))
        Text(pendingWarningText(status, isGuest), color = AppColors.Expense, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onSync, enabled = !isSyncing) {
            if (isSyncing) {
                CircularProgressIndicator(color = AppColors.SlateBlue, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text("Kirim dulu (maks. 10 detik)", color = AppColors.DarkNavy)
        }
    }
}
