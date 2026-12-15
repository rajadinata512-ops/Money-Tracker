package com.example.moneytracker.ui.home

import androidx.compose.ui.draw.clipToBounds
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.pager.PagerState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.moneytracker.domain.IncomeUsage
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.utils.RupiahFormatter
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.floor

/* Implementasi Tahap 10 yang mempertahankan komponen/canvas Tahap 6.2.
 * Satu-satunya perubahan animasi: pertumbuhan hanya ketika halaman aktif.
 * WORM indicator sama secara fungsi dengan Tahap 6.2 (tanpa efek tambahan).
 */
private val DONUT_MAX_SIZE = 130.dp
private const val RING_RATIO = 26f / 130f
private const val HOLE_RATIO = 38f / 130f
private val SECTION_GAP = 3.dp
private val STACK_BELOW_WIDTH = 280.dp
private const val REVEAL_MS = 700
private const val CHANGE_MS = 450
private val INCOME_USAGE_COLORS = listOf(AppColors.ChartExpenseSoftCoral, AppColors.ChartIncomeSoftGreen)
/** Diameter khusus ring penggunaan; donut kategori tetap menggunakan DONUT_MAX_SIZE. */
private val INCOME_DONUT_SIZE = 166.dp
private val CATEGORY_COLORS = listOf(
    AppColors.ChartExpenseSoftCoral,
    AppColors.SlateBlue,
    AppColors.DarkNavy.copy(alpha = 0.55f),
    AppColors.GreyishBlue,
)

private val WORM_DOT_SIZE = 8.dp
private val WORM_DOT_SPACING = 20.dp
private val WORM_TOUCH_SIZE = 48.dp
private val WORM_ACTIVE_COLOR = AppColors.SlateBlue
private val WORM_INACTIVE_COLOR = AppColors.GreyishBlue.copy(alpha = 0.4f)
private const val WORM_STRETCH_SPLIT = 0.5f
private val WORM_EASING = FastOutSlowInEasing
private val PAGE_TITLES = listOf("Penggunaan Pemasukan", "Pengeluaran per Kategori")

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
    val incomeUsage = remember(summary) { IncomeUsage.from(summary) }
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
        Text("Ringkasan Keuangan", color = AppColors.DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (incomeUsage.ring.isApproximate || categories.isApproximate) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Total melampaui batas perhitungan; nominal dan persen di bawah adalah perkiraan.",
                color = AppColors.Expense, fontSize = 11.sp,
            )
        }
        if (summary.balance < 0L) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Defisit: ${RupiahFormatter.format(summary.balance)}",
                modifier = Modifier.fillMaxWidth()
                    .background(AppColors.Expense.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                color = AppColors.Expense,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(12.dp))
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().clipToBounds(),
        ) { page ->
            val isCurrent = pagerState.currentPage == page
            when (page) {
                0 -> IncomeUsagePage(
                    usage = incomeUsage,
                    animationsEnabled = animationsEnabled, isCurrentPage = isCurrent,
                )
                else -> DonutPage(
                    title = PAGE_TITLES[1], data = categories, colors = CATEGORY_COLORS,
                    emptyMessage = "Belum ada data pengeluaran untuk ditampilkan.",
                    animationsEnabled = animationsEnabled, isCurrentPage = isCurrent,
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        WormPageIndicator(
            pagerState = pagerState,
            onSelect = { index ->
                scope.launch {
                    if (animationsEnabled) pagerState.animateScrollToPage(index) else pagerState.scrollToPage(index)
                }
            },
        )
    }
}
@Composable
private fun IncomeUsagePage(
    usage: IncomeUsage,
    animationsEnabled: Boolean,
    isCurrentPage: Boolean,
) {
    // Ring tetap menunjukkan PENGGUNAAN pemasukan, bukan membandingkan dua
    // nominal menjadi dua bagian 51%/49%. Posisi dikembalikan seperti UI lama:
    // donut di kiri, dua metrik di kanan, tanpa mengulang kedua nominal di atas.
    val actualRatio = usage.expensePercentLabel
    val description = "Penggunaan pemasukan: " +
        "pemasukan ${RupiahFormatter.format(usage.income)}, " +
        "pengeluaran ${RupiahFormatter.format(usage.expense)}, " +
        "${actualRatio ?: "persentase tidak tersedia"} terpakai, " +
        "saldo ${RupiahFormatter.format(usage.balance)}"
    // Tetap dimiliki PAGE, bukan donat: rotasi maupun pergantian susunan
    // horizontal/vertikal tidak sengaja mengulang reveal Tahap 6.2.
    var revealed by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Di HP normal, tampilkan ring kiri + legenda kanan seperti referensi.
        // Di layar sangat kecil/ukuran font besar, susun vertikal agar tidak terpotong.
        val sideBySide = maxWidth >= 250.dp
        val ringSize = minOf(
            INCOME_DONUT_SIZE,
            120.dp,
            maxWidth * if (sideBySide) 0.43f else 0.55f,
        )
        if (sideBySide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IncomeUsageDonut(
                    usage = usage,
                    size = ringSize,
                    description = description,
                    animationsEnabled = animationsEnabled,
                    isCurrentPage = isCurrentPage,
                    revealed = revealed,
                    onRevealed = { revealed = true },
                )
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    IncomeExpenseAmount("Pemasukan", usage.income, AppColors.Income)
                    IncomeExpenseAmount("Pengeluaran", usage.expense, AppColors.Expense)
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                IncomeUsageDonut(
                    usage = usage,
                    size = ringSize,
                    description = description,
                    animationsEnabled = animationsEnabled,
                    isCurrentPage = isCurrentPage,
                    revealed = revealed,
                    onRevealed = { revealed = true },
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IncomeExpenseAmount("Pemasukan", usage.income, AppColors.Income, Modifier.weight(1f))
                    IncomeExpenseAmount("Pengeluaran", usage.expense, AppColors.Expense, Modifier.weight(1f))
                }
            }
        }
    }
    // Pada kondisi overbudget, total saldo utama tetap negatif. Label kecil
    // menjaga angka defisit eksplisit tanpa mengubah ring yang dibatasi 100%.

}

