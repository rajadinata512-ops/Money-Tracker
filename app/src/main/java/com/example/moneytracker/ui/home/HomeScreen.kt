package com.example.moneytracker.ui.home

import androidx.compose.material3.FloatingActionButtonDefaults

import androidx.compose.material3.FloatingActionButton

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.Column

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.remote.ReceiptImageLoader
import com.example.moneytracker.ui.scanner.ScanErrorDialog
import com.example.moneytracker.ui.scanner.ScanProgressDialog
import com.example.moneytracker.ui.scanner.ScanSourceSheet
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.transaction.DeleteTransactionDialog
import com.example.moneytracker.ui.transaction.TransactionFormSheet
import com.example.moneytracker.viewmodel.PendingWriteStatus
import com.example.moneytracker.viewmodel.ReceiptScanState
import com.example.moneytracker.viewmodel.ReceiptScanViewModel
import com.example.moneytracker.viewmodel.TransactionListState
import com.example.moneytracker.viewmodel.TransactionViewModel
import java.time.ZoneId
import java.time.YearMonth
import com.example.moneytracker.domain.HistoryDateFilter
import com.example.moneytracker.domain.HistoryMonthSelection
import com.example.moneytracker.domain.HistoryPeriod
import com.example.moneytracker.domain.HistoryPeriodCodec
import com.example.moneytracker.domain.HistoryPeriodLogic

/** Penanda form; tidak mungkin sama dengan ID transaksi Firestore normal. */
private const val NEW_TRANSACTION = "__new__"
private const val NEW_FROM_SCAN = "__scan__"
private const val MSG_NO_CAMERA = "Aplikasi kamera tidak ditemukan. Pilih foto dari galeri, atau isi transaksi secara manual."
private const val MSG_CAMERA_FAILED = "Kamera tidak bisa dibuka. Coba lagi, pilih foto dari galeri, atau isi transaksi secara manual."

/** Saveable hanya berisi string/bool primitif, tidak menyimpan data transaksi. */
private val historyPeriodSaver = listSaver<HistoryPeriod, String>(
    save = { HistoryPeriodCodec.encode(it) },
    restore = { HistoryPeriodCodec.decode(it) ?: HistoryPeriod.All },
)

