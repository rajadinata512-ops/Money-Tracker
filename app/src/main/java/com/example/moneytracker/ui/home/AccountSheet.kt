package com.example.moneytracker.ui.home

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextAlign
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
 * `ProfileSheet` Flutter). Isinya dipindah dari layar sementara Tahap 3â€“4
 * (`HomePlaceholderScreen`, sudah dihapus): status akun, tombol Daftar/Masuk
 * untuk tamu, Keluar dengan konfirmasi + peringatan perubahan tertunda.
 *
 * Tahap 8 (profil final): avatar berisi huruf awal nama/email (tamu: ikon
 * orang), dan catatan tamu menjelaskan dua jalan aman: Daftar (UID & data
 * tetap) atau Masuk ke akun yang sudah ada sambil menyalin transaksi tamu
 * (B05). Nama file tetap `AccountSheet.kt` (rencana Tahap 1:
 * `ui/profile/ProfileSheet.kt`) supaya tidak ada file yang harus dihapus.
 *
 * [extraContent] = akses pemulihan transfer tamu. Alat pengujian tetap
 * berada pada source set debug namun tidak dipanggil dalam UI akun.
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

    // ACCOUNT_SWIPE_V8
    AccountSwipePanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Akun", color = AppColors.DarkNavy, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            AccountCard(user)

            if (user.isAnonymous) {
                InfoNote(
                    "Anda memakai akun tamu. Jika keluar atau berganti HP sebelum " +
                        "mendaftar, akses ke transaksi tamu mungkin tidak bisa dipulihkan. " +
                        "Daftar mempertahankan akun dan data ini, masuk ke akun lain " +
                        "memerlukan proses penyalinan transaksi yang aman.",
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

            // Tombol Keluar dipindahkan ke atas agar tidak terkubur di bawah
            // panel diagnostik panjang atau detail teknis.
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

            // Bagian pemulihan ditampilkan hanya untuk akun yang bisa menjadi tujuan
            // transfer. Isi lambda dari root hanya aksi cek/pemulihan, BUKAN diagnostik.
            // Status transfer tanpa verifikasi dinilai belum diketahui: akses tidak disembunyikan.
            if (!user.isAnonymous) extraContent()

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
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier.size(68.dp)
                    .background(AppColors.SlateBlue.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val initial = ProfileLabels.avatarInitial(user)
                if (initial == null) {
                    Icon(Icons.Rounded.Person, contentDescription = null,
                        tint = AppColors.SlateBlue, modifier = Modifier.size(32.dp))
                } else {
                    Text(initial, color = AppColors.SlateBlue, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                ProfileLabels.accountTitle(user),
                color = AppColors.DarkNavy,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            ProfileLabels.secondaryEmail(user)?.let { email ->
                Text(
                    email, color = AppColors.DarkNavy.copy(alpha = 0.72f), fontSize = 13.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                if (user.isAnonymous) "Akun Tamu" else "Akun Terdaftar",
                color = AppColors.SlateBlue,
                fontSize = 12.sp,
            )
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
