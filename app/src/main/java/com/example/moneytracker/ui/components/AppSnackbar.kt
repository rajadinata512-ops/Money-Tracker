package com.example.moneytracker.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.viewmodel.MessageKind

/**
 * Isi Snackbar + jenis pesannya. Material 3 hanya menyimpan teks, jadi
 * jenis pesan (sukses/gagal/info) dititipkan lewat kelas ini untuk
 * menentukan warna.
 */
class AppSnackbarVisuals(
    override val message: String,
    val kind: MessageKind,
    /**
     * Tahap 4: pemilik pesan transaksi. `ownerUid == null` = pesan
     * autentikasi (tidak terikat akun). `ownerSessionId == null` = hasil akhir
     * server untuk akun itu (boleh tampil di sesi mana pun milik UID yang sama).
     */
    val ownerUid: String? = null,
    val ownerSessionId: Long? = null,
) : SnackbarVisuals {
    override val actionLabel: String? = null

    /** `true` jika pesan ini boleh tampil untuk [session] yang sedang aktif. */
    fun belongsTo(session: SessionKey?): Boolean =
        ownerUid == null || (ownerUid == session?.uid && (ownerSessionId == null || ownerSessionId == session?.sessionId))

    override val withDismissAction: Boolean = false

    // Pesan error biasanya lebih panjang dan perlu dibaca -> tampil lebih lama.
    override val duration: SnackbarDuration =
        if (kind == MessageKind.ERROR) SnackbarDuration.Long else SnackbarDuration.Short
}

/**
 * SnackbarHost dengan warna sesuai palet aplikasi:
 * - SUCCESS -> hijau [AppColors.Income]  (Flutter: `AppColors.income`)
 * - ERROR   -> merah [AppColors.Expense] (Flutter: `Colors.redAccent`,
 *              diganti merah resmi palet agar tidak ada warna di luar palet)
 * - INFO    -> [AppColors.DarkNavy]
 */
@Composable
fun AppSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        val kind = (data.visuals as? AppSnackbarVisuals)?.kind ?: MessageKind.INFO
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(AppRadius.Field),
            containerColor = when (kind) {
                MessageKind.SUCCESS -> androidx.compose.ui.graphics.Color(0xFFD5E9DF)
                MessageKind.ERROR -> androidx.compose.ui.graphics.Color(0xFFF8DEDF)
                MessageKind.INFO -> androidx.compose.ui.graphics.Color(0xFFCCDCE8)
            },
            contentColor = when (kind) {
                MessageKind.SUCCESS -> androidx.compose.ui.graphics.Color(0xFF28664D)
                MessageKind.ERROR -> androidx.compose.ui.graphics.Color(0xFFA33340)
                MessageKind.INFO -> androidx.compose.ui.graphics.Color(0xFF354F65)
            },
        )
    }
}
