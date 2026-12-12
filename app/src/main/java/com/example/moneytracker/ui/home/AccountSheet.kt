package com.example.moneytracker.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.domain.ProfileLabels
import com.example.moneytracker.ui.components.PendingWritesWarning
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.viewmodel.PendingWriteStatus

/**
 * Lembar "Akun" yang dibuka dari ikon profil di dashboard (padanan
 * `ProfileSheet` Flutter). Isinya dipindah dari layar sementara Tahap 3–4
 * (`HomePlaceholderScreen`, sudah dihapus): status akun, tombol Daftar/Masuk
 * untuk tamu, Keluar dengan konfirmasi + peringatan perubahan tertunda.
 *
 * Tahap 8 (profil final): avatar berisi huruf awal nama/email (tamu: ikon
 * orang), dan catatan tamu menjelaskan dua jalan aman: Daftar (UID & data
 * tetap) atau Masuk ke akun yang sudah ada sambil menyalin transaksi tamu
 * (B05). Nama file tetap `AccountSheet.kt` (rencana Tahap 1:
 * `ui/profile/ProfileSheet.kt`) supaya tidak ada file yang harus dihapus.
 *
 * [extraContent] = halaman diagnostik transaksi (isi nyata hanya di build debug).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
    user: SessionUser,
    isLoggingOut: Boolean,
    isBusy: Boolean,
    pendingWrites: PendingWriteStatus,
    isSyncingPending: Boolean,
    onSyncPending: () -> Unit,
    onRegisterClick: () -> Unit,
    onLoginClick: () -> Unit,
    onLogoutConfirmed: () -> Unit,
    onDismiss: () -> Unit,
    extraContent: @Composable () -> Unit = {},
) {
    // Di-key dengan SESI: dialog tidak terbawa ke akun lain maupun ke sesi login berikutnya.
    var showLogoutDialog by rememberSaveable(user.sessionKey) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.OffWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Akun", color = AppColors.DarkNavy, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            AccountCard(user)

            if (user.isAnonymous) {
                InfoNote(
                    "Transaksi akun tamu disimpan di Cloud Firestore berdasarkan UID anonymous di atas. " +
                        "Jika keluar atau ganti HP tanpa mendaftar, akun tamu ini tidak bisa dibuka lagi.\n\n" +
                        "• Belum punya akun: Daftar — UID dan data tamu tetap.\n" +
                        "• Sudah punya akun: Masuk — transaksi tamu bisa disalin ke akun itu.",
                )
                Button(
                    onClick = onRegisterClick,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(AppRadius.Button),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.SlateBlue, contentColor = AppColors.White),
                ) {
                    ButtonContent(Icons.Rounded.PersonAdd, "Daftar Akun (data tamu ikut)")
                }
                OutlinedButton(
                    onClick = onLoginClick,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(AppRadius.Button),
                ) {
                    ButtonContent(Icons.AutoMirrored.Rounded.Login, "Masuk ke Akun yang Sudah Ada", AppColors.DarkNavy)
                }
            }

            extraContent()

            Button(
                onClick = { showLogoutDialog = true },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(AppRadius.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Expense,
                    contentColor = AppColors.White,
                    disabledContainerColor = AppColors.Expense.copy(alpha = 0.6f),
                    disabledContentColor = AppColors.White,
                ),
            ) {
                if (isLoggingOut) {
                    CircularProgressIndicator(color = AppColors.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                } else {
                    ButtonContent(Icons.AutoMirrored.Rounded.Logout, "Keluar")
                }
            }
        }
    }

    if (showLogoutDialog) {
        LogoutDialog(
            isGuest = user.isAnonymous,
            pendingWrites = pendingWrites,
            isSyncingPending = isSyncingPending,
            onSyncPending = onSyncPending,
            onConfirm = {
                showLogoutDialog = false
                onLogoutConfirmed()
            },
            onRegisterInstead = {
                showLogoutDialog = false
                onRegisterClick()
            },
            onDismiss = { showLogoutDialog = false },
        )
    }
}

@Composable
private fun AccountCard(user: SessionUser) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.Card),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardWhite),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(AppColors.SlateBlue.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val initial = ProfileLabels.avatarInitial(user)
                if (initial == null) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = AppColors.SlateBlue, modifier = Modifier.size(28.dp))
                } else {
                    Text(initial, color = AppColors.SlateBlue, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    ProfileLabels.accountTitle(user),
                    color = AppColors.DarkNavy,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                ProfileLabels.secondaryEmail(user)?.let { email ->
                    Text(email, color = AppColors.DarkNavy.copy(alpha = 0.85f), fontSize = 13.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Metode login: ${signInMethodLabel(user)}",
                    color = AppColors.DarkNavy.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
                Text(
                    "UID: ${shortUid(user.uid)}",
                    color = AppColors.DarkNavy.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun InfoNote(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.SlateBlue.copy(alpha = 0.10f), RoundedCornerShape(AppRadius.Tile))
            .padding(14.dp),
    ) {
        Icon(Icons.Rounded.Info, contentDescription = null, tint = AppColors.SlateBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, modifier = Modifier.weight(1f), color = AppColors.DarkNavy, fontSize = 13.sp)
    }
}

@Composable
private fun ButtonContent(icon: ImageVector, text: String, tint: Color = AppColors.White) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(text, color = tint, fontWeight = FontWeight.SemiBold)
}

/**
 * Konfirmasi keluar. Untuk TAMU (perbaikan bug B07) peringatannya lebih
 * keras karena akun anonymous tidak bisa dimasuki lagi setelah logout,
 * dan ditawarkan jalan aman "Daftar Akun".
 */
