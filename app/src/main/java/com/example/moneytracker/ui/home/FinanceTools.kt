package com.example.moneytracker.ui.home

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.viewmodel.TransactionListState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigInteger
import java.time.YearMonth
import java.time.ZoneId

private const val FINANCE_BUDGET_MAX = 999_999_999_999L
private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

@Composable
internal fun FinanceToolsAction(user: SessionUser, ready: TransactionListState.Ready?, zone: ZoneId) {
    key(user.sessionKey) { FinanceToolsForSession(user, ready?.takeIf { it.owner == user.sessionKey }, zone) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinanceToolsForSession(user: SessionUser, ready: TransactionListState.Ready?, zone: ZoneId) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("money_tracker_monthly_budgets", Context.MODE_PRIVATE) }
    val currentMonth = YearMonth.now(zone)
    var selectedMonth by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    val month = YearMonth.parse(selectedMonth)
    var selectedReportMonth by rememberSaveable { mutableStateOf(selectedMonth) }
    val reportMonth = YearMonth.parse(selectedReportMonth)
    fun budgetKey(m: YearMonth) = "${user.uid}/$m"
    var budgetRevision by remember { mutableIntStateOf(0) }
    val budget = remember(month, budgetRevision) { prefs.getLong(budgetKey(month), 0L) }
    val currentBudget = remember(currentMonth, budgetRevision) { prefs.getLong(budgetKey(currentMonth), 0L) }
    val allItems = ready?.items.orEmpty()
    val monthItems = remember(allItems, month, zone) { financeItems(allItems, month, zone) }
    val spent = remember(monthItems) { financeTotal(monthItems, false) }
    val currentSpent = remember(allItems, currentMonth, zone) { financeTotal(financeItems(allItems, currentMonth, zone), false) }
    val currentPercent = financePercent(currentSpent, currentBudget)
    val actionColor = when {
        currentBudget > 0 && currentPercent >= BigInteger.valueOf(100) -> AppColors.Expense
        currentBudget > 0 && currentPercent >= BigInteger.valueOf(80) -> Color(0xFF95651D)
        else -> AppColors.SlateBlue
    }

    var show by rememberSaveable { mutableStateOf(false) }
    var allPeriods by rememberSaveable { mutableStateOf(false) }
    var showBudgetEditor by rememberSaveable { mutableStateOf(false) }
    var showMonthPicker by rememberSaveable { mutableStateOf(false) }
    var showReportMonthPicker by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var messageError by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<FinanceExport?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val warning = buildList {
        if (ready?.isFromCache == true || ready?.hasUnconfirmedChanges == true) add("Data di aplikasi ini belum sepenuhnya tersinkron. Beberapa perubahan mungkin masih menunggu koneksi internet.")
        if (ready?.skipped?.isNotEmpty() == true) add("${ready.skipped.size} transaksi tidak bisa dibaca dan tidak ikut dimasukkan ke laporan.")
    }.joinToString(" ")

    val sortedItems = remember(allItems, zone) { financeItems(allItems, null, zone) }
    val reportMonthItems = remember(allItems, reportMonth, zone) { financeItems(allItems, reportMonth, zone) }
    val reportItems = if (allPeriods) sortedItems else reportMonthItems
    val report = FinanceExport(reportItems, if (allPeriods) "Semua transaksi" else financeMonth(reportMonth), zone, warning)

    fun completeExport(uri: Uri?, pdf: Boolean) {
        val request = pending
        pending = null
        if (uri == null) { exporting = false; return }
        if (request == null) {
            exporting = false
            messageError = true
            message = "Pilih ulang laporan yang ingin disimpan, ya."
            return
        }
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ensureActive()
                    val stream = context.contentResolver.openOutputStream(uri, "w") ?: error("No output stream")
                    stream.use { if (pdf) writeFinancePdf(request, it) else writeFinanceXlsx(request, it) }
                    ensureActive()
                }
                messageError = false
                message = if (pdf) "Laporan PDF berhasil disimpan." else "Laporan Excel berhasil disimpan."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                messageError = true
                message = "Laporan belum berhasil disimpan. Silakan coba lagi."
            } finally {
                exporting = false
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { completeExport(it, true) }
    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { completeExport(it, false) }

    fun export(pdf: Boolean) {
        if (ready == null || exporting || report.items.isEmpty()) return
        pending = report.copy(items = report.items.toList())
        exporting = true
        message = ""
        val suffix = if (allPeriods) "semua" else reportMonth.toString()
        try {
            if (pdf) pdfLauncher.launch("MoneyTracker_$suffix.pdf") else excelLauncher.launch("MoneyTracker_$suffix.xlsx")
        } catch (_: Exception) {
            pending = null
            exporting = false
            messageError = true
            message = "Lokasi penyimpanan tidak bisa dibuka. Coba lagi, ya."
        }
    }

    TextButton(onClick = { show = true; message = "" }, enabled = ready != null) {
        Text(
            "Keuangan",
            color = if (ready == null) AppColors.GreyishBlue else actionColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp
        )
    }

    if (show && ready != null) {
        ModalBottomSheet(
            onDismissRequest = { if (!exporting) show = false },
            sheetState = sheetState,
            containerColor = AppColors.OffWhite,
            dragHandle = { BottomSheetDefaults.DragHandle(color = AppColors.DarkNavy) }
        ) {
            // The height limit belongs to the content, not ModalBottomSheet.
            // The header and export controls remain outside the scrollable body.
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(0.80f)
            ) {
                Text(
                    "Anggaran & Laporan",
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    color = AppColors.DarkNavy,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Column(
                    Modifier.weight(1f).fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FinanceBudgetCard(
                        budget = budget,
                        spent = spent,
                        monthLabel = financeMonth(month),
                        onChooseMonth = { showMonthPicker = true },
                        onEdit = {
                            draft = if (budget > 0) budget.toString() else ""
                            showBudgetEditor = true
                        },
                        enabled = !exporting
                    )

                    Surface(color = AppColors.CardWhite, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Ekspor Laporan", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AppColors.DarkNavy)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !allPeriods,
                                    onClick = { allPeriods = false; message = "" },
                                    label = { Text("Pilih bulan", fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = AppColors.CardWhite,
                                        labelColor = AppColors.DarkNavy,
                                        selectedContainerColor = AppColors.SlateBlue,
                                        selectedLabelColor = AppColors.White,
                                    ),
                                    enabled = !exporting
                                )
                                FilterChip(
                                    selected = allPeriods,
                                    onClick = { allPeriods = true; showReportMonthPicker = false; message = "" },
                                    label = { Text("Semua transaksi", fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = AppColors.CardWhite,
                                        labelColor = AppColors.DarkNavy,
                                        selectedContainerColor = AppColors.SlateBlue,
                                        selectedLabelColor = AppColors.White,
                                    ),
                                    enabled = !exporting
                                )
                            }
                            if (!allPeriods) {
                                FinanceMonthField(
                                    label = "Periode laporan",
                                    value = financeMonth(reportMonth),
                                    enabled = !exporting,
                                    onClick = { showReportMonthPicker = true }
                                )
                            }
                            Text("${report.items.size} transaksi", fontSize = 12.sp, color = AppColors.SlateBlue)
                            FinanceValue("Pemasukan", financeRp(report.income), AppColors.Income)
                            FinanceValue("Pengeluaran", financeRp(report.expense), AppColors.Expense)
                            HorizontalDivider(color = AppColors.GreyishBlue.copy(alpha = 0.35f))
                            FinanceValue("Saldo", financeRp(report.balance), if (report.balance.signum() < 0) AppColors.Expense else AppColors.DarkNavy)
                            if (warning.isNotBlank()) Text(warning, fontSize = 12.sp, color = AppColors.SlateBlue)
                            if (report.items.isEmpty()) Text("Belum ada transaksi pada periode ini.", fontSize = 12.sp, color = AppColors.SlateBlue)
                            Text(
                                "Laporan berisi tanggal, judul, kategori, jenis, dan nominal. Catatan pribadi tidak disertakan.",
                                color = AppColors.DarkNavy.copy(alpha = 0.72f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
                Surface(color = AppColors.OffWhite) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        HorizontalDivider(color = AppColors.GreyishBlue.copy(alpha = 0.35f))
                        Text(
                            if (allPeriods) "Semua transaksi" else financeMonth(reportMonth),
                            color = AppColors.SlateBlue, fontSize = 12.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { export(true) },
                                modifier = Modifier.weight(1f),
                                enabled = !exporting && report.items.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.SlateBlue)
                            ) { Text("Simpan PDF") }
                            OutlinedButton(
                                onClick = { export(false) },
                                modifier = Modifier.weight(1f),
                                enabled = !exporting && report.items.isNotEmpty()
                            ) { Text("Simpan Excel", color = if (!exporting && report.items.isNotEmpty()) AppColors.SlateBlue else AppColors.DarkNavy.copy(alpha = 0.38f)) }
                        }
                        if (exporting) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = AppColors.SlateBlue)
                                Text("Menyiapkan laporan...", fontSize = 12.sp)
                            }
                        }
                        if (message.isNotBlank()) {
                            val tint = if (messageError) AppColors.Expense else AppColors.Income
                            Text(
                                message,
                                Modifier.fillMaxWidth().background(tint.copy(alpha = 0.12f), RoundedCornerShape(10.dp)).padding(10.dp),
                                color = AppColors.DarkNavy,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMonthPicker && show && ready != null) {
        FinanceMonthPickerDialog(
            initial = month,
            onDismiss = { showMonthPicker = false },
            onConfirm = {
                selectedMonth = it.toString()
                showMonthPicker = false
                message = ""
            }
        )
    }

    if (showReportMonthPicker && !allPeriods && show && ready != null) {
        FinanceMonthPickerDialog(
            initial = reportMonth,
            onDismiss = { showReportMonthPicker = false },
            onConfirm = {
                selectedReportMonth = it.toString()
                showReportMonthPicker = false
                message = ""
            }
        )
    }

    if (showBudgetEditor && show && ready != null) {
        val value = draft.toLongOrNull()
        AlertDialog(
            onDismissRequest = { showBudgetEditor = false },
            title = { Text("Atur Anggaran") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Batas pengeluaran untuk ${financeMonth(month)}.", fontSize = 13.sp)
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 12 && it.all { c -> c in '0'..'9' }) draft = it },
                        singleLine = true,
                        label = { Text("Nominal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = { Text(if (value != null && value > 0) financeRp(value) else "Masukkan nominal lebih dari Rp0.") }
                    )
                    Text("Anggaran disimpan di HP ini untuk akun Anda.", fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (value != null && value in 1L..FINANCE_BUDGET_MAX) {
                            prefs.edit().putLong(budgetKey(month), value).apply()
                            budgetRevision++
                            showBudgetEditor = false
                        }
                    },
                    enabled = value != null && value in 1L..FINANCE_BUDGET_MAX
                ) { Text("Simpan") }
            },
            dismissButton = {
                Row {
                    if (budget > 0) TextButton(onClick = {
                        prefs.edit().remove(budgetKey(month)).apply()
                        budgetRevision++
                        showBudgetEditor = false
                    }) { Text("Hapus", color = AppColors.Expense) }
                    TextButton(onClick = { showBudgetEditor = false }) { Text("Batal") }
                }
            }
        )
    }
}

@Composable
private fun FinanceMonthField(label: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        color = AppColors.OffWhite,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 12.sp, color = AppColors.SlateBlue)
                Text(value, fontSize = 15.sp, color = AppColors.DarkNavy, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Pilih bulan", tint = AppColors.SlateBlue)
        }
    }
}

