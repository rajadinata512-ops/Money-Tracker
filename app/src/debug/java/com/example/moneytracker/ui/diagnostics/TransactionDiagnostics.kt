package com.example.moneytracker.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.domain.FinancialSummary
import com.example.moneytracker.domain.MonthlyTransactionGroup
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.utils.RupiahFormatter
import com.example.moneytracker.viewmodel.TransactionListState
import com.example.moneytracker.viewmodel.TransactionViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * @param expectedSession sesi (UID + nomor sesi) yang sedang ditampilkan layar induk
 *   (`AuthState.LoggedIn`). State dan aksi untuk UID lain ditolak.
 *
 * HANYA BUILD DEBUG (`app/src/debug`). Build release memakai versi kosong
 * di `app/src/release`, jadi fitur ini tidak pernah ada di APK rilis.
 *
 * Halaman diagnostik Tahap 4: ringkasan kalkulasi, status listener, dan uji
 * CRUD. Dihapus/diganti saat dashboard asli dibuat di Tahap 5.
 *
 * Lapisan pengaman data produksi (tidak hanya awalan [UJI]):
 * 1. Hanya ada di build debug.
 * 2. Tombol tulis terkunci sampai pengguna mencentang "Saya memakai akun
 *    uji" (centang di-reset setiap akun berganti).
 * 3. Edit/Hapus hanya untuk transaksi berawalan [TestTransactions.PREFIX].
 * 4. Tidak ada fungsi hapus seluruh transaksi; pembersih hanya untuk data uji
 *    dan memakai dialog konfirmasi berisi jumlah datanya.
 * 5. Tidak ada data yang dibuat otomatis; semua lewat tombol.
 */
@Composable
fun TransactionDiagnostics(viewModel: TransactionViewModel, expectedSession: SessionKey) {
    val rawState by viewModel.listState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val canRetryLastAdd by viewModel.canRetryLastAdd.collectAsStateWithLifecycle()

    // Pengaman UI: state milik UID lain tidak pernah dirender. Daftar,
    // ringkasan, dan grup bulan semuanya diambil dari SATU state ini.
    val state = TransactionListState.visibleFor(rawState, expectedSession)

    // Semua state UI di-key dengan UID yang ditampilkan: berganti akun = reset.
    var testAccountConfirmed by rememberSaveable(expectedSession) { mutableStateOf(false) }
    var confirmDeleteTestData by rememberSaveable(expectedSession) { mutableStateOf(false) }

    val ready = state as? TransactionListState.Ready
    val testItems = ready?.items.orEmpty().filter { TestTransactions.isTest(it) }
    val canWrite = ready != null && testAccountConfirmed && !isSaving

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.Card),
        colors = CardDefaults.cardColors(containerColor = AppColors.CardWhite),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Diagnostik Transaksi (debug)", color = AppColors.DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Small("Hanya ada di build debug. Gunakan akun uji khusus, bukan akun berisi data asli.")

            if (ready != null) {
                SummaryBlock(summary = ready.summary, groups = ready.monthlyGroups)
            } else {
                Small("Ringkasan tampil setelah data akun ini selesai dimuat.")
            }
            HorizontalDivider(color = AppColors.GreyishBlue.copy(alpha = 0.4f))

            StatusBlock(state = state, onRetry = viewModel::retryLoading)
            HorizontalDivider(color = AppColors.GreyishBlue.copy(alpha = 0.4f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = testAccountConfirmed,
                    onCheckedChange = { testAccountConfirmed = it },
                    colors = CheckboxDefaults.colors(checkedColor = AppColors.SlateBlue),
                )
                Text(
                    "Saya memakai akun uji (bukan akun dengan data asli)",
                    color = AppColors.DarkNavy,
                    fontSize = 13.sp,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    text = "+ Pemasukan",
                    color = AppColors.Income,
                    enabled = canWrite,
                    onClick = { viewModel.addTransaction(expectedSession, TestTransactions.income(Instant.now())) },
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = "+ Pengeluaran",
                    color = AppColors.Expense,
                    enabled = canWrite,
                    onClick = { viewModel.addTransaction(expectedSession, TestTransactions.expense(Instant.now())) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (canRetryLastAdd) {
                TextButton(onClick = { viewModel.retryLastAdd(expectedSession) }, enabled = canWrite) {
                    Text("Ulangi tambah terakhir yang gagal (ID sama, tanpa duplikat)", color = AppColors.SlateBlue, fontSize = 12.sp)
                }
            }

            if (ready != null) {
                ready.items.take(MAX_SHOWN).forEach { item ->
                    TransactionRow(
                        item = item,
                        editable = TestTransactions.isTest(item) && canWrite,
                        // UID pemilik ikut dikirim: ViewModel menolak jika akun sudah berganti.
                        onEdit = { viewModel.updateTransaction(ready.owner, item.id, TestTransactions.edited(item)) },
                        onDelete = { viewModel.deleteTransaction(ready.owner, item.id) },
                    )
                }
                if (ready.items.size > MAX_SHOWN) Small("…dan ${ready.items.size - MAX_SHOWN} transaksi lain.")
            }

            if (testItems.isNotEmpty()) {
                TextButton(onClick = { confirmDeleteTestData = true }, enabled = canWrite) {
                    Text("Hapus data uji ${TestTransactions.PREFIX} (${testItems.size})", color = AppColors.Expense, fontSize = 13.sp)
                }
            }
        }
    }

    if (confirmDeleteTestData) {
        AlertDialog(
            onDismissRequest = { confirmDeleteTestData = false },
            containerColor = AppColors.OffWhite,
            shape = RoundedCornerShape(AppRadius.Tile),
            title = { Text("Hapus ${testItems.size} data uji?", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Hanya transaksi berawalan ${TestTransactions.PREFIX} milik akun ini yang dihapus " +
                        "(${testItems.size} transaksi). Transaksi lain tidak tersentuh. Tindakan ini tidak bisa dibatalkan.",
                    color = AppColors.DarkNavy.copy(alpha = 0.8f),
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTestData = false }) { Text("Batal", color = AppColors.SlateBlue) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteTestData = false
                    viewModel.deleteTransactions(expectedSession, testItems.map { it.id })
                }) { Text("Hapus", color = AppColors.Expense, fontWeight = FontWeight.SemiBold) }
            },
        )
    }
}

