package com.example.moneytracker.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.domain.HistoryCalendarGrid
import com.example.moneytracker.domain.HistoryPeriodPickerLogic
import com.example.moneytracker.domain.HistoryPeriod
import com.example.moneytracker.domain.HistoryPeriodLogic
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dua mode utama: seluruh transaksi tidak dibatasi state filter sebelumnya. */
@Composable
internal fun HistoryModeBar(
    period: HistoryPeriod,
    onAll: () -> Unit,
    onChoosePeriod: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadius.Button)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onAll,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (period == HistoryPeriod.All) AppColors.SlateBlue else AppColors.CardWhite,
                contentColor = if (period == HistoryPeriod.All) AppColors.White else AppColors.DarkNavy,
            ),
        ) { Text("Semua Transaksi", fontSize = 12.sp, textAlign = TextAlign.Center) }
        Button(
            onClick = onChoosePeriod,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (period != HistoryPeriod.All) AppColors.SlateBlue else AppColors.CardWhite,
                contentColor = if (period != HistoryPeriod.All) AppColors.White else AppColors.DarkNavy,
            ),
        ) {
            Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(4.dp))
            Text("Pilih Periode", fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun HistoryActivePeriodBar(
    period: HistoryPeriod,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (period == HistoryPeriod.All) return
    val isMonth = period is HistoryPeriod.Month
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isMonth) {
                val month = (period as HistoryPeriod.Month).value
                IconButton(onClick = onPrevMonth, enabled = month > YearMonth.of(1, 1)) {
                    Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya", tint = AppColors.SlateBlue)
                }
            }
            Text(
                HistoryPeriodLogic.label(period),
                modifier = Modifier.weight(1f),
                color = AppColors.DarkNavy,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = if (isMonth) TextAlign.Center else TextAlign.Start,
            )
            if (isMonth) {
                val month = (period as HistoryPeriod.Month).value
                IconButton(onClick = onNextMonth, enabled = month < YearMonth.of(9999, 12)) {
                    Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Bulan berikutnya", tint = AppColors.SlateBlue)
                }
            }
        }
        TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Hapus filter · Tampilkan semua transaksi", color = AppColors.SlateBlue)
        }
    }
}

