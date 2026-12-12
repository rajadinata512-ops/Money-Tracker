package com.example.moneytracker.ui.auth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.moneytracker.domain.AuthValidator
import com.example.moneytracker.domain.GuestTransferPlan
import com.example.moneytracker.domain.PendingTransferStatus
import com.example.moneytracker.ui.components.PendingWritesWarning
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.viewmodel.PendingTransferUi
import com.example.moneytracker.viewmodel.PendingWriteStatus

/**
 * Dialog "Reset Password" — padanan `_showForgotPasswordDialog` (Flutter).
 * Judul, teks, dan label tombol ("Batal", "Kirim Link Reset") sama dengan
 * Flutter. Selama mengirim, dialog tidak bisa ditutup dan tombol berubah
 * menjadi spinner.
 *
 * @param initialEmail email yang sudah diketik di halaman login (bisa kosong).
 */
@Composable
fun ForgotPasswordDialog(
    initialEmail: String,
    isSending: Boolean,
    onSend: (email: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var showError by rememberSaveable { mutableStateOf(false) }
    val error = if (showError) AuthValidator.validateEmail(email) else null

    fun send() {
        showError = true
        if (AuthValidator.validateEmail(email) == null) onSend(email.trim())
    }

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !isSending, dismissOnClickOutside = !isSending),
        containerColor = AppColors.OffWhite,
        shape = RoundedCornerShape(AppRadius.Tile),
        title = {
            Text("Reset Password", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Masukkan email akun Anda. Kami akan mengirimkan tautan untuk membuat password baru.",
                    color = AppColors.DarkNavy.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSending,
                    singleLine = true,
                    placeholder = { Text("nama@email.com", fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Outlined.MailOutline, contentDescription = null, tint = AppColors.GreyishBlue) },
                    isError = error != null,
                    supportingText = if (error != null) {
                        { Text(error) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    shape = RoundedCornerShape(AppRadius.Button),
                    colors = loginFieldColors(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSending) {
                Text("Batal", color = AppColors.SlateBlue)
            }
        },
        confirmButton = {
            Button(
                onClick = { send() },
                enabled = !isSending,
                shape = RoundedCornerShape(AppRadius.Chip),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.SlateBlue,
                    contentColor = AppColors.White,
                    disabledContainerColor = AppColors.SlateBlue.copy(alpha = 0.6f),
                    disabledContentColor = AppColors.White,
                ),
            ) {
                if (isSending) ButtonSpinner(color = AppColors.White, size = 18) else Text("Kirim Link Reset")
            }
        },
    )
}

/**
 * Peringatan saat pengguna TAMU masuk ke akun yang SUDAH terdaftar.
 *
 * Kenapa perlu: transaksi tamu tersimpan di Firestore di bawah UID anonymous.
 * Masuk ke akun lain berarti berganti UID, sehingga transaksi tamu tidak
 * terlihat lagi dan akun tamu tidak bisa dibuka kembali setelah keluar.
 *
 * Tahap 8 (perbaikan B05): pilihan "Salin transaksi tamu ke akun ini"
 * (dicentang otomatis). Jika dicentang, transaksi tamu dibaca dulu selagi
 * masih tamu, lalu ditulis ke akun tujuan setelah berhasil masuk.
 * Untuk membuat akun BARU, jalan terbaik tetap "Daftar" (account linking:
 * UID dan data tamu tetap, tanpa salin).
 *
 * @param guestTransactionCount jumlah transaksi tamu yang tampil di
 *   dashboard; `null` = belum diketahui (data belum termuat). 0 = tidak ada
 *   yang perlu disalin (pilihan disembunyikan).
 * @param onConfirm dipanggil dengan pilihan salin (`true`/`false`).
 */
@Composable
fun GuestSwitchDialog(
    targetLabel: String,
    onConfirm: (copyGuestData: Boolean) -> Unit,
    onDismiss: () -> Unit,
    guestUid: String = "",
    guestTransactionCount: Int? = null,
    copyAllowed: Boolean = true,
    pendingWrites: PendingWriteStatus = PendingWriteStatus.NONE,
    isSyncingPending: Boolean = false,
    onSyncPending: () -> Unit = {},
) {
    // Jumlah dashboard dapat berasal dari cache (termasuk angka 0 palsu).
    // Sediakan Masuk & Salin selama identitas bisa diverifikasi; prosesnya
    // tetap DIHENTIKAN jika pembacaan server tidak lengkap / pending writes.
    val canCopy = copyAllowed
    // Di-key dengan UID dan tujuan: keputusan tidak menyeberang ke akun lain.
    var copyGuestData by rememberSaveable(guestUid, targetLabel) { mutableStateOf(true) }
    val willCopy = canCopy && copyGuestData
    val countText = guestTransactionCount?.let { "$it transaksi tamu (perkiraan layar)" }
        ?: "transaksi tamu (jumlah belum diverifikasi server)"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.OffWhite,
        shape = RoundedCornerShape(AppRadius.Tile),
        title = {
            Text("Tinggalkan akun Tamu?", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Anda sedang memakai akun Tamu. Transaksi tamu tersimpan di Cloud Firestore " +
                        "berdasarkan UID anonymous akun tamu ini, dan akun tamu tidak bisa dibuka lagi " +
                        "setelah Anda masuk ke $targetLabel.",
                    color = AppColors.DarkNavy.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                )
                if (!copyAllowed) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Akun Google ini tidak menyediakan email atau identitas tujuan yang " +
                            "dapat diverifikasi sebelum login. Masuk & Salin tidak diizinkan, " +
                            "agar transfer tidak salah dikaitkan dengan akun lain.",
                        color = AppColors.Expense,
                        fontSize = 13.sp,
                    )
                }
                if (canCopy) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = copyGuestData,
                                role = Role.Checkbox,
                                onValueChange = { copyGuestData = it },
                            ),
                    ) {
                        Checkbox(
                            checked = copyGuestData,
                            onCheckedChange = null, // ditangani Row (area sentuh satu baris penuh)
                            colors = CheckboxDefaults.colors(checkedColor = AppColors.SlateBlue),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Salin $countText ke akun ini",
                            color = AppColors.DarkNavy,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (willCopy) {
                        "Salinan hanya dibuat setelah server memastikan seluruh transaksi Tamu " +
                            "sudah tersinkron. Transfer memerlukan internet; jika koneksi gagal, " +
                            "akun Tamu tidak ditinggalkan dan Anda dapat mencoba lagi."
                    } else if (!copyAllowed) {
                        "Jika memilih Tetap Masuk, transaksi tamu TIDAK ikut pindah dan " +
                            "mungkin tidak bisa diakses lagi setelah UID akun berubah."
                    } else if (canCopy) {
                        "Transaksi tamu TIDAK ikut pindah dan tidak bisa diakses lagi."
                    } else {
                        "Jumlah transaksi Tamu belum dipastikan dari server. Masuk tanpa menyalin dapat membuat data Tamu " +
                            "tidak bisa diakses lagi."
                    },
                    color = if (willCopy || !canCopy) AppColors.DarkNavy.copy(alpha = 0.8f) else AppColors.Expense,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Ingin membuat akun BARU? Pilih Batal lalu \"Daftar\" — data tamu ikut tanpa perlu disalin.",
                    color = AppColors.DarkNavy.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
                // Tahap 4: perubahan tertunda (atau status yang belum diketahui).
                PendingWritesWarning(
                    status = pendingWrites,
                    isGuest = true,
                    isSyncing = isSyncingPending,
                    onSync = onSyncPending,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = AppColors.SlateBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(willCopy) }) {
                Text(
                    if (willCopy) "Masuk & Salin" else "Tetap Masuk",
                    color = if (willCopy) AppColors.SlateBlue else AppColors.Expense,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

/**
 * Tahap 8 (final fix): penyalinan transaksi tamu ke akun ini belum selesai.
 * Muncul setelah "Masuk & Salin" yang belum terkonfirmasi / gagal, dan saat
 * aplikasi dibuka lagi dengan akun tujuan.
 *
 * - Coba Lagi / Lanjutkan: hanya mengirim ID yang belum pernah dicoba,
 *   dengan penulisan bersyarat; tidak menimpa edit maupun memulihkan hapusan.
 * - Nanti: dialog ditutup, salinan terenkripsi tetap disimpan.
 * - Buang: hanya setelah peringatan kedua (termasuk: tulisan yang sudah
 *   masuk antrean Firestore TIDAK ikut batal). Jika penghapusan gagal,
 *   dialog tetap terbuka (diatur AuthViewModel). Tidak ditampilkan saat
 *   salinan belum bisa dibaca (pemiliknya belum bisa dipastikan).
 * Teks dari [GuestTransferPlan.pendingMessage] (tidak menyebut transaksi yang
 * sudah terkonfirmasi sebagai gagal).
 */
@Composable
fun PendingGuestTransferDialog(
    transfer: PendingTransferUi,
    isBusy: Boolean,
    onRetry: () -> Unit,
    onLater: () -> Unit,
    onDiscard: () -> Unit,
) {
    var confirmDiscard by rememberSaveable(transfer.targetUid) { mutableStateOf(false) }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = AppColors.OffWhite,
            shape = RoundedCornerShape(AppRadius.Tile),
            title = {
                Text(
                    if (transfer.isLocalCleanup) "Hapus salinan lokal secara permanen?" else "Buang penyalinan?",
                    color = AppColors.DarkNavy, fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        if (transfer.isLocalCleanup) GuestTransferPlan.localCleanupWarning()
                        else GuestTransferPlan.discardWarning(transfer.total, transfer.targetLabel),
                        color = AppColors.DarkNavy.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Kembali", color = AppColors.SlateBlue) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        onDiscard()
                    },
                    enabled = !isBusy,
                ) {
                    Text(
                        if (transfer.isLocalCleanup) "Ya, Hapus File Lokal" else "Buang",
                        color = AppColors.Expense, fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        containerColor = AppColors.OffWhite,
        shape = RoundedCornerShape(AppRadius.Tile),
        title = {
            Text(
                when {
                    transfer.isLocalCleanup -> "File pemulihan lokal perlu ditangani"
                    transfer.status == PendingTransferStatus.RESUMABLE -> "Lanjutkan penyalinan?"
                    else -> "Penyalinan belum selesai"
                },
                color = AppColors.DarkNavy,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    GuestTransferPlan.pendingMessage(transfer.status, transfer.total, transfer.confirmedItems, transfer.targetLabel),
                    color = AppColors.DarkNavy.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                )
                if (!transfer.isLocalCleanup && !transfer.isIdentityUnverified &&
                    transfer.status != PendingTransferStatus.STORAGE_UNAVAILABLE) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { confirmDiscard = true }, enabled = !isBusy) {
                        Text("Buang penyalinan…", color = AppColors.Expense, fontSize = 13.sp)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onLater, enabled = !isBusy) { Text("Nanti", color = AppColors.DarkNavy) }
        },
        confirmButton = {
            TextButton(
                onClick = if (transfer.isLocalCleanup) { { confirmDiscard = true } } else onRetry,
                enabled = !isBusy,
            ) {
                Text(
                    when {
                        isBusy -> "Memproses..."
                        transfer.isLocalCleanup -> "Hapus file lokal…"
                        transfer.status == PendingTransferStatus.RESUMABLE -> "Lanjutkan"
                        transfer.isIdentityUnverified -> "Periksa Verifikasi"
                        else -> "Coba Lagi"
                    },
                    color = if (transfer.isLocalCleanup) AppColors.Expense else AppColors.SlateBlue,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}