@Composable
private fun LogoutDialog(
    isGuest: Boolean,
    pendingWrites: PendingWriteStatus,
    isSyncingPending: Boolean,
    onSyncPending: () -> Unit,
    onConfirm: () -> Unit,
    onRegisterInstead: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.OffWhite,
        shape = RoundedCornerShape(AppRadius.Tile),
        title = {
            Text(
                if (isGuest) "Keluar dari akun Tamu?" else "Keluar dari akun?",
                color = AppColors.DarkNavy,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (isGuest) {
                        "Akun tamu tidak punya email atau password, jadi setelah keluar akun ini TIDAK bisa " +
                            "dibuka lagi dan transaksi tamu tidak dapat diakses.\n\n" +
                            "Daftarkan akun terlebih dahulu agar transaksi tetap aman."
                    } else {
                        "Anda bisa masuk lagi kapan saja dengan akun yang sama."
                    },
                    color = AppColors.DarkNavy.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                )
                // Tahap 4: perubahan yang belum dikonfirmasi server, atau
                // status yang belum diketahui (data belum termuat).
                PendingWritesWarning(
                    status = pendingWrites,
                    isGuest = isGuest,
                    isSyncing = isSyncingPending,
                    onSync = onSyncPending,
                )
                // Aksi ketiga berada dalam isi agar tombol dialog tidak
                // bertabrakan pada lebar 320dp / ukuran font 200%.
                if (isGuest) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onRegisterInstead,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("Daftar Akun", color = AppColors.DarkNavy)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = AppColors.SlateBlue)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(if (isGuest || pendingWrites.needsWarning) "Tetap Keluar" else "Keluar", color = AppColors.Expense, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}


private fun signInMethodLabel(user: SessionUser): String {
    if (user.isAnonymous) return "Tamu (anonymous)"
    val hasPassword = SessionUser.PROVIDER_PASSWORD in user.providerIds
    val hasGoogle = SessionUser.PROVIDER_GOOGLE in user.providerIds
    return when {
        hasPassword && hasGoogle -> "Email & password + Google"
        hasGoogle -> "Google"
        hasPassword -> "Email & password"
        else -> "-"
    }
}

/**
 * UID dipendekkan (6 karakter awal + 4 akhir) — cukup untuk mencocokkan
 * dengan Firebase Console saat pengujian tanpa menampilkan UID utuh.
 */
private fun shortUid(uid: String): String =
    if (uid.length <= 10) uid else "${uid.take(6)}…${uid.takeLast(4)}"
