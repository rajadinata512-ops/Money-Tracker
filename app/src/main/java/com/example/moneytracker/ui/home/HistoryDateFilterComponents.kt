package com.example.moneytracker.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.domain.HistoryDateFilter
import com.example.moneytracker.domain.TransactionGrouping
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.utils.DateLabels
import java.time.YearMonth

@Composable
internal fun HistoryFilterCard(
    filter: HistoryDateFilter,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPick: () -> Unit,
    onAllDays: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadius.Card)
    Column(
        modifier.fillMaxWidth()
            .background(AppColors.CardWhite, shape)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.3f), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, enabled = filter.month > YearMonth.of(1, 1)) {
                Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya", tint = AppColors.SlateBlue)
            }
            Text(
                TransactionGrouping.monthYearLabel(filter.month),
                modifier = Modifier.weight(1f),
                color = AppColors.DarkNavy,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = onNext, enabled = filter.month < YearMonth.of(9999, 12)) {
                Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Bulan berikutnya", tint = AppColors.SlateBlue)
            }
        }
        OutlinedButton(
            onClick = onPick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(AppRadius.Button),
        ) {
            Icon(Icons.Rounded.DateRange, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (filter.day == 0) "Pilih tanggal" else DateLabels.longDate(filter.month.atDay(filter.day)),
                textAlign = TextAlign.Center,
            )
        }
        Text(
            if (filter.day == 0) "Seluruh tanggal pada bulan ini."
            else "Hanya transaksi pada tanggal terpilih. Pemasukan dan pengeluaran tetap total seluruh bulan.",
            color = AppColors.DarkNavy.copy(alpha = 0.78f),
            fontSize = 12.sp,
        )
        if (filter.day != 0) {
            TextButton(onClick = onAllDays, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Tampilkan seluruh bulan")
            }
        }
    }
}

/**
 * Filter riwayat: bulan dan hari memakai DropdownMenuItem biasa.
 * Pilihan tahun panjang dipisahkan ke dialog LazyColumn berbatas tinggi.
 * DropdownMenu sudah mempunyai Column scrollable; jangan nested LazyColumn.
 */
@Composable
internal fun HistoryDateFilterDialog(
    initial: HistoryDateFilter,
    availableYears: List<Int>,
    onApply: (HistoryDateFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var year by rememberSaveable { mutableStateOf(initial.month.year) }
    var month by rememberSaveable { mutableStateOf(initial.month.monthValue) }
    var day by rememberSaveable { mutableStateOf(initial.day) }
    var showingYears by rememberSaveable { mutableStateOf(false) }
    val yearMonth = YearMonth.of(year, month)

    // Rentang data tetap tersedia. Tahun yang jauh dipilih secara lazy pada dialog,
    // bukan membuat ratusan DropdownMenuItem atau nested scroll pada DropdownMenu.
    val minYear = ((availableYears + year).minOrNull() ?: year).minus(2).coerceAtLeast(1)
    val maxYear = ((availableYears + year).maxOrNull() ?: year).plus(2).coerceAtMost(9999)
    val years = remember(minYear, maxYear) { (maxYear downTo minYear).toList() }

    if (showingYears) {
        // Hanya satu dialog aktif: pilihan filter sementara tetap di rememberSaveable.
        HistoryYearPickerDialog(
            selectedYear = year,
            years = years,
            onSelect = { selected ->
                year = selected
                if (day > YearMonth.of(year, month).lengthOfMonth()) day = 0
                showingYears = false
            },
            onDismiss = { showingYears = false },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    "Pilih tanggal transaksi",
                    color = AppColors.DarkNavy,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HistoryYearChoice(year = year, onPick = { showingYears = true })
                    HistoryChoice("Bulan", month, (1..12).toList(), {
                        TransactionGrouping.monthYearLabel(YearMonth.of(year, it)).substringBeforeLast(" ")
                    }) {
                        month = it
                        if (day > YearMonth.of(year, month).lengthOfMonth()) day = 0
                    }
                    HistoryChoice("Tanggal / hari", day, (0..yearMonth.lengthOfMonth()).toList(), {
                        if (it == 0) "Semua tanggal" else DateLabels.longDate(yearMonth.atDay(it))
                    }) { day = it }
                    Text(
                        "Pilih Semua tanggal untuk menampilkan transaksi satu bulan penuh.",
                        color = AppColors.DarkNavy.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onApply(HistoryDateFilter(yearMonth, day)) }) {
                    Text("Tampilkan Transaksi")
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
            containerColor = AppColors.CardWhite,
        )
    }
}

@Composable
private fun HistoryYearChoice(year: Int, onPick: () -> Unit) {
    Column {
        Text("Tahun", color = AppColors.DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = onPick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(AppRadius.Button),
        ) {
            Text(year.toString(), textAlign = TextAlign.Center)
        }
    }
}

/**
 * Dialog tersendiri untuk jumlah tahun tak terbatas dari rentang data pengguna.
 * LazyColumn mempunyai constraint tinggi eksplisit dan tidak ditempatkan
 * di dalam DropdownMenu atau di bawah verticalScroll lain.
 */
@Composable
private fun HistoryYearPickerDialog(
    selectedYear: Int,
    years: List<Int>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialIndex = remember(selectedYear, years) {
        years.indexOf(selectedYear).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih tahun", color = AppColors.DarkNavy, fontWeight = FontWeight.SemiBold) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                state = listState,
            ) {
                items(years, key = { it }) { option ->
                    TextButton(
                        onClick = { onSelect(option) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(
                            option.toString(),
                            modifier = Modifier.fillMaxWidth(),
                            color = AppColors.DarkNavy,
                            fontWeight = if (option == selectedYear) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Start,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        containerColor = AppColors.CardWhite,
    )
}

/** DropdownMenu dipakai hanya untuk pilihan pendek (12 bulan, maksimal 32 tanggal). */
@Composable
private fun HistoryChoice(
    label: String,
    value: Int,
    options: List<Int>,
    display: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, color = AppColors.DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(AppRadius.Button),
            ) { Text(display(value), textAlign = TextAlign.Center) }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(display(option), color = AppColors.DarkNavy) },
                        onClick = { expanded = false; onSelect(option) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun EmptyFilteredHistory(filter: HistoryDateFilter, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.DateRange, contentDescription = null, tint = AppColors.SlateBlue)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tidak ada transaksi pada " +
                (if (filter.day == 0) TransactionGrouping.monthYearLabel(filter.month)
                else DateLabels.longDate(filter.month.atDay(filter.day))),
            color = AppColors.DarkNavy,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        Text(
            "Pilih tanggal atau bulan lain untuk melihat riwayat.",
            color = AppColors.DarkNavy.copy(alpha = 0.78f),
            textAlign = TextAlign.Center,
            fontSize = 12.sp,
        )
    }
}

/** Ringkasan nol untuk bulan tanpa transaksi; tidak mengubah saldo global. */
@Composable
internal fun EmptyMonthSummary(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            "Ringkasan seluruh bulan",
            color = AppColors.DarkNavy,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Pemasukan: Rp0  ·  Pengeluaran: Rp0",
            color = AppColors.DarkNavy.copy(alpha = 0.78f),
            fontSize = 12.sp,
        )
    }
}