/**
 * Dashboard asli Tahap 5–9 dipertahankan. Perubahan Tahap 10 menjaga
 * ikatan ActivityResult ke SessionKey serta menambah filter riwayat lokal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    user: SessionUser,
    viewModel: TransactionViewModel,
    scanViewModel: ReceiptScanViewModel,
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
    val refreshState = rememberPullToRefreshState()
    val state = TransactionListState.visibleFor(rawState, session)
    val ready = state as? TransactionListState.Ready
    val zoneId = remember { ZoneId.systemDefault() }

    var showAccount by rememberSaveable(session) { mutableStateOf(false) }
    var formTarget by rememberSaveable(session) { mutableStateOf<String?>(null) }
    var deleteTargetId by rememberSaveable(session) { mutableStateOf<String?>(null) }

    val rawScanState by scanViewModel.state.collectAsStateWithLifecycle()
    val scanState = ReceiptScanState.visibleFor(rawScanState, session)
    // resetFor(session) TIDAK dipanggil dari UI: ViewModel mengikuti sumber
    // authRepository.session langsung, termasuk saat logout (null).
    var showScanSource by rememberSaveable(session) { mutableStateOf(false) }
    var scanPrefill by rememberSaveable(session) { mutableStateOf<ScannedReceipt?>(null) }
    var localScanError by rememberSaveable(session) { mutableStateOf<String?>(null) }
    var duplicateReceiptId by rememberSaveable(session) { mutableStateOf<String?>(null) }
    // FIX_RECEIPT_HISTORY_FOCUS_V1: keep request scoped to the current account session.
    var receiptHistoryTarget by rememberSaveable(session) { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        // Jangan gunakan `session` dari komposisi saat callback diterima.
        // VM memakai UID+sessionId+processNonce dari SavedStateHandle saat launch.
        scanViewModel.completeCameraLaunch(saved)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = if (result.resultCode == android.app.Activity.RESULT_OK) result.data?.data else null
        scanViewModel.completeGalleryLaunch(uri?.toString())
    }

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
                    FinanceToolsAction(user, ready, zoneId)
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
            if (ready != null) {
                Column(horizontalAlignment = Alignment.End) {
                    FloatingActionButton(
                        onClick = { showScanSource = true },
                        containerColor = AppColors.CardWhite,
                        contentColor = AppColors.SlateBlue,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = "Scan Struk")
                    }
                    Spacer(Modifier.height(14.dp))
                    FloatingActionButton(
                        onClick = { formTarget = NEW_TRANSACTION },
                        containerColor = AppColors.SlateBlue,
                        contentColor = AppColors.White,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tambah Transaksi")
                    }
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
                onRefresh = viewModel::refresh,
                modifier = contentModifier.fillMaxSize(),
                state = refreshState,
                indicator = {
                    // Indikator tidak digambar ketika benar-benar idle.
                    // Menjaga animasi selama jari menarik, tanpa setengah lingkaran tertinggal.
                    if (isRefreshing) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset(y = (6f + 38f * refreshState.distanceFraction.coerceIn(0f, 1f)).dp)
                                .size(44.dp)
                                .background(AppColors.CardWhite, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = AppColors.SlateBlue,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                },
            ) {
                DashboardContent(
                    ready = state,
                    zoneId = zoneId,
                    onEdit = { formTarget = it },
                    onDelete = { deleteTargetId = it },
                    receiptHistoryTarget = receiptHistoryTarget,
                    onReceiptHistoryHandled = { receiptHistoryTarget = null },
                )
            }
        }
    }

    // Form tambah dan edit tetap dibuka dari data sesi saat ini.
    val target = formTarget
    if (target != null && state != TransactionListState.NoUser) {
        val targetId = target.takeUnless { it == NEW_TRANSACTION || it == NEW_FROM_SCAN }
        key(target) {
            TransactionFormSheet(
                owner = session,
                targetId = targetId,
                existing = targetId?.let { id -> ready?.items?.firstOrNull { it.id == id } },
                listLoaded = ready != null,
                categoryTransactions = ready?.items.orEmpty(),
                viewModel = viewModel,
                zoneId = zoneId,
                onDismiss = {
                    formTarget = null
                    scanPrefill = null
                },
                scanned = scanPrefill.takeIf { target == NEW_FROM_SCAN },
            )
        }
    }

    if (showScanSource) {
        ScanSourceSheet(
            onCamera = {
                showScanSource = false
                var uriString: String? = null
                var launchRegistered = false
                try {
                    val uri = ReceiptImageLoader.newCameraUri(context)
                    uriString = uri.toString()
                    launchRegistered = scanViewModel.beginCameraLaunch(session, uriString)
                    if (launchRegistered) {
                        takePicture.launch(uri)
                    } else {
                        localScanError = MSG_CAMERA_FAILED
                    }
                } catch (e: ActivityNotFoundException) {
                    if (launchRegistered) scanViewModel.abortCameraLaunch()
                    else uriString?.let { ReceiptImageLoader.deleteCameraFile(context, it) }
                    localScanError = MSG_NO_CAMERA
                } catch (e: RuntimeException) {
                    if (launchRegistered) scanViewModel.abortCameraLaunch()
                    else uriString?.let { ReceiptImageLoader.deleteCameraFile(context, it) }
                    localScanError = MSG_CAMERA_FAILED
                }
            },
            onGallery = {
                showScanSource = false
                if (scanViewModel.beginGalleryLaunch(session)) {
                    try {
                        pickImage.launch(
                            android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                                type = "image/*"
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                if (android.os.Build.VERSION.SDK_INT >= 26) {
                                    putExtra(
                                        android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                                        android.net.Uri.parse("content://com.android.providers.media.documents/root/images_root")
                                    )
                                }
                            }
                        )
                    } catch (e: RuntimeException) {
                        scanViewModel.abortGalleryLaunch()
                        localScanError = MSG_CAMERA_FAILED
                    }
                } else {
                    localScanError = MSG_CAMERA_FAILED
                }
            },
            onDismiss = { showScanSource = false },
        )
    }

    when (val scan = scanState) {
        is ReceiptScanState.Scanning -> ScanProgressDialog(onCancel = scanViewModel::cancel)
        is ReceiptScanState.Scanned -> {
            if (ready != null && formTarget == null) {
                LaunchedEffect(scan, ready) {
                    val latest = TransactionListState.visibleFor(viewModel.listState.value, session)
                        as? TransactionListState.Ready ?: return@LaunchedEffect
                    val duplicate = com.example.moneytracker.domain.ReceiptDuplicateCheck.find(
                        latest.items, scan.receipt, zoneId,
                    )
                    if (duplicate != null) {
                        scanPrefill = null
                        duplicateReceiptId = duplicate.id
                    } else {
                        scanPrefill = scan.receipt
                        formTarget = NEW_FROM_SCAN
                    }
                    scanViewModel.consume(session)
                }
            }
        }
        is ReceiptScanState.Failed -> ScanErrorDialog(
            message = scan.error.message,
            onRetry = {
                scanViewModel.consume(session)
                showScanSource = true
            },
            onManual = {
                scanViewModel.consume(session)
                formTarget = NEW_TRANSACTION
            },
            onDismiss = { scanViewModel.consume(session) },
        )
        ReceiptScanState.Idle -> Unit
    }
    duplicateReceiptId?.let { duplicateId ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { duplicateReceiptId = null },
            containerColor = AppColors.CardWhite,
            title = { Text("Struk sudah tercatat", color = AppColors.DarkNavy, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    com.example.moneytracker.domain.ReceiptDuplicateCheck.MESSAGE,
                    color = AppColors.DarkNavy,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    duplicateReceiptId = null
                    if (ready?.items?.any { it.id == duplicateId } == true) {
                        scanPrefill = null
                        receiptHistoryTarget = duplicateId
                    }
                }) { Text("Lihat Transaksi", color = AppColors.SlateBlue) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { duplicateReceiptId = null }) {
                    Text("Tutup", color = AppColors.DarkNavy)
                }
            },
        )
    }
    localScanError?.let { message ->
        ScanErrorDialog(
            message = message,
            onRetry = {
                localScanError = null
                showScanSource = true
            },
            onManual = {
                localScanError = null
                formTarget = NEW_TRANSACTION
            },
            onDismiss = { localScanError = null },
        )
    }

    val deleteId = deleteTargetId
    if (deleteId != null) {
        val item = ready?.items?.firstOrNull { it.id == deleteId }
        if (ready == null || item == null) {
            LaunchedEffect(deleteId) { deleteTargetId = null }
        } else {
            DeleteTransactionDialog(
                title = item.title,
                isBusy = isSaving,
                onConfirm = {
                    deleteTargetId = null
                    viewModel.deleteTransaction(ready.owner, item.id)
                },
                onDismiss = { deleteTargetId = null },
            )
        }
    }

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
 * SATU LazyColumn untuk dashboard + seluruh riwayat. Filter adalah lokal,
 * hanya dibaca dari listener pada [ready]. Saldo dan grafik SELALU memakai
 * daftar lengkap tanpa filter. UID+sessionId me-reset pilihan ke Semua.
 */