@Composable
private fun FinanceMonthPickerDialog(initial: YearMonth, onDismiss: () -> Unit, onConfirm: (YearMonth) -> Unit) {
    var draftMonth by rememberSaveable { mutableIntStateOf(initial.monthValue) }
    var draftYear by rememberSaveable { mutableIntStateOf(initial.year) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Bulan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pilih bulan dan tahun.", fontSize = 13.sp)
                FinanceAdjustRow(
                    label = "Bulan",
                    value = financeMonth(YearMonth.of(draftYear, draftMonth)).substringBefore(' ').replaceFirstChar { it.uppercase() },
                    onPrev = { if (draftMonth > 1) draftMonth-- else { draftMonth = 12; if (draftYear > 1) draftYear-- } },
                    onNext = { if (draftMonth < 12) draftMonth++ else { draftMonth = 1; if (draftYear < 9999) draftYear++ } }
                )
                FinanceAdjustRow(
                    label = "Tahun",
                    value = draftYear.toString(),
                    onPrev = { if (draftYear > 1) draftYear-- },
                    onNext = { if (draftYear < 9999) draftYear++ }
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(YearMonth.of(draftYear, draftMonth)) }) { Text("Pilih") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun FinanceAdjustRow(label: String, value: String, onPrev: () -> Unit, onNext: () -> Unit) {
    Surface(color = AppColors.OffWhite, shape = RoundedCornerShape(14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, Modifier.width(58.dp), color = AppColors.SlateBlue, fontSize = 12.sp)
            IconButton(onClick = onPrev) {
                Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Sebelumnya", tint = AppColors.SlateBlue)
            }
            Text(value, Modifier.weight(1f), color = AppColors.DarkNavy, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Berikutnya", tint = AppColors.SlateBlue)
            }
        }
    }
}

@Composable
private fun FinanceValue(label: String, amount: String, tint: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), color = AppColors.DarkNavy, fontSize = 13.sp)
        Text(amount, color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FinanceBudgetCard(budget: Long, spent: BigInteger, monthLabel: String, onChooseMonth: () -> Unit, onEdit: () -> Unit, enabled: Boolean) {
    Surface(color = AppColors.CardWhite, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Anggaran Bulanan", Modifier.weight(1f), color = AppColors.DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onEdit, enabled = enabled) { Text(if (budget > 0) "Ubah" else "Atur", color = AppColors.SlateBlue) }
            }
            FinanceMonthField(
                label = "Bulan anggaran",
                value = monthLabel,
                enabled = enabled,
                onClick = onChooseMonth
            )
            if (budget <= 0) {
                Text("Belum ada batas anggaran untuk bulan ini.", fontSize = 13.sp, color = AppColors.SlateBlue)
                FinanceValue("Pengeluaran", financeRp(spent), AppColors.Expense)
                return@Column
            }
            val remaining = BigInteger.valueOf(budget) - spent
            val percent = financePercent(spent, budget)
            val tint = when {
                remaining.signum() < 0 -> AppColors.Expense
                percent >= BigInteger.valueOf(80) -> Color(0xFF95651D)
                else -> AppColors.Income
            }
            Text(financeRp(spent), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AppColors.DarkNavy)
            Text("dari ${financeRp(budget)}", color = AppColors.SlateBlue, fontSize = 13.sp)
            LinearProgressIndicator(
                progress = { (spent.toDouble() / budget.toDouble()).coerceIn(0.0, 1.0).toFloat() },
                modifier = Modifier.fillMaxWidth().height(9.dp),
                color = tint,
                trackColor = AppColors.OffWhite
            )
            FinanceValue("Terpakai", "$percent%", tint)
            FinanceValue(if (remaining.signum() < 0) "Melebihi anggaran" else "Sisa anggaran", financeRp(remaining.abs()), tint)
            val status = when {
                remaining.signum() < 0 -> "Pengeluaran sudah melebihi anggaran."
                remaining.signum() == 0 -> "Anggaran bulan ini sudah habis."
                percent >= BigInteger.valueOf(80) -> "Pengeluaran mendekati batas anggaran."
                else -> "Pengeluaran masih dalam batas anggaran."
            }
            Text(
                status,
                Modifier.fillMaxWidth().background(tint.copy(alpha = 0.12f), RoundedCornerShape(10.dp)).padding(10.dp),
                color = AppColors.DarkNavy,
                fontSize = 12.sp
            )
        }
    }
}
