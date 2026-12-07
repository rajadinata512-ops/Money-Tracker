package com.example.moneytracker.ui.home

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.domain.ChartData
import com.example.moneytracker.domain.ChartSlice
import com.example.moneytracker.domain.FinancialChart
import com.example.moneytracker.domain.FinancialSummary
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.utils.RupiahFormatter
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** Ukuran donut maksimum (asal Flutter: `SizedBox(130, 130)`). */
private val DONUT_MAX_SIZE = 130.dp

/**
 * Proporsi cincin terhadap ukuran donut, dari Flutter: ukuran 130, tebal
 * cincin `radius: 26`, lubang `centerSpaceRadius: 38`. Ikut mengecil jika
 * donut mengecil di layar sempit.
 */
private const val RING_RATIO = 26f / 130f
private const val HOLE_RATIO = 38f / 130f

/** Jarak antar-potongan (Flutter `sectionsSpace: 3`). */
private val SECTION_GAP = 3.dp

/** Di bawah lebar ini legend dipindah ke bawah donut (mis. HP 320dp / huruf besar). */
private val STACK_BELOW_WIDTH = 280.dp

/**
 * Transisi saat digeser: halaman yang sedang keluar/masuk mengecil ke 90% dan
 * memudar ke 35%, lalu kembali 100% saat pas di tengah.
 */
private const val PAGE_MIN_SCALE = 0.9f
private const val PAGE_MIN_ALPHA = 0.35f

/** Titik penanda halaman: aktif 8dp gelap, tidak aktif 6dp pudar (keduanya bulat). */
private val DOT_ACTIVE = 8.dp
private val DOT_INACTIVE = 6.dp

/** Animasi: muncul pertama 700ms, perubahan nominal 450ms. */
private const val REVEAL_MS = 700
private const val CHANGE_MS = 450

/** Warna halaman 1 (prompt proyek: Chart Income #7D9D9C, Chart Expense #E08E86). */
private val INCOME_EXPENSE_COLORS = listOf(AppColors.ChartIncomeSoftGreen, AppColors.ChartExpenseSoftCoral)

/**
 * Warna halaman 2, disalin dari `_paletteFor` Flutter: hanya warna palet
 * aplikasi, supaya kedua halaman senada. Maks. 4 (3 kategori + Lainnya).
 */
private val CATEGORY_COLORS = listOf(
    AppColors.ChartExpenseSoftCoral,
    AppColors.SlateBlue,
    AppColors.DarkNavy.copy(alpha = 0.55f),
    AppColors.GreyishBlue,
)

private val PAGE_TITLES = listOf("Pemasukan vs Pengeluaran", "Pengeluaran per Kategori")

