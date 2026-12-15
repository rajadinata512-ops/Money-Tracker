package com.example.moneytracker.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.R
import com.example.moneytracker.data.model.SkippedDocument
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.domain.FinancialSummary
import com.example.moneytracker.domain.MonthlyTransactionGroup
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.utils.DateLabels
import com.example.moneytracker.utils.RupiahFormatter
import java.time.ZoneId

/**
 * Kartu saldo (padanan `_BalanceCard` Flutter): gradient SlateBlue -> DarkNavy,
 * saldo besar, lalu Pemasukan | Pengeluaran.
 *
 * Perbaikan bug B23: saldo 30sp di Flutter bisa terpotong untuk nominal
 * 12 digit di layar sempit. Di sini ukuran teks mengecil otomatis
 * ([AutoShrinkText]) sampai muat, minimal 18sp.
 */
@Composable
fun BalanceCard(summary: FinancialSummary, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(AppRadius.Hero)
    Column(
        modifier = modifier
            .fillMaxWidth()
            // Flutter: BoxShadow DarkNavy 25%, blur 20, offset (0, 10).
            .shadow(elevation = 10.dp, shape = shape, spotColor = AppColors.DarkNavy.copy(alpha = 0.25f))
            .background(Brush.linearGradient(listOf(AppColors.SlateBlue, AppColors.DarkNavy)), shape)
            .padding(24.dp),
    ) {
        Text(if (summary.isNegative) "Total Saldo • Defisit" else "Total Saldo",
            color = AppColors.White.copy(alpha = 0.8f), fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        AutoShrinkText(
            text = RupiahFormatter.format(summary.balance),
            maxFontSize = 30.sp,
            minFontSize = 18.sp,
            color = AppColors.White,
            fontWeight = FontWeight.Bold,
        )
        if (summary.hasOverflow) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Total terlalu besar untuk dihitung tepat.",
                color = AppColors.White.copy(alpha = 0.8f),
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SummaryItem(
                icon = Icons.Rounded.ArrowUpward,
                label = "Pemasukan",
                amount = summary.totalIncome,
                color = AppColors.Income,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(36.dp)
                    .background(AppColors.White.copy(alpha = 0.2f)),
            )
            SummaryItem(
                icon = Icons.Rounded.ArrowDownward,
                label = "Pengeluaran",
                amount = summary.totalExpense,
                color = AppColors.Expense,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryItem(icon: ImageVector, label: String, amount: Long, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .background(color.copy(alpha = 0.25f), CircleShape)
                    .padding(4.dp),
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(label, color = AppColors.White.copy(alpha = 0.85f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        AutoShrinkText(
            text = RupiahFormatter.format(amount),
            maxFontSize = 14.sp,
            minFontSize = 10.sp,
            color = AppColors.White,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Teks satu baris yang mengecil 10% per langkah sampai muat di lebar yang
 * tersedia (minimal [minFontSize]). Sebelum ukuran akhir ketemu, teks tidak
 * digambar supaya tidak berkedip. Jika di ukuran minimum masih tidak muat,
 * teks diakhiri "…".
 */
@Composable
fun AutoShrinkText(
    text: String,
    maxFontSize: TextUnit,
    minFontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    var fontSize by remember(text, maxFontSize) { mutableStateOf(maxFontSize) }
    var ready by remember(text, maxFontSize) { mutableStateOf(false) }
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSize.value > minFontSize.value) {
                fontSize = maxOf(fontSize.value * 0.9f, minFontSize.value).sp
            } else {
                ready = true
            }
        },
    )
}

/**
 * Baris status sinkron: data dari cache HP dan/atau perubahan yang menunggu
 * server. Jika metadata Firestore masih menandai perubahan tertunda yang
 * tidak terhitung ([hasUncountedPending]), banner TETAP tampil — data tidak
 * dianggap sudah tersinkron.
 */
@Composable
fun SyncStatusBanner(
    isFromCache: Boolean,
    pendingCount: Int,
    modifier: Modifier = Modifier,
    hasUncountedPending: Boolean = false,
) {
    val parts = syncStatusParts(isFromCache, pendingCount, hasUncountedPending)
    if (parts.isEmpty()) return
    Notice(
        icon = if (isFromCache) Icons.Rounded.CloudOff else Icons.Rounded.Sync,
        tint = AppColors.SlateBlue,
        text = parts.joinToString(" "),
        modifier = modifier,
    )
}

/**
 * Peringatan WAJIB dari Tahap 4: ada dokumen yang tidak bisa dibaca sehingga
 * TIDAK ikut dihitung. Tanpa peringatan ini saldo terlihat lengkap padahal tidak.
 * Alasan dikelompokkan, mis. "nominal berisi pecahan (2)".
 */
@Composable
fun SkippedDocumentsWarning(skipped: List<SkippedDocument>, modifier: Modifier = Modifier) {
    if (skipped.isEmpty()) return
    val reasons = skipped.groupingBy { it.reason }.eachCount()
        .entries
        .sortedByDescending { it.value }
        .joinToString("\n") { (reason, count) -> "• ${reason.label} ($count)" }
    Notice(
        icon = Icons.Rounded.Warning,
        tint = AppColors.Expense,
        text = "${skipped.size} transaksi tidak ikut dihitung karena datanya tidak valid, " +
            "jadi saldo di atas mungkin belum lengkap.\n$reasons",
        modifier = modifier,
    )
}

@Composable
private fun Notice(icon: ImageVector, tint: Color, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(tint.copy(alpha = 0.10f), RoundedCornerShape(AppRadius.Field))
            .padding(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = AppColors.DarkNavy, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

/** Judul "Riwayat Transaksi" + jumlah transaksi valid. */
@Composable
fun HistoryHeader(count: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Riwayat Transaksi",
            color = AppColors.DarkNavy,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text("$count transaksi", color = AppColors.DarkNavy.copy(alpha = 0.55f), fontSize = 12.sp)
    }
}

/**
 * Pembatas bulan (padanan `_MonthHeaderCard` Flutter): nama bulan di kiri,
 * total pemasukan/pengeluaran bulan itu di kanan, lalu garis tipis.
 */
@Composable
fun MonthHeader(group: MonthlyTransactionGroup, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                group.label,
                color = AppColors.DarkNavy,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "Pemasukan: ${RupiahFormatter.format(group.summary.totalIncome)}\n" +
                    "Pengeluaran: ${RupiahFormatter.format(group.summary.totalExpense)}",
                color = AppColors.GreyishBlue,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.End,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AppColors.GreyishBlue.copy(alpha = 0.3f)),
        )
    }
}

/**
 * Satu transaksi (padanan `_TransactionTile` Flutter).
 * Ketuk = edit; tekan lama = konfirmasi hapus (swipe sengaja tidak dipakai,
 * sama dengan keputusan Flutter, supaya data tidak terhapus karena tergeser).
 * Transaksi yang belum dikonfirmasi server diberi keterangan "menunggu server".
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionTile(
    transaction: TransactionModel,
    zoneId: ZoneId,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (transaction.isIncome) AppColors.Income else AppColors.Expense
    val sign = if (transaction.isIncome) "+" else "-"
    val shape = RoundedCornerShape(AppRadius.Tile)
    var meta = "${transaction.category} · ${DateLabels.shortDateTime(transaction.date, zoneId)}"
    if (transaction.hasPendingWrites) meta += " · menunggu server"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardWhite)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.3f), shape)
            .combinedClickable(
                onClickLabel = "Edit transaksi",
                onLongClickLabel = "Hapus transaksi",
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .background(color.copy(alpha = 0.15f), CircleShape)
                .padding(10.dp),
        ) {
            Icon(
                if (transaction.isIncome) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = transaction.type.label,
                tint = color,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                transaction.title,
                color = AppColors.DarkNavy,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                meta,
                color = AppColors.DarkNavy.copy(alpha = 0.55f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            sign + RupiahFormatter.format(transaction.amount),
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
    }
}

/**
 * Riwayat kosong: foto kucing (dari pemilik proyek) yang duduk tegak dan
 * menunjuk ke kanan-bawah, ke arah tombol +, persis contoh tampilannya.
 * Gambar diambil dari contoh itu, latarnya dibuat transparan, potongan
 * bawahnya dipudarkan. (Kucing memegang uang dipakai sebagai ikon aplikasi.)
 */
@Composable
fun EmptyHistory(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Belum ada transaksi.\nTekan tombol + untuk menambah.",
            color = AppColors.DarkNavy.copy(alpha = 0.55f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Image(
                painter = painterResource(R.drawable.cat_pointing),
                contentDescription = null,
                modifier = Modifier
                    .size(188.dp)
                    .padding(end = 22.dp),
            )
        }
    }
}

/** Status memuat seluruh layar. */
@Composable
fun DashboardLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = AppColors.SlateBlue)
            Spacer(Modifier.height(16.dp))
            Text("Memuat transaksi…", color = AppColors.DarkNavy.copy(alpha = 0.6f), fontSize = 13.sp)
        }
    }
}

/**
 * Gagal memuat — DIBEDAKAN dari riwayat kosong (perbaikan bug B12: Flutter
 * menampilkan error izin/jaringan sebagai "Belum ada transaksi").
 */
@Composable
fun DashboardError(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = AppColors.Expense, modifier = Modifier.size(48.dp))
            Text(
                "Transaksi gagal dimuat",
                color = AppColors.DarkNavy,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            Text(message, color = AppColors.DarkNavy.copy(alpha = 0.7f), fontSize = 13.sp, textAlign = TextAlign.Center)
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(AppRadius.Button),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.SlateBlue, contentColor = AppColors.White),
            ) {
                Text("Coba lagi", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
