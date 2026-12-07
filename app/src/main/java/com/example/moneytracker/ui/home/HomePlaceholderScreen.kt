package com.example.moneytracker.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.ui.components.PendingWritesWarning
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.ui.theme.MoneyTrackerTheme
import com.example.moneytracker.viewmodel.PendingWriteStatus

/**
 * SEMENTARA (Tahap 3): pengganti dashboard untuk menguji autentikasi.
 * Tahap 4 menambahkan slot [extraContent] untuk bagian uji transaksi.
 * Diganti dashboard asli di Tahap 5; info akun dipindah ke bottom sheet
 * profil di Tahap 8.
 *
 * Menampilkan: status akun (Tamu / email / nama Google), metode login,
 * UID yang dipendekkan, tombol Daftar/Masuk untuk tamu, dan Keluar dengan
 * konfirmasi. Teks untuk tamu sudah diperbaiki (bug B06): data tamu
 * tersimpan di Firestore berdasarkan UID anonymous, BUKAN hanya di HP.
 */
@Composable
fun HomePlaceholderScreen(
    user: SessionUser,
    isLoggingOut: Boolean,
    isBusy: Boolean,
    onRegisterClick: () -> Unit,
    onLoginClick: () -> Unit,
    onLogoutConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    pendingWrites: PendingWriteStatus = PendingWriteStatus.NONE,
    isSyncingPending: Boolean = false,
    onSyncPending: () -> Unit = {},
    extraContent: @Composable () -> Unit = {},
) {
    // Di-key dengan UID: dialog tidak terbawa ke akun lain.
    var showLogoutDialog by rememberSaveable(user.uid) { mutableStateOf(false) }

    Surface(modifier = modifier.fillMaxSize(), color = AppColors.OffWhite) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Money Tracker", color = AppColors.DarkNavy, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "Layar sementara untuk menguji login (Tahap 3) dan transaksi (Tahap 4). Dashboard dibangun di Tahap 5.",
                color = AppColors.DarkNavy.copy(alpha = 0.6f),
                fontSize = 13.sp,
            )

            AccountCard(user)

            if (user.isAnonymous) {
                InfoNote(
                    "Transaksi akun tamu disimpan di Cloud Firestore berdasarkan UID anonymous di atas. " +
                        "Jika keluar atau ganti HP tanpa mendaftar, akun tamu ini tidak bisa dibuka lagi. " +
                        "Daftarkan akun agar data tetap aman — UID dan data tamu tidak berubah.",
                )
                Button(
                    onClick = onRegisterClick,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(AppRadius.Button),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.SlateBlue, contentColor = AppColors.White),
                ) {
                    ButtonContent(Icons.Rounded.PersonAdd, "Daftar Akun (data tamu ikut)")
                }
                OutlinedButton(
                    onClick = onLoginClick,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(AppRadius.Button),
                ) {
                    ButtonContent(Icons.AutoMirrored.Rounded.Login, "Masuk ke Akun yang Sudah Ada", AppColors.DarkNavy)
                }
            }

            extraContent()

            Button(
                onClick = { showLogoutDialog = true },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(50.dp),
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
                Icon(Icons.Rounded.Person, contentDescription = null, tint = AppColors.SlateBlue, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    accountTitle(user),
                    color = AppColors.DarkNavy,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (!user.isAnonymous && user.displayName != null && user.email != null) {
                    Text(user.email, color = AppColors.DarkNavy.copy(alpha = 0.7f), fontSize = 13.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Metode login: ${signInMethodLabel(user)}",
                    color = AppColors.DarkNavy.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                )
                Text(
                    "UID: ${shortUid(user.uid)}",
                    color = AppColors.DarkNavy.copy(alpha = 0.6f),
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
        Text(text, color = AppColors.DarkNavy, fontSize = 13.sp)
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
            Column {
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
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) {
                    Text("Batal", color = AppColors.SlateBlue)
                }
                if (isGuest) {
                    TextButton(onClick = onRegisterInstead) {
                        Text("Daftar Akun", color = AppColors.SlateBlue, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(if (isGuest || pendingWrites.needsWarning) "Tetap Keluar" else "Keluar", color = AppColors.Expense, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

private fun accountTitle(user: SessionUser): String = when {
    user.isAnonymous -> "Pengguna Tamu"
    user.displayName != null -> user.displayName
    else -> user.email ?: "-"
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

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun HomePlaceholderGuestPreview() {
    MoneyTrackerTheme {
        HomePlaceholderScreen(
            user = SessionUser(uid = "M2mJ12abcdefghijp212", email = null, isAnonymous = true),
            isLoggingOut = false,
            isBusy = false,
            onRegisterClick = {},
            onLoginClick = {},
            onLogoutConfirmed = {},
        )
    }
}