/**
 * Kartu "Ringkasan Keuangan" (Tahap 6) — padanan `SummaryChart` Flutter:
 * dua halaman yang bisa digeser (`HorizontalPager`) + titik penanda halaman.
 * - Halaman 1: donut Pemasukan vs Pengeluaran (nominal, persen, legend).
 * - Halaman 2: donut pengeluaran per kategori (3 terbesar + "Lainnya").
 *
 * Donut digambar dengan Compose Canvas (tanpa library grafik) dan
 * dianimasikan dengan `Animatable` bawaan Compose. Semua angka dari
 * [FinancialChart] (diuji di `FinancialChartTest`).
 *
 * Isolasi sesi: seluruh isi kartu di-key dengan [owner]. Keluar / berganti
 * sesi = halaman pager, animasi, dan semua `remember` dimulai ulang. Putar
 * layar pada sesi yang sama = halaman pager tetap (disimpan), animasi muncul
 * tidak diulang. Account linking (SessionKey sama) tidak mereset apa pun.
 * Kartu ini hanya dipasang dari state `Ready` (dashboard), jadi saat Loading /
 * Error tidak ada angka nol yang ditampilkan seolah data final.
 *
 * @param owner sesi pemilik data (`TransactionListState.Ready.owner`).
 * @param summary ringkasan yang SAMA dengan kartu saldo (satu state Ready).
 * @param transactions transaksi valid milik sesi itu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SummaryChartCard(
    owner: SessionKey,
    summary: FinancialSummary,
    transactions: List<TransactionModel>,
    modifier: Modifier = Modifier,
) {
    key(owner) { ChartCardContent(summary, transactions, modifier) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChartCardContent(summary: FinancialSummary, transactions: List<TransactionModel>, modifier: Modifier) {
    // data class: snapshot baru dengan nominal sama -> objek SETARA -> tidak ada animasi ulang.
    val incomeExpense = remember(summary) { FinancialChart.incomeVsExpense(summary) }
    val categories = remember(transactions) { FinancialChart.expenseByCategory(transactions) }
    val pagerState = rememberPagerState(pageCount = { PAGE_TITLES.size })
    val scope = rememberCoroutineScope()
    val animationsEnabled = rememberAnimationsEnabled()
    val shape = RoundedCornerShape(AppRadius.Card)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardWhite)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.3f), shape)
            .padding(20.dp),
    ) {
        Text(
            "Ringkasan Keuangan",
            color = AppColors.DarkNavy,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (incomeExpense.isApproximate || categories.isApproximate) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Total melampaui batas perhitungan; nominal dan persen di bawah adalah perkiraan.",
                color = AppColors.Expense,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(16.dp))
        // Tanpa tinggi tetap (Tahap 6 v1: 230dp): tinggi mengikuti isi, jadi
        // tetap muat saat ukuran huruf HP diperbesar / legend turun ke bawah.
        // Halaman tetangga sudah disiapkan (beyondViewportPageCount = 1) supaya
        // animasinya tidak mulai di tengah geseran. Tidak ada scroll vertikal
        // di dalam kartu, jadi scroll dashboard & tarik-untuk-refresh tidak terganggu.
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            // Jarak halaman ini dari posisi tengah: 0 = pas di tengah, 1 = satu halaman penuh.
            // Dibaca di graphicsLayer (tahap gambar), jadi menggeser tidak memicu recomposition.
            val pageModifier = Modifier.graphicsLayer {
                if (!animationsEnabled) return@graphicsLayer
                val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .absoluteValue
                    .coerceIn(0f, 1f)
                val scale = lerp(PAGE_MIN_SCALE, 1f, 1f - offset)
                scaleX = scale
                scaleY = scale
                alpha = lerp(PAGE_MIN_ALPHA, 1f, 1f - offset)
            }
            val isCurrent = pagerState.currentPage == page
            when (page) {
                0 -> DonutPage(
                    title = PAGE_TITLES[0],
                    data = incomeExpense,
                    colors = INCOME_EXPENSE_COLORS,
                    emptyMessage = "Belum ada data transaksi untuk ditampilkan.",
                    animationsEnabled = animationsEnabled,
                    isCurrentPage = isCurrent,
                    modifier = pageModifier,
                )
                else -> DonutPage(
                    title = PAGE_TITLES[1],
                    data = categories,
                    colors = CATEGORY_COLORS,
                    emptyMessage = "Belum ada data pengeluaran untuk ditampilkan.",
                    animationsEnabled = animationsEnabled,
                    isCurrentPage = isCurrent,
                    modifier = pageModifier,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        PageIndicator(
            currentPage = pagerState.currentPage,
            onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
        )
    }
}

@Composable
private fun DonutPage(
    title: String,
    data: ChartData,
    colors: List<Color>,
    emptyMessage: String,
    animationsEnabled: Boolean,
    isCurrentPage: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Text(title, color = AppColors.DarkNavy.copy(alpha = 0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        if (data.isEmpty) {
            // Total nol / belum ada data (padanan `_EmptyChartPlaceholder`).
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = DONUT_MAX_SIZE),
                contentAlignment = Alignment.Center,
            ) {
                Text(emptyMessage, color = AppColors.DarkNavy.copy(alpha = 0.45f), textAlign = TextAlign.Center)
            }
            return@Column
        }
        val description = data.slices.joinToString { "${it.label} ${spokenPercent(it)}" }
        // Disimpan di tingkat halaman (bukan di donut) supaya pindah susunan
        // samping <-> bawah (putar layar) tidak mengulang animasi muncul.
        var revealed by rememberSaveable { mutableStateOf(false) }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < STACK_BELOW_WIDTH
            // Donut adaptif: maks. 130dp, dan paling banyak 42% lebar jika legend di sampingnya.
            val donutSize = if (stacked) minOf(DONUT_MAX_SIZE, maxWidth) else minOf(DONUT_MAX_SIZE, maxWidth * 0.42f)
            if (stacked) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedDonut(data.slices, colors, donutSize, animationsEnabled, description, revealed, isCurrentPage) { revealed = true }
                    Spacer(Modifier.height(16.dp))
                    Legend(data.slices, colors, Modifier.fillMaxWidth())
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedDonut(data.slices, colors, donutSize, animationsEnabled, description, revealed, isCurrentPage) { revealed = true }
                    Spacer(Modifier.width(20.dp))
                    Legend(data.slices, colors, Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Donut beranimasi (Canvas + `Animatable`).
 *
 * - Muncul pertama: cincin "tumbuh" 0° -> 360° ([REVEAL_MS]) saat halamannya
 *   pertama kali dibuka. Tanda sudah muncul disimpan (`rememberSaveable`),
 *   jadi putar layar / geser bolak-balik tidak mengulangnya.
 * - Perubahan nominal: tiap potongan bergerak halus ke proporsi barunya
 *   ([CHANGE_MS]). Kunci animasi = peta label -> proporsi; snapshot dengan
 *   nominal sama menghasilkan peta yang SAMA, jadi tidak ada animasi ulang
 *   (mis. hanya metadata Firestore yang berubah, atau recomposition biasa).
 * - Jumlah kategori berubah: kategori baru tumbuh dari 0, kategori yang
 *   hilang mengecil ke 0 lalu dibuang. Selama transisi semua nilai
 *   dinormalkan, jadi cincin selalu utuh 360°.
 * - Animasi sistem dimatikan (Opsi pengembang / aksesibilitas) -> nilai
 *   langsung dipasang tanpa animasi.
 * Mulai dari arah jam 3 lalu searah jarum jam (bawaan fl_chart).
 */
