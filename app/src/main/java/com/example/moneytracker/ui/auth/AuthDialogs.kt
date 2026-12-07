package com.example.moneytracker.ui.auth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.moneytracker.domain.AuthValidator
import com.example.moneytracker.ui.components.PendingWritesWarning
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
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
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !isSending, dismissOnClickOutside = !isSending),
        containerColor = AppColors.OffWhite,
        shape = RoundedCornerShape(AppRadius.Tile),
        title = {
            Text("Reset Password", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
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
 * Jalan aman yang ditawarkan: batal, lalu pakai "Daftar" (account linking)
 * agar data tamu ikut ke akun baru.
 */
@Composable
fun GuestSwitchDialog(
    targetLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    pendingWrites: PendingWriteStatus = PendingWriteStatus.NONE,
    isSyncingPending: Boolean = false,
    onSyncPending: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.OffWhite,
        shape = RoundedCornerShape(AppRadius.Tile),
        title = {
            Text("Tinggalkan akun Tamu?", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    "Anda sedang memakai akun Tamu. Transaksi tamu tersimpan di Cloud Firestore " +
                        "berdasarkan UID anonymous akun tamu ini.\n\n" +
                        "Jika Anda masuk ke $targetLabel, transaksi tamu TIDAK ikut pindah dan " +
                        "akun tamu tidak bisa dibuka lagi.\n\n" +
                        "Agar transaksi tamu tetap aman, pilih Batal lalu gunakan \"Daftar\" " +
                        "untuk membuat akun baru — data tamu otomatis ikut ke akun baru.",
                    color = AppColors.DarkNavy.copy(alpha = 0.8f),
                    fontSize = 14.sp,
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
            TextButton(onClick = onConfirm) {
                Text("Tetap Masuk", color = AppColors.Expense, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