@Composable
private fun SummaryBlock(summary: FinancialSummary, groups: List<MonthlyTransactionGroup>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Ringkasan (TransactionCalculator)", color = AppColors.DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Line("Pemasukan (${summary.incomeCount})", RupiahFormatter.format(summary.totalIncome), AppColors.Income)
        Line("Pengeluaran (${summary.expenseCount})", RupiahFormatter.format(summary.totalExpense), AppColors.Expense)
        Line("Saldo", RupiahFormatter.format(summary.balance), if (summary.isNegative) AppColors.Expense else AppColors.DarkNavy)
        if (summary.hasOverflow) Small("Peringatan: total melampaui batas perhitungan.")
        Spacer(Modifier.height(6.dp))
        Text("Per bulan (TransactionGrouping) — ${groups.size} bulan", color = AppColors.DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        groups.take(MAX_MONTHS_SHOWN).forEach { group ->
            Line(
                "${group.label} (${group.summary.transactionCount})",
                "+${RupiahFormatter.format(group.summary.totalIncome)} / -${RupiahFormatter.format(group.summary.totalExpense)}",
                AppColors.DarkNavy,
            )
        }
    }
}

@Composable
private fun StatusBlock(state: TransactionListState, onRetry: () -> Unit) {
    when (state) {
        TransactionListState.NoUser -> Small("Belum login.")
        is TransactionListState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(color = AppColors.SlateBlue, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Small("Memuat transaksi…")
        }
        is TransactionListState.Error -> Column {
            Text(state.message, color = AppColors.Expense, fontSize = 13.sp)
            TextButton(onClick = onRetry) { Text("Coba lagi", color = AppColors.SlateBlue) }
        }
        is TransactionListState.Ready -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Small("${state.items.size} transaksi valid")
            Small(if (state.isFromCache) "Sumber: cache HP (offline / belum tersambung server)" else "Sumber: server")
            if (state.pendingCount > 0) {
                Small(
                    "${state.pendingCount} perubahan menunggu konfirmasi server" +
                        if (state.pendingDeleteIds.isNotEmpty()) " (termasuk ${state.pendingDeleteIds.size} hapus)" else "",
                )
            }
            if (state.skippedCount > 0) {
                val reasons = state.skipped.groupingBy { it.reason.label }.eachCount()
                    .entries.joinToString { "${it.key}: ${it.value}" }
                Text(
                    "${state.skippedCount} dokumen dilewati ($reasons). Dokumen tanpa field date tidak ikut terhitung.",
                    color = AppColors.Expense,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun TransactionRow(
    item: TransactionModel,
    editable: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val amountColor = if (item.isIncome) AppColors.Income else AppColors.Expense
    val sign = if (item.isIncome) "+" else "-"
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.title.ifBlank { "(Tanpa judul)" },
                color = AppColors.DarkNavy,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(sign + RupiahFormatter.format(item.amount), color = amountColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        val pending = if (item.hasPendingWrites) " · menunggu server" else ""
        Small("${item.type.label} · ${item.category} · ${DATE_FORMAT.format(item.date.atZone(ZoneId.systemDefault()))}$pending")
        if (TestTransactions.isTest(item)) {
            Row {
                TextButton(onClick = onEdit, enabled = editable) {
                    Text("Edit +${RupiahFormatter.format(TestTransactions.EDIT_STEP)}", color = AppColors.SlateBlue, fontSize = 12.sp)
                }
                TextButton(onClick = onDelete, enabled = editable) {
                    Text("Hapus", color = AppColors.Expense, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ActionButton(text: String, color: Color, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(AppRadius.Field),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = AppColors.White,
            disabledContainerColor = color.copy(alpha = 0.4f),
            disabledContentColor = AppColors.White,
        ),
    ) { Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Line(label: String, value: String, valueColor: Color) {
    Row {
        Text(label, color = AppColors.DarkNavy.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Small(text: String) {
    Text(text, color = AppColors.DarkNavy.copy(alpha = 0.65f), fontSize = 12.sp)
}

/** Maks 20 baris transaksi dan 3 bulan, supaya halaman diagnostik tetap ringan. */
private const val MAX_SHOWN = 20
private const val MAX_MONTHS_SHOWN = 3

/** Contoh: "7 Des 2026, 10.15" (bulan singkat Bahasa Indonesia, jam zona HP). */
private val DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))

/**
 * Data uji. Nominal dipilih supaya mudah dicek di Firebase Console:
 * - 150.000 : contoh format "Rp150.000" dari prompt proyek.
 * - 25.000  : pengeluaran kecil yang mudah dibedakan.
 * - 1.000   : kenaikan nominal saat Edit (perubahan terlihat jelas).
 */
object TestTransactions {
    const val PREFIX = "[UJI]"
    const val INCOME_AMOUNT = 150_000L
    const val EXPENSE_AMOUNT = 25_000L
    const val EDIT_STEP = 1_000L

    fun isTest(item: TransactionModel): Boolean = item.title.startsWith(PREFIX)

    fun income(now: Instant) = TransactionDraft(
        title = "$PREFIX Pemasukan Tahap 4",
        amount = INCOME_AMOUNT,
        date = now,
        type = TransactionType.INCOME,
        category = "Gaji",
    )

    fun expense(now: Instant) = TransactionDraft(
        title = "$PREFIX Pengeluaran Tahap 4",
        amount = EXPENSE_AMOUNT,
        date = now,
        type = TransactionType.EXPENSE,
        category = "Makanan",
    )

    /** Edit: hanya nominal yang naik; judul, tanggal, jenis, kategori tetap. */
    fun edited(item: TransactionModel) = TransactionDraft(
        title = item.title,
        amount = item.amount + EDIT_STEP,
        date = item.date,
        type = item.type,
        category = item.category,
    )
}