@Composable
private fun AnimatedDonut(
    slices: List<ChartSlice>,
    colors: List<Color>,
    size: Dp,
    animationsEnabled: Boolean,
    description: String,
    revealed: Boolean,
    isCurrentPage: Boolean,
    onRevealed: () -> Unit,
) {
    val targets = remember(slices) { slices.map { it.label }.zip(FinancialChart.fractions(slices)).toMap() }
    // Warna diingat per label supaya potongan yang sedang menghilang tetap berwarna sama.
    val colorByLabel = remember { HashMap<String, Color>() }
    slices.forEachIndexed { i, slice -> colorByLabel[slice.label] = colors[i % colors.size] }

    val values = remember {
        mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>().apply {
            targets.forEach { (label, fraction) -> put(label, Animatable(fraction)) }
        }
    }
    val order = remember { mutableStateListOf<String>().apply { addAll(targets.keys) } }

    val reveal = remember { Animatable(if (revealed || !animationsEnabled) 1f else 0f) }
    // Halaman 2 sudah disiapkan sebelum terlihat; donutnya baru "tumbuh" saat
    // halaman itu pertama kali dibuka (lewat tengah geseran), bukan di luar layar.
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) return@LaunchedEffect
        if (reveal.value < 1f) reveal.animateTo(1f, tween(REVEAL_MS))
        onRevealed()
    }

    LaunchedEffect(targets) {
        targets.keys.forEach { label -> if (label !in values) values[label] = Animatable(0f) }
        val leaving = order.filter { it !in targets }
        order.clear()
        order.addAll(targets.keys + leaving)
        coroutineScope {
            values.toList().forEach { (label, animatable) ->
                launch {
                    val target = targets[label] ?: 0f
                    if (animationsEnabled) animatable.animateTo(target, tween(CHANGE_MS)) else animatable.snapTo(target)
                }
            }
        }
        values.keys.filter { it !in targets }.forEach { values.remove(it) }
        order.retainAll(targets.keys)
    }

    Canvas(
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = "Grafik donat: $description" },
    ) {
        val entries = order.mapNotNull { label -> values[label]?.let { label to it.value } }
            .filter { it.second > 0.0001f }
        val total = entries.sumOf { it.second.toDouble() }.toFloat()
        if (total <= 0f) return@Canvas

        val strokeWidth = this.size.minDimension * RING_RATIO
        // Garis cincin berada di tengah ketebalannya: lubang + setengah tebal.
        val radius = this.size.minDimension * HOLE_RATIO + strokeWidth / 2f
        val gapDegrees = if (entries.size > 1) Math.toDegrees((SECTION_GAP.toPx() / radius).toDouble()).toFloat() else 0f
        val topLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)
        val fullCircle = 360f * reveal.value
        var start = 0f
        entries.forEach { (label, value) ->
            val sweep = value / total * fullCircle
            // Potongan sangat kecil tetap terlihat tipis (min. 1°); celah tidak memakan habis.
            val drawn = (sweep - gapDegrees).coerceAtLeast(minOf(sweep, 1f))
            if (drawn > 0f) {
                drawArc(
                    color = colorByLabel[label] ?: AppColors.GreyishBlue,
                    startAngle = start + (sweep - drawn) / 2f,
                    sweepAngle = drawn,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth),
                )
            }
            start += sweep
        }
    }
}

