package com.example.moneytracker.ui.foundation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.R
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.ui.theme.MoneyTrackerTheme

/**
 * LAYAR SEMENTARA TAHAP 1 — bukan fitur aplikasi.
 *
 * Tujuannya membuktikan bahwa fondasi project sudah benar sebelum Firebase
 * dipasang: palet warna, font Roboto, bentuk sudut, ikon extended, gambar
 * maskot di drawable-nodpi, dan edge-to-edge. File ini akan DIHAPUS di
 * Tahap 3 saat root aplikasi + gerbang autentikasi dibuat.
 *
 * Sengaja tidak menampilkan angka saldo/transaksi apa pun, karena data
 * keuangan nanti wajib berasal dari Firestore (bukan angka hardcode).
 */
@Composable
fun ThemeCheckScreen(modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AppColors.OffWhite,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Header()
            GradientCardSample()
            PaletteSection()
            TypographySection()
            IconSection()
            MascotSection()
            ButtonSection()
        }
    }
}

@Composable
private fun Header() {
    Column {
        Text(
            text = "Money Tracker",
            color = AppColors.DarkNavy,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Pemeriksaan fondasi Tahap 1 (layar sementara)",
            color = AppColors.DarkNavy.copy(alpha = 0.6f),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Meniru dekorasi kartu saldo Flutter: gradient Slate Blue -> Dark Navy. */
@Composable
private fun GradientCardSample() {
    val shape = RoundedCornerShape(AppRadius.Hero)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = AppColors.DarkNavy.copy(alpha = 0.25f),
                spotColor = AppColors.DarkNavy.copy(alpha = 0.25f),
            )
            .clip(shape)
            .background(Brush.linearGradient(listOf(AppColors.SlateBlue, AppColors.DarkNavy)))
            .padding(24.dp),
    ) {
        Text(
            text = "Contoh kartu gradient",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Slate Blue → Dark Navy",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(icon = Icons.Rounded.ArrowUpward, color = AppColors.Income)
            Spacer(Modifier.width(6.dp))
            Text("Pemasukan", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            Spacer(Modifier.width(20.dp))
            StatusDot(icon = Icons.Rounded.ArrowDownward, color = AppColors.Expense)
            Spacer(Modifier.width(6.dp))
            Text("Pengeluaran", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun StatusDot(icon: ImageVector, color: Color) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.25f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
    }
}

private data class Swatch(val name: String, val color: Color)

@Composable
private fun PaletteSection() {
    val swatches = listOf(
        Swatch("Dark Navy", AppColors.DarkNavy),
        Swatch("Slate Blue", AppColors.SlateBlue),
        Swatch("Greyish Blue", AppColors.GreyishBlue),
        Swatch("Off White", AppColors.OffWhite),
        Swatch("Card White", AppColors.CardWhite),
        Swatch("Income", AppColors.Income),
        Swatch("Expense", AppColors.Expense),
        Swatch("Chart Income", AppColors.ChartIncomeSoftGreen),
        Swatch("Chart Expense", AppColors.ChartExpenseSoftCoral),
    )
    SectionCard(title = "Palet warna") {
        swatches.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { swatch -> SwatchTile(swatch, Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SwatchTile(swatch: Swatch, modifier: Modifier = Modifier) {
    // Label heksadesimal DIHITUNG dari nilai warnanya sendiri, sehingga yang
    // tampil di layar pasti sama dengan nilai yang benar-benar dipakai kode.
    val hex = "#%06X".format(swatch.color.toArgb() and 0xFFFFFF)
    val textColor = if (swatch.color.luminance() > 0.5f) AppColors.DarkNavy else Color.White
    Column(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(AppRadius.Field))
            .background(swatch.color)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.4f), RoundedCornerShape(AppRadius.Field))
            .padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(swatch.name, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(hex, color = textColor, fontSize = 11.sp)
    }
}

@Composable
private fun TypographySection() {
    SectionCard(title = "Font Roboto") {
        Text("Regular 400 — Riwayat Transaksi", fontWeight = FontWeight.Normal, color = AppColors.DarkNavy)
        Text("Medium 500 — Riwayat Transaksi", fontWeight = FontWeight.Medium, color = AppColors.DarkNavy)
        Text("SemiBold 600 — Riwayat Transaksi", fontWeight = FontWeight.SemiBold, color = AppColors.DarkNavy)
        Text("Bold 700 — Riwayat Transaksi", fontWeight = FontWeight.Bold, color = AppColors.DarkNavy)
    }
}

@Composable
private fun IconSection() {
    SectionCard(title = "Ikon (material-icons-extended)") {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = "Dompet", tint = AppColors.SlateBlue)
            Icon(Icons.Outlined.DocumentScanner, contentDescription = "Scan struk", tint = AppColors.SlateBlue)
            Icon(Icons.Outlined.Person, contentDescription = "Profil", tint = AppColors.DarkNavy)
            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Pemasukan", tint = AppColors.Income)
            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Pengeluaran", tint = AppColors.Expense)
        }
    }
}

@Composable
private fun MascotSection() {
    SectionCard(title = "Aset maskot (drawable-nodpi)") {
        Image(
            painter = painterResource(R.drawable.cat_counting_money),
            contentDescription = "Ilustrasi kucing sedang menghitung uang",
            modifier = Modifier
                .size(140.dp)
                .align(Alignment.CenterHorizontally),
        )
        Text(
            text = "Latar gambar transparan, menyatu dengan Off White.",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = AppColors.DarkNavy.copy(alpha = 0.6f),
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun ButtonSection() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(AppRadius.Button),
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.SlateBlue,
                contentColor = Color.White,
            ),
        ) {
            Text("Tombol utama", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(AppRadius.Button),
        ) {
            Text("Tombol sekunder", color = AppColors.DarkNavy, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Kartu putih bersudut 20dp dengan border tipis, seperti kartu Flutter. */
@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Card))
            .background(AppColors.CardWhite)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.3f), RoundedCornerShape(AppRadius.Card))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            color = AppColors.DarkNavy,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFDDE6ED)
@Composable
private fun ThemeCheckScreenPreview() {
    MoneyTrackerTheme {
        ThemeCheckScreen()
    }
}