@Composable
internal fun EmptyHistoryPeriod(period: HistoryPeriod, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.DateRange, contentDescription = null, tint = AppColors.SlateBlue)
        Spacer(Modifier.height(8.dp))
        Text("Tidak ada transaksi pada ${HistoryPeriodLogic.label(period)}.", color = AppColors.DarkNavy,
            textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text("Pilih periode lain atau tampilkan seluruh transaksi.",
            color = AppColors.DarkNavy.copy(alpha = 0.75f), fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/**
 * Bottom sheet tunggal untuk empat mode HistoryPeriod.
 * Semuanya bersifat DRAFT: sentuhan tab, kalender, bulan, dan tahun tidak
 * mengubah transaksi hingga pengguna menekan Terapkan.
 * onDismissRequest mencakup swipe-down, back, serta ketuk di luar sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryPeriodPicker(
    initial: HistoryPeriod,
    latestMonth: YearMonth,
    availableYears: List<Int>,
    zoneId: ZoneId,
    onApply: (HistoryPeriod) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = remember(zoneId) { LocalDate.now(zoneId) }
    val seed = remember(initial, latestMonth, today) {
        HistoryPeriodPickerLogic.seed(initial, latestMonth, today)
    }
    var draftMode by rememberSaveable { mutableStateOf(seed.mode) }
    val mode = if (draftMode == HistoryPeriodPickerLogic.ALL) HistoryPeriodPickerLogic.ALL else HistoryPeriodPickerLogic.DATE
    var year by rememberSaveable { mutableStateOf(seed.yearMonth.year) }
    var month by rememberSaveable { mutableStateOf(seed.yearMonth.monthValue) }
    var day by rememberSaveable { mutableStateOf(seed.day) }
    var showCalendarMonthJump by rememberSaveable { mutableStateOf(false) }

    val currentMonth = YearMonth.from(today)
    val visibleYears = remember(availableYears, year, today.year) {
        HistoryPeriodPickerLogic.years(availableYears, today.year, year)
    }
    val displayed = YearMonth.of(year, month)
    val proposed = HistoryPeriodPickerLogic.proposed(mode, year, month, day)
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val reserveForControls = if (LocalDensity.current.fontScale > 1.4f) 300.dp else 240.dp
    val bodyHeight = minOf(screenHeight * 0.53f, screenHeight - reserveForControls)
        .coerceAtLeast(140.dp).coerceAtMost(510.dp)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun chooseMonth(value: YearMonth) {
        year = value.year
        month = value.monthValue
        day = HistoryPeriodPickerLogic.clampDay(value, day)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.CardWhite,
        contentColor = AppColors.DarkNavy,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = AppRadius.Card, topEnd = AppRadius.Card),
        dragHandle = { BottomSheetDefaults.DragHandle(color = AppColors.GreyishBlue) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Pilih Periode Transaksi",
                    modifier = Modifier.weight(1f),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.DarkNavy,
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup tanpa menerapkan", tint = AppColors.DarkNavy)
                }
            }

            PeriodModeSelector(
                selectedMode = mode,
                onChoose = { draftMode = it; showCalendarMonthJump = false },
            )

            when {
                mode == HistoryPeriodPickerLogic.ALL -> {
                    Text(
                        "Tampilkan seluruh riwayat transaksi tanpa batas tanggal.",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        color = AppColors.DarkNavy.copy(alpha = 0.78f),
                        fontSize = 13.sp,
                    )
                }
                showCalendarMonthJump -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Pilih bulan kalender", modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.SemiBold, color = AppColors.DarkNavy)
                        TextButton(onClick = { showCalendarMonthJump = false }) {
                            Text("Kembali", color = AppColors.SlateBlue)
                        }
                    }
                    MonthYearGroups(
                        years = visibleYears,
                        selectedMonth = displayed,
                        currentMonth = currentMonth,
                        maxHeight = bodyHeight,
                        onPick = {
                            chooseMonth(it)
                            showCalendarMonthJump = false
                        },
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(max = bodyHeight)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    chooseMonth(HistoryPeriodPickerLogic.shifted(displayed, -1))
                                },
                                enabled = displayed > YearMonth.of(1, 1),
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Bulan kalender sebelumnya", tint = AppColors.SlateBlue)
                            }
                            TextButton(
                                onClick = { showCalendarMonthJump = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text(
                                    DateTimeFormatter.ofPattern("MMMM uuuu", Locale.forLanguageTag("id-ID"))
                                        .format(displayed.atDay(1)),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Center,
                                    color = AppColors.DarkNavy,
                                )
                            }
                            IconButton(
                                onClick = {
                                    chooseMonth(HistoryPeriodPickerLogic.shifted(displayed, 1))
                                },
                                enabled = displayed < YearMonth.of(9999, 12),
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowRight,
                                    contentDescription = "Bulan kalender berikutnya", tint = AppColors.SlateBlue)
                            }
                        }
                        CalendarMonthGrid(displayed, day, today) { day = it }
                        Text(
                            "Ketuk nama bulan untuk memilih bulan dan tahun lain.",
                            color = AppColors.DarkNavy.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Text(
                text = HistoryPeriodLogic.label(proposed),
                color = AppColors.DarkNavy,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(AppRadius.Button),
                    border = BorderStroke(1.dp, AppColors.GreyishBlue.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.DarkNavy),
                ) { Text("Batal") }
                Button(
                    onClick = { onApply(proposed) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(AppRadius.Button),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.SlateBlue,
                        contentColor = AppColors.White,
                    ),
                ) { Text("Terapkan") }
            }
        }
    }
}

/** Tab sederhana tanpa border berlapis; 48 dp tetap bisa ditekan pada HP kecil. */
@Composable
private fun PeriodModeSelector(selectedMode: String, onChoose: (String) -> Unit) {
    val modes = listOf(
        HistoryPeriodPickerLogic.ALL to "Semua Transaksi",
        HistoryPeriodPickerLogic.DATE to "Tanggal",
    )
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Chip))
            .background(AppColors.OffWhite)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        modes.forEach { (value, label) ->
            Button(
                onClick = { onChoose(value) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(AppRadius.Chip),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedMode == value) AppColors.SlateBlue else AppColors.OffWhite,
                    contentColor = if (selectedMode == value) AppColors.White else AppColors.DarkNavy,
                ),
                contentPadding = PaddingValues(horizontal = 1.dp, vertical = 4.dp),
                elevation = null,
            ) {
                Text(label, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Referensi e-Statement: tiap tahun adalah satu item LazyColumn (stable key).
 * Setiap item berisi 12 bulan, 6x2 pada layar cukup lebar; 4 atau 3 kolom
 * saat ukuran layar/font tidak dapat memuat target sentuh sekitar 48 dp.
 */
@Composable
private fun MonthYearGroups(
    years: List<Int>,
    selectedMonth: YearMonth,
    currentMonth: YearMonth,
    maxHeight: androidx.compose.ui.unit.Dp,
    onPick: (YearMonth) -> Unit,
) {
    val firstIndex = remember(years, selectedMonth.year) {
        years.indexOf(selectedMonth.year).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = firstIndex)
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
    ) {
        items(years, key = { it }) { groupYear ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    groupYear.toString(),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.DarkNavy,
                )
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val fontScale = LocalDensity.current.fontScale
                    val columns = when {
                        maxWidth >= 320.dp && fontScale <= 1.25f -> 6
                        maxWidth >= 235.dp && fontScale <= 1.6f -> 4
                        else -> 3
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..12).chunked(columns).forEach { months ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                months.forEach { monthIndex ->
                                    val item = YearMonth.of(groupYear, monthIndex)
                                    ChoiceCell(
                                        text = HistoryPeriodPickerLogic.monthLabels[monthIndex - 1],
                                        selected = selectedMonth == item,
                                        isCurrent = currentMonth == item,
                                        description = "${HistoryPeriodPickerLogic.monthLabels[monthIndex - 1]} $groupYear",
                                        modifier = Modifier.weight(1f),
                                        onClick = { onPick(item) },
                                    )
                                }
                                repeat(columns - months.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Hanya ANGKA TAHUN; tiga kolom, tanpa nama bulan atau kalender. */
@Composable
private fun YearNumberGrid(
    years: List<Int>,
    selectedYear: Int,
    currentYear: Int,
    maxHeight: androidx.compose.ui.unit.Dp,
    onPick: (Int) -> Unit,
) {
    val rows = remember(years) { years.chunked(3) }
    val initialRow = remember(years, selectedYear) {
        (years.indexOf(selectedYear).coerceAtLeast(0) / 3)
    }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initialRow)
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight),
        state = state,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 6.dp),
    ) {
        items(rows, key = { it.first() }) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { value ->
                    ChoiceCell(
                        text = value.toString(),
                        selected = selectedYear == value,
                        isCurrent = currentYear == value,
                        description = "Tahun $value",
                        modifier = Modifier.weight(1f),
                        onClick = { onPick(value) },
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ChoiceCell(
    text: String,
    selected: Boolean,
    isCurrent: Boolean,
    description: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val corner = RoundedCornerShape(AppRadius.Chip)
    val tint = if (selected) AppColors.White else AppColors.DarkNavy
    Column(
        modifier = modifier.heightIn(min = 52.dp)
            .clip(corner)
            .background(
                when {
                    selected -> AppColors.SlateBlue
                    isCurrent -> AppColors.OffWhite
                    else -> AppColors.CardWhite
                },
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description + if (isCurrent) ", sekarang" else "" }
            .padding(vertical = 4.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (isCurrent) {
            Text(
                "Sekarang",
                color = if (selected) AppColors.White else AppColors.SlateBlue,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                maxLines = 1,
            )
        }
        Text(
            text,
            color = tint,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CalendarMonthGrid(month: YearMonth, selectedDay: Int, today: LocalDate, onDay: (Int) -> Unit) {
    val weekdays = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    val a11yFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM uuuu", Locale.forLanguageTag("id-ID")) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth()) {
            weekdays.forEach { label ->
                Text(label, modifier = Modifier.weight(1f), color = AppColors.DarkNavy.copy(alpha = 0.75f),
                    fontWeight = FontWeight.SemiBold, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
        HistoryCalendarGrid.rows(month).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) {
                        Box(Modifier.weight(1f).height(48.dp))
                    } else {
                        val selected = date == selectedDay
                        val isToday = month.atDay(date) == today
                        val shape = CircleShape
                        Box(
                            modifier = Modifier.weight(1f).height(48.dp).padding(1.dp)
                                .clip(shape)
                                .background(if (selected) AppColors.SlateBlue else AppColors.CardWhite)
                                .then(if (isToday && !selected) Modifier.border(1.dp, AppColors.GreyishBlue, shape) else Modifier)
                                .clickable(onClickLabel = "Pilih ${a11yFormatter.format(month.atDay(date))}") { onDay(date) }
                                .semantics {
                                    contentDescription = a11yFormatter.format(month.atDay(date))
                                    this.selected = selected
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(date.toString(), color = if (selected) AppColors.White else AppColors.DarkNavy,
                                fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