@Composable
private fun Legend(slices: List<ChartSlice>, colors: List<Color>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        slices.forEachIndexed { index, slice -> LegendRow(slice, colors[index % colors.size]) }
    }
}

/**
 * Satu baris legend (padanan `_LegendRow` Flutter). Nama kategori boleh 2
 * baris lalu "…"; nama lengkap, nominal, dan persen dibacakan TalkBack
 * sebagai satu kesatuan. Nominal tidak dipotong (boleh turun baris).
 */
@Composable
private fun LegendRow(slice: ChartSlice, color: Color) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "${slice.label}: ${RupiahFormatter.format(slice.amount)}, ${spokenPercent(slice)}"
        },
    ) {
        Box(
            Modifier
                .padding(top = 4.dp)
                .size(10.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    slice.label,
                    color = AppColors.DarkNavy,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(slice.percentLabel, color = AppColors.DarkNavy.copy(alpha = 0.65f), fontSize = 12.sp)
            }
            Text(
                RupiahFormatter.format(slice.amount),
                color = AppColors.DarkNavy.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
        }
    }
}

/**
 * Titik penanda halaman. Semua penanda berbentuk titik bulat (permintaan
 * Balqis, 7 Des 2026 — bukan garis melebar seperti `_PageDotIndicator`
 * Flutter): aktif 8dp SlateBlue, tidak aktif 6dp abu pudar, berubah halus.
 * Titik tetap kecil secara visual, tetapi area sentuhnya 32dp × 48dp per
 * titik (tidak bertumpuk), dan TalkBack membacakan halaman mana yang aktif.
 */
@Composable
private fun PageIndicator(currentPage: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        PAGE_TITLES.forEachIndexed { index, title ->
            val active = index == currentPage
            val dotSize by animateDpAsState(if (active) DOT_ACTIVE else DOT_INACTIVE, label = "ukuranTitik")
            val dotColor by animateColorAsState(
                if (active) AppColors.SlateBlue else AppColors.GreyishBlue.copy(alpha = 0.4f),
                label = "warnaTitik",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 32.dp, height = 48.dp)
                    .clickable(onClickLabel = "Buka halaman $title") { onSelect(index) }
                    .semantics {
                        role = Role.Tab
                        selected = active
                        contentDescription = "Halaman ${index + 1} dari ${PAGE_TITLES.size}: $title"
                    },
            ) {
                Box(
                    Modifier
                        .size(dotSize)
                        .background(dotColor, CircleShape),
                )
            }
        }
    }
}

/** Nilai di antara [start] dan [stop]: fraction 0 -> start, 1 -> stop. */
private fun lerp(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

/** "37 persen"; porsi < 0,5% dibacakan "kurang dari 1 persen" (hasil pembulatan). */
private fun spokenPercent(slice: ChartSlice): String =
    if (slice.isTiny) "kurang dari 1 persen" else "${slice.percent} persen"

/**
 * `false` jika animasi dimatikan di HP (Opsi pengembang "Skala durasi animator"
 * = 0, yang juga dipakai setelan aksesibilitas "Hapus animasi").
 */
@Composable
private fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}
