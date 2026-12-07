package com.example.moneytracker.ui.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.transaction.DeleteTransactionDialog
import com.example.moneytracker.ui.transaction.TransactionFormSheet
import com.example.moneytracker.viewmodel.PendingWriteStatus
import com.example.moneytracker.viewmodel.TransactionListState
import com.example.moneytracker.viewmodel.TransactionViewModel
import java.time.ZoneId

/**
 * Penanda "form tambah" di [formTarget]. Pola `__..__` dicadangkan Firestore
 * untuk ID dokumen, jadi tidak mungkin sama dengan ID transaksi asli.
 */
private const val NEW_TRANSACTION = "__new__"

/**
 * Dashboard (Tahap 5) — padanan `HomeScreen` Flutter tanpa grafik (Tahap 6)
 * dan tanpa Scan Struk (Tahap 7):
 * kartu saldo, pemasukan/pengeluaran, riwayat per bulan, form tambah/edit
 * (bottom sheet), konfirmasi hapus, plus status sinkron dan peringatan
 * dokumen yang dilewati.
 *
 * Isolasi akun: semua state layar di-key dengan sesi [user] (UID + nomor
 * sesi), dan data hanya diambil dari [TransactionListState] milik sesi itu
 * ([TransactionListState.visibleFor]).
 *
 * @param accountExtraContent isi tambahan lembar Akun (diagnostik, debug saja).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    user: SessionUser,
    viewModel: TransactionViewModel,
    isLoggingOut: Boolean,
    isBusy: Boolean,
    pendingWrites: PendingWriteStatus,
    isSyncingPending: Boolean,
    onRegisterClick: () -> Unit,
    onLoginClick: () -> Unit,
    onLogoutConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    accountExtraContent: @Composable () -> Unit = {},
) {
    val rawState by viewModel.listState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val session = user.sessionKey
    val state = TransactionListState.visibleFor(rawState, session)
    val ready = state as? TransactionListState.Ready
    val zoneId = remember { ZoneId.systemDefault() }

    // Semua state layar di-key dengan SESI: keluar lalu masuk lagi = layar baru.
    var showAccount by rememberSaveable(session) { mutableStateOf(false) }
    /** `null` = form tertutup; [NEW_TRANSACTION] = tambah; selain itu = ID yang diedit. */
    var formTarget by rememberSaveable(session) { mutableStateOf<String?>(null) }
    var deleteTargetId by rememberSaveable(session) { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AppColors.OffWhite,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Money Tracker",
                        color = AppColors.DarkNavy,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = { showAccount = true }) {
                        Icon(Icons.Outlined.PersonOutline, contentDescription = "Akun", tint = AppColors.DarkNavy)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AppColors.OffWhite,
                    scrolledContainerColor = AppColors.OffWhite,
                ),
            )
        },
        floatingActionButton = {
            // Tambah hanya saat data akun ini sudah siap (UID pemilik pasti).
            if (ready != null) {
                FloatingActionButton(
                    onClick = { formTarget = NEW_TRANSACTION },
                    containerColor = AppColors.SlateBlue,
                    contentColor = AppColors.White,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Transaksi")
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (state) {
            TransactionListState.NoUser, is TransactionListState.Loading -> DashboardLoading(contentModifier)
            is TransactionListState.Error -> DashboardError(state.message, viewModel::retryLoading, contentModifier)
            is TransactionListState.Ready -> PullToRefreshBox(
                isRefreshing = isRefreshing,
                // Bukan animasi palsu: memasang ulang listener Firestore (tanpa listener
                // ganda) dan selesai saat data dari listener baru masuk.
                onRefresh = viewModel::refresh,
                modifier = contentModifier.fillMaxSize(),
            ) {
                DashboardContent(
                    ready = state,
                    zoneId = zoneId,
                    onEdit = { formTarget = it },
                    onDelete = { deleteTargetId = it },
                )
            }
        }
    }

    // ---------------- Form tambah / edit
    // Dipasang selama ada target dan sesi ini aktif — TIDAK bergantung pada
    // state Ready. Jika listener sempat Loading/Error (sesi sama), form, draf, dan
    // permintaan yang ditunggu tetap ada. Jika sesi berganti, formTarget (di-key
    // sesi) direset dan seluruh draf ikut hilang.
    val target = formTarget
    if (target != null && state != TransactionListState.NoUser) {
        val targetId = target.takeUnless { it == NEW_TRANSACTION }
        TransactionFormSheet(
            owner = session,
            targetId = targetId,
            // Dicari dari daftar SAAT INI (bisa null saat sedang dihapus / Loading);
            // form tetap memakai targetId & drafnya sendiri.
            existing = targetId?.let { id -> ready?.items?.firstOrNull { it.id == id } },
            listLoaded = ready != null,
            viewModel = viewModel,
            zoneId = zoneId,
            onDismiss = { formTarget = null },
        )
    }

    // ---------------- Hapus dari tekan-lama
    val deleteId = deleteTargetId
    if (deleteId != null) {
        val item = ready?.items?.firstOrNull { it.id == deleteId }
        if (ready == null || item == null) {
            LaunchedEffect(deleteId) { deleteTargetId = null }
        } else {
            DeleteTransactionDialog(
                title = item.title,
                // Tombol Hapus nonaktif selama operasi tulis lain berjalan.
                isBusy = isSaving,
                onConfirm = {
                    deleteTargetId = null
                    // Terikat ke sesi data yang ditampilkan. Jika tidak bisa dimulai
                    // (sesi berganti / masih sibuk), ViewModel mengirim pesan
                    // Snackbar sehingga aksi tidak diabaikan diam-diam.
                    viewModel.deleteTransaction(ready.owner, item.id)
                },
                onDismiss = { deleteTargetId = null },
            )
        }
    }

    // ---------------- Lembar akun
    if (showAccount) {
        AccountSheet(
            user = user,
            isLoggingOut = isLoggingOut,
            isBusy = isBusy,
            pendingWrites = pendingWrites,
            isSyncingPending = isSyncingPending,
            onSyncPending = viewModel::syncPendingWrites,
            onRegisterClick = {
                showAccount = false
                onRegisterClick()
            },
            onLoginClick = {
                showAccount = false
                onLoginClick()
            },
            onLogoutConfirmed = {
                showAccount = false
                onLogoutConfirmed()
            },
            onDismiss = { showAccount = false },
            extraContent = accountExtraContent,
        )
    }
}

/**
 * Isi dashboard saat data siap. Riwayat dibuat SATU LazyColumn (header bulan
 * + transaksi berselang-seling), sama dengan alasan Flutter memakai satu
 * `SliverList` yang malas: riwayat panjang tidak dibangun sekaligus.
 */
@Composable
private fun DashboardContent(
    ready: TransactionListState.Ready,
    zoneId: ZoneId,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        // 96dp di bawah: ruang untuk tombol + (FAB 56dp + jarak 16dp + sisa),
        // padanan SizedBox(height: 90) di Flutter.
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        item(key = "balance") {
            BalanceCard(ready.summary, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
        }
        // Tahap 6: kartu "Ringkasan Keuangan" (grafik), dari state Ready yang SAMA
        // dengan kartu saldo. Saat riwayat masih kosong kartu tidak ditampilkan:
        // grafiknya hanya akan berisi "belum ada data", dan ajakan + kucing
        // di bawah sudah menjelaskan keadaan itu.
        if (ready.items.isNotEmpty()) {
            item(key = "chart") {
                SummaryChartCard(
                    owner = ready.owner,
                    summary = ready.summary,
                    transactions = ready.items,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
                )
            }
        }
        if (ready.isFromCache || ready.hasUnconfirmedChanges) {
            item(key = "sync") {
                SyncStatusBanner(
                    isFromCache = ready.isFromCache,
                    pendingCount = ready.pendingCount,
                    hasUncountedPending = ready.hasUncountedPendingWrites,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
                )
            }
        }
        if (ready.skipped.isNotEmpty()) {
            item(key = "skipped") {
                SkippedDocumentsWarning(ready.skipped, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp))
            }
        }
        item(key = "history-header") {
            HistoryHeader(ready.items.size, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp))
        }
        if (ready.items.isEmpty()) {
            item(key = "empty") { EmptyHistory() }
        } else {
            ready.monthlyGroups.forEach { group ->
                item(key = "month-${group.yearMonth}", contentType = "month") {
                    MonthHeader(group, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp))
                }
                items(group.transactions, key = { "tx-${it.id}" }, contentType = { "transaction" }) { transaction ->
                    TransactionTile(
                        transaction = transaction,
                        zoneId = zoneId,
                        onClick = { onEdit(transaction.id) },
                        onLongClick = { onDelete(transaction.id) },
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    )
                }
            }
        }
    }
}