@Composable
private fun DashboardContent(
    ready: TransactionListState.Ready,
    zoneId: ZoneId,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    receiptHistoryTarget: String? = null,
    onReceiptHistoryHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Default selalu ALL; hasil cache kosong tidak bisa mengunci pilihan awal.
    var period by rememberSaveable(ready.owner, stateSaver = historyPeriodSaver) {
        mutableStateOf<HistoryPeriod>(HistoryPeriod.All)
    }
    var isPickerVisible by rememberSaveable(ready.owner) { mutableStateOf(false) }
    var selectedHistoryCategory by rememberSaveable(ready.owner) { mutableStateOf<String?>(null) }
    var showCategoryPicker by rememberSaveable(ready.owner) { mutableStateOf(false) }
    val historyCategoryOptions = remember(ready.items) {
        com.example.moneytracker.domain.HistoryCategoryFilter.options(ready.items)
    }
    val newestMonth = ready.monthlyGroups.maxByOrNull { it.yearMonth }?.yearMonth
        ?: YearMonth.now(zoneId)

    // MonthlyTransactionGroup yang sudah dihitung TransactionCalculator.
    // Tidak membuat query Firestore saat pilihan diganti.
    val visibleGroups = remember(ready.monthlyGroups, period, zoneId, selectedHistoryCategory) {
        ready.monthlyGroups.asSequence()
            .filter { HistoryPeriodLogic.includesMonth(period, it.yearMonth) }
            .sortedByDescending { it.yearMonth }
            .map { group -> group to HistoryPeriodLogic.filter(group.transactions, period, zoneId)
                .filter { com.example.moneytracker.domain.HistoryCategoryFilter.matches(it, selectedHistoryCategory) } }
            .filter { (_, items) -> items.isNotEmpty() }
            .toList()
    }
    val visibleCount = visibleGroups.sumOf { it.second.size }
    val historyListState = androidx.compose.foundation.lazy.rememberLazyListState()
    var highlightedReceiptId by remember(ready.owner) { mutableStateOf<String?>(null) }

    LaunchedEffect(receiptHistoryTarget, period, selectedHistoryCategory, visibleGroups) {
        val target = receiptHistoryTarget ?: return@LaunchedEffect
        if (ready.items.none { it.id == target }) {
            onReceiptHistoryHandled()
            return@LaunchedEffect
        }
        if (period != HistoryPeriod.All || selectedHistoryCategory != null) {
            period = HistoryPeriod.All
            selectedHistoryCategory = null
            return@LaunchedEffect
        }
        isPickerVisible = false
        showCategoryPicker = false
        // Prefix: balance, chart, optional sync/skipped, history header, modes, category.
        var index = 5 + (if (ready.isFromCache || ready.hasUnconfirmedChanges) 1 else 0) +
            (if (ready.skipped.isNotEmpty()) 1 else 0)
        for ((_, transactions) in visibleGroups) {
            index += 1 // month header
            val offset = transactions.indexOfFirst { it.id == target }
            if (offset >= 0) {
                highlightedReceiptId = target
                historyListState.scrollToItem(index + offset)
                onReceiptHistoryHandled()
                return@LaunchedEffect
            }
            index += transactions.size
        }
        onReceiptHistoryHandled()
    }
    LaunchedEffect(highlightedReceiptId) {
        if (highlightedReceiptId != null) {
            kotlinx.coroutines.delay(6000L)
            highlightedReceiptId = null
        }
    }

    // FIX_EMPTY_DASHBOARD_CAT: dedicated non-scrolling layout for normal empty history.
    if (ready.items.isEmpty() && !ready.isFromCache &&
        !ready.hasUnconfirmedChanges && ready.skipped.isEmpty()) {
        androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize()) {
            val roomy = maxHeight >= 510.dp
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            BalanceCard(ready.summary, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
            HistoryHeader(visibleCount, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp))
                if (roomy) {
            HistoryModeBar(
                period = period,
                onAll = { period = HistoryPeriod.All; selectedHistoryCategory = null },
                onChoosePeriod = { isPickerVisible = true },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            )
            HistoryCategoryBar(
                selected = selectedHistoryCategory,
                onOpen = { showCategoryPicker = true },
                onClear = { selectedHistoryCategory = null },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            )
                }
                Text(
                    text = "Belum ada transaksi.\nTekan tombol + untuk menambah.",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    color = AppColors.DarkNavy.copy(alpha = 0.72f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontSize = 13.sp,
                )
                androidx.compose.foundation.layout.BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    val catSize = minOf(
                        240.dp,
                        (maxWidth - 78.dp).coerceAtLeast(0.dp),
                        (maxHeight - 32.dp).coerceAtLeast(0.dp),
                    )
                    if (catSize > 0.dp) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.example.moneytracker.R.drawable.cat_pointing),
                            contentDescription = null,
                            modifier = Modifier.padding(end = 78.dp, bottom = 32.dp).size(catSize),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                    }
                }
            }
        }
    } else
    LazyColumn(
        state = historyListState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item(key = "balance") {
            BalanceCard(ready.summary, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
        }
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
            HistoryHeader(visibleCount, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp))
        }
        item(key = "history-modes") {
            HistoryModeBar(
                period = period,
                onAll = { period = HistoryPeriod.All; selectedHistoryCategory = null },
                onChoosePeriod = { isPickerVisible = true },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            )
        }
        item(key = "history-category-filter") {
            HistoryCategoryBar(
                selected = selectedHistoryCategory,
                onOpen = { showCategoryPicker = true },
                onClear = { selectedHistoryCategory = null },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            )
        }
        if (period != HistoryPeriod.All) {
            item(key = "history-period") {
                HistoryActivePeriodBar(
                    period = period,
                    onPrevMonth = {
                        val month = (period as? HistoryPeriod.Month)?.value
                        if (month != null && month > YearMonth.of(1, 1)) period = HistoryPeriod.Month(month.minusMonths(1))
                    },
                    onNextMonth = {
                        val month = (period as? HistoryPeriod.Month)?.value
                        if (month != null && month < YearMonth.of(9999, 12)) period = HistoryPeriod.Month(month.plusMonths(1))
                    },
                    onClear = { period = HistoryPeriod.All },
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                )
            }
        }
        if (visibleCount == 0) {
            if (period is HistoryPeriod.Month || period is HistoryPeriod.Date) {
                // Tanggal tanpa transaksi tidak berarti seluruh bulan kosong.
                val monthGroup = ready.monthlyGroups.firstOrNull {
                    HistoryPeriodLogic.includesMonth(period, it.yearMonth)
                }
                item(key = "empty-month-summary") {
                    if (monthGroup != null) {
                        MonthHeader(
                            monthGroup,
                            Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
                        )
                    } else {
                        EmptyMonthSummary(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
                    }
                }
            }
            item(key = "empty") {
                if (ready.items.isEmpty()) EmptyHistory()
                else if (selectedHistoryCategory != null) Text(
                    "Tidak ada transaksi untuk kategori dan periode yang dipilih.",
                    modifier = Modifier.padding(20.dp), color = AppColors.DarkNavy, fontSize = 13.sp,
                )
                else EmptyHistoryPeriod(period, Modifier.padding(horizontal = 20.dp))
            }
        } else {
            visibleGroups.forEach { (group, transactions) ->
                item(key = "month-${group.yearMonth}", contentType = "month") {
                    MonthHeader(group, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp))
                }
                items(transactions, key = { "tx-${it.id}" }, contentType = { "transaction" }) { transaction ->
                    FullDateTransactionTile(
                        transaction = transaction,
                        zoneId = zoneId,
                        onClick = { onEdit(transaction.id) },
                        onLongClick = { onDelete(transaction.id) },
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
                            .then(
                                if (highlightedReceiptId == transaction.id) Modifier.border(
                                    2.dp, AppColors.SlateBlue,
                                    androidx.compose.foundation.shape.RoundedCornerShape(
                                        com.example.moneytracker.ui.theme.AppRadius.Card,
                                    ),
                                ) else Modifier,
                            ),
                    )
                }
            }
        }
    }
    if (showCategoryPicker) {
        HistoryCategoryPicker(
            options = historyCategoryOptions,
            selected = selectedHistoryCategory,
            onSelect = { selectedHistoryCategory = it; showCategoryPicker = false },
            onDismiss = { showCategoryPicker = false },
        )
    }
    if (isPickerVisible) {
        HistoryPeriodPicker(
            initial = period,
            latestMonth = newestMonth,
            availableYears = ready.monthlyGroups.map { it.yearMonth.year } + YearMonth.now(zoneId).year,
            zoneId = zoneId,
            onApply = {
                period = it
                isPickerVisible = false
            },
            onDismiss = { isPickerVisible = false },
        )
    }
}