@Composable
private fun IncomeUsageDonut(
    usage: IncomeUsage,
    size: Dp,
    description: String,
    animationsEnabled: Boolean,
    isCurrentPage: Boolean,
    revealed: Boolean,
    onRevealed: () -> Unit,
) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (usage.ring.isEmpty) {
            Text(
                "Belum ada transaksi.",
                color = AppColors.DarkNavy.copy(alpha = 0.82f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            AnimatedDonut(
                slices = usage.ring.slices,
                colors = INCOME_USAGE_COLORS,
                size = size,
                animationsEnabled = animationsEnabled,
                description = description,
                revealed = revealed,
                isCurrentPage = isCurrentPage,
                onRevealed = onRevealed,
            )
            val percent = usage.expensePercentLabel
            val centerText = when {
                usage.income == 0L || percent == null -> "—"
                percent.length > 8 && usage.balance < 0L -> ">100%"
                else -> percent
            }
            Column(
                modifier = Modifier.fillMaxWidth(0.68f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    centerText,
                    color = if (usage.balance < 0L) AppColors.Expense else AppColors.DarkNavy,
                    fontSize = if (centerText.length > 6) 14.sp else 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    if (usage.income == 0L) "tanpa pemasukan" else "terpakai",
                    color = AppColors.DarkNavy.copy(alpha = 0.82f),
                    fontSize = 9.sp,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Dua angka ringkas di sisi kanan donut, bukan di atas kartu. */
@Composable
private fun IncomeExpenseAmount(
    label: String,
    amount: Long,
    indicatorColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(indicatorColor, CircleShape))
            Spacer(Modifier.width(7.dp))
            Text(
                label,
                color = AppColors.DarkNavy.copy(alpha = 0.82f),
                fontSize = 12.sp,
                softWrap = true,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            RupiahFormatter.format(amount),
            color = AppColors.DarkNavy,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            softWrap = true,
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
) {
    Column(Modifier.fillMaxWidth().clipToBounds()) {
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            color = AppColors.DarkNavy.copy(alpha = 0.82f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            softWrap = true,
        )
        Spacer(Modifier.height(8.dp))
        if (data.isEmpty) {
            Box(Modifier.fillMaxWidth().heightIn(min = DONUT_MAX_SIZE), contentAlignment = Alignment.Center) {
                // Koreksi kontras Tahap 9 tetap 0.82f.
                Text(emptyMessage, color = AppColors.DarkNavy.copy(alpha = 0.82f), textAlign = TextAlign.Center)
            }
            return@Column
        }
        val description = data.slices.joinToString { "${it.label} ${spokenPercent(it)}" }
        var revealed by rememberSaveable { mutableStateOf(false) }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < STACK_BELOW_WIDTH
            val donutSize = if (stacked) {
                minOf(180.dp, maxWidth * 0.68f)
            } else {
                minOf(180.dp, maxWidth * 0.48f, maxWidth - 152.dp)
            }
            if (stacked) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedDonut(data.slices, colors, donutSize, animationsEnabled, description, revealed, isCurrentPage) { revealed = true }
                    Spacer(Modifier.height(16.dp))
                    Legend(data.slices, colors, Modifier.fillMaxWidth())
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedDonut(data.slices, colors, donutSize, animationsEnabled, description, revealed, isCurrentPage) { revealed = true }
                    Spacer(Modifier.width(12.dp))
                    Legend(data.slices, colors, Modifier.weight(1f))
                }
            }
        }
    }
}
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
    val colorByLabel = remember { HashMap<String, Color>() }
    slices.forEachIndexed { i, slice -> colorByLabel[slice.label] = colors[i % colors.size] }
    val values = remember {
        mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>().apply {
            targets.forEach { (label, fraction) -> put(label, Animatable(fraction)) }
        }
    }
    val order = remember { mutableStateListOf<String>().apply { addAll(targets.keys) } }
    val reveal = remember { Animatable(if (revealed || !animationsEnabled) 1f else 0f) }
    // Halaman tetangga disiapkan dulu oleh Pager; animasi HARUS menunggu aktivasi.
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
    Canvas(modifier = Modifier.size(size).semantics { contentDescription = "Grafik donat: $description" }) {
        val entries = order.mapNotNull { label -> values[label]?.let { label to it.value } }
            .filter { it.second > 0.0001f }
        val total = entries.sumOf { it.second.toDouble() }.toFloat()
        if (total <= 0f) return@Canvas
        val strokeWidth = this.size.minDimension * RING_RATIO
        val radius = this.size.minDimension * HOLE_RATIO + strokeWidth / 2f
        val gapDegrees = if (entries.size > 1) Math.toDegrees((SECTION_GAP.toPx() / radius).toDouble()).toFloat() else 0f
        val topLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)
        val fullCircle = 360f * reveal.value
        var start = 0f
        entries.forEach { (label, value) ->
            val sweep = value / total * fullCircle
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

@Composable
private fun LegendRow(slice: ChartSlice, color: Color) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "${slice.label}: ${RupiahFormatter.format(slice.amount)}, ${spokenPercent(slice)}"
        },
    ) {
        Box(Modifier.padding(top = 4.dp).size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Column {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    slice.label, color = AppColors.DarkNavy, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(slice.percentLabel, color = AppColors.DarkNavy.copy(alpha = 0.65f), fontSize = 12.sp)
            }
            Text(RupiahFormatter.format(slice.amount), color = AppColors.DarkNavy.copy(alpha = 0.55f), fontSize = 12.sp)
        }
    }
}

