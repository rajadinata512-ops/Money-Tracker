package com.example.moneytracker.ui.scanner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius

/**
 * Pilihan sumber foto â€” padanan `_ScanSourceSheet` Flutter (judul, keterangan,
 * "Ambil Foto" dan "Pilih dari Galeri"; teks disalin dari Flutter).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanSourceSheet(
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.OffWhite,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
            Text("Scan Struk", color = AppColors.DarkNavy, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Foto atau pilih struk belanja untuk mencatat transaksi secara otomatis.",
                color = AppColors.DarkNavy.copy(alpha = 0.8f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Foto diproses secara online. " +
                    "Hindari foto yang memuat data pribadi dan periksa hasil scan sebelum menyimpan transaksi.",
                color = AppColors.DarkNavy.copy(alpha = 0.85f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(20.dp))
            SourceOption(Icons.Outlined.PhotoCamera, "Ambil Foto", onCamera)
            Spacer(Modifier.height(12.dp))
            SourceOption(Icons.Outlined.PhotoLibrary, "Pilih dari Galeri", onGallery)
        }
    }
}

@Composable
private fun SourceOption(icon: ImageVector, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(AppRadius.Tile)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(AppColors.CardWhite)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.3f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = AppColors.SlateBlue)
        Spacer(Modifier.width(14.dp))
        Text(label, color = AppColors.DarkNavy, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Dialog "Sedang membaca struk..." â€” padanan `_showScanningDialog` Flutter.
 * Tidak tertutup oleh tombol back / sentuhan di luar (sama dengan Flutter
 * `canPop: false`), tetapi diberi tombol **Batal** supaya pengguna tidak
 * terjebak saat jaringan lambat (Flutter tidak punya).
 */
@Composable
fun ScanProgressDialog(onCancel: () -> Unit) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.Card))
                .background(AppColors.CardWhite)
                .padding(horizontal = 28.dp, vertical = 28.dp),
        ) {
            CircularProgressIndicator(color = AppColors.SlateBlue)
            Spacer(Modifier.height(20.dp))
            Text(
                "Sedang membaca struk...",
                color = AppColors.DarkNavy,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Mohon tunggu sebentar.",
                color = AppColors.DarkNavy.copy(alpha = 0.55f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onCancel) { Text("Batal", color = AppColors.SlateBlue) }
        }
    }
}

/**
 * Scan gagal. Flutter hanya menampilkan SnackBar; di sini dialog dengan dua
 * jalan keluar yang jelas: coba lagi, atau isi form secara manual.
 */
@Composable
fun ScanErrorDialog(
    message: String,
    onRetry: () -> Unit,
    onManual: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.CardWhite,
        title = { Text("Struk tidak berhasil dibaca", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(message, color = AppColors.DarkNavy.copy(alpha = 0.85f)) } },
        confirmButton = { TextButton(onClick = onRetry) { Text("Coba Lagi", color = AppColors.SlateBlue) } },
        dismissButton = { TextButton(onClick = onManual) { Text("Isi Manual", color = AppColors.DarkNavy) } },
    )
}

/**
 * Banner di form yang diisi dari struk â€” padanan banner Flutter
 * "Diisi otomatis dari struk â€” periksa dulu sebelum disimpan."
 * [dateMissing]: tambahan Tahap 7 (B18) jika tanggal struk tidak terbaca.
 */
@Composable
fun ScanPrefillBanner(dateMissing: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(AppRadius.Field)
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.SlateBlue.copy(alpha = 0.10f))
            .border(1.dp, AppColors.SlateBlue.copy(alpha = 0.3f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AppColors.SlateBlue, modifier = Modifier.size(18.dp))
        Column {
            Text(
                "Diisi otomatis dari struk â€” periksa dulu sebelum disimpan.",
                color = AppColors.DarkNavy.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            if (dateMissing) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tanggal tidak terbaca di struk, jadi diisi tanggal hari ini.",
                    color = AppColors.DarkNavy.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                )
            }
        }
    }
}
