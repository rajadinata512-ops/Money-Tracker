package com.example.moneytracker.ui.transaction

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius

/**
 * Konfirmasi hapus satu transaksi — padanan dialog "Hapus Transaksi?" Flutter
 * (dipakai dari tekan-lama di riwayat dan dari tombol hapus di form edit).
 * Teks sama dengan versi form Flutter (yang lebih lengkap).
 *
 * @param isBusy `true` jika operasi tulis lain masih berjalan: tombol Hapus
 *   dinonaktifkan dan alasannya ditampilkan (Tahap 5 final fix), supaya
 *   penghapusan tidak diabaikan diam-diam.
 */
@Composable
fun DeleteTransactionDialog(
    title: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isBusy: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.OffWhite,
        shape = RoundedCornerShape(AppRadius.Tile),
        title = { Text("Hapus Transaksi?", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Transaksi \"$title\" akan dihapus permanen dan tidak bisa dikembalikan.",
                    color = AppColors.DarkNavy.copy(alpha = 0.7f),
                )
                if (isBusy) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Menunggu perubahan lain selesai diproses…",
                        color = AppColors.SlateBlue,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = AppColors.SlateBlue) }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !isBusy) {
                Text(
                    "Hapus",
                    color = if (isBusy) AppColors.Expense.copy(alpha = 0.4f) else AppColors.Expense,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}