/** Worm Page Indicator Tahap 6.2: bentuk dan perhitungan tetap identik. */
@Composable
private fun WormPageIndicator(pagerState: PagerState, onSelect: (Int) -> Unit) {
    val pageCount = PAGE_TITLES.size
    val interactions = remember { List(pageCount) { MutableInteractionSource() } }
    val focused = remember { mutableStateListOf<Boolean>().apply { repeat(pageCount) { add(false) } } }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.drawBehind {
                val radius = WORM_DOT_SIZE.toPx() / 2f
                val spacing = WORM_DOT_SPACING.toPx()
                val centerY = size.height / 2f
                fun dotX(i: Int) = size.width / 2f + (i - (pageCount - 1) / 2f) * spacing
                for (i in 0 until pageCount) {
                    drawCircle(WORM_INACTIVE_COLOR, radius, Offset(dotX(i), centerY))
                }
                val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (pageCount - 1).toFloat())
                val from = floor(position).toInt().coerceAtMost((pageCount - 2).coerceAtLeast(0))
                val to = (from + 1).coerceAtMost(pageCount - 1)
                val progress = position - from
                val head = lerp(dotX(from), dotX(to), WORM_EASING.transform((progress / WORM_STRETCH_SPLIT).coerceIn(0f, 1f)))
                val tail = lerp(
                    dotX(from),
                    dotX(to),
                    WORM_EASING.transform(((progress - (1f - WORM_STRETCH_SPLIT)) / WORM_STRETCH_SPLIT).coerceIn(0f, 1f)),
                )
                val left = minOf(head, tail) - radius
                val right = maxOf(head, tail) + radius
                drawRoundRect(
                    color = WORM_ACTIVE_COLOR,
                    topLeft = Offset(left, centerY - radius),
                    size = Size(right - left, radius * 2f),
                    cornerRadius = CornerRadius(radius, radius),
                )
            },
        ) {
            PAGE_TITLES.forEachIndexed { index, title ->
                val active = pagerState.currentPage == index
                Box(
                    Modifier.size(WORM_TOUCH_SIZE)
                        // Klik 48dp tetap aktif, tanpa ripple abu yang menutupi bentuk worm.
                        .onFocusChanged { focused[index] = it.isFocused }
                        .clickable(
                            interactionSource = interactions[index],
                            indication = null,
                            onClickLabel = "Buka halaman $title",
                        ) { onSelect(index) }
                        .drawBehind {
                            // Petunjuk keyboard/DPAD hanya ketika fokus; bukan overlay saat scroll.
                            if (focused[index]) {
                                drawCircle(
                                    color = AppColors.SlateBlue,
                                    radius = WORM_DOT_SIZE.toPx() + 3.dp.toPx(),
                                    style = Stroke(width = 1.dp.toPx()),
                                )
                            }
                        }
                        .semantics {
                            role = Role.Tab
                            selected = active
                            contentDescription = "Halaman ${index + 1} dari $pageCount: $title"
                        },
                )
            }
        }
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction
private fun spokenPercent(slice: ChartSlice): String =
    if (slice.isTiny) "kurang dari 1 persen" else "${slice.percent} persen"

@Composable
private fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}
