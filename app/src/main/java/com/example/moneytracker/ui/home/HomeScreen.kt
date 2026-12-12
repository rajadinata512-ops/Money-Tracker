package com.example.moneytracker.ui.home

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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

/** Penanda form; tidak mungkin sama dengan ID transaksi Firestore normal. */
private const val NEW_TRANSACTION = "__new__"
private const val NEW_FROM_SCAN = "__scan__"
private const val MSG_NO_CAMERA = "Aplikasi kamera tidak ditemukan. Pilih foto dari galeri, atau isi transaksi secara manual."
private const val MSG_CAMERA_FAILED = "Kamera tidak bisa dibuka. Coba lagi, pilih foto dari galeri, atau isi transaksi secara manual."

/**
 * Dashboard asli Tahap 5–9 dipertahankan. Perubahan Tahap 10 hanya pada
 * ikatan ActivityResult kamera/galeri ke SessionKey pada waktu LAUNCH.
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
    val context = LocalContext.current

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        // Jangan gunakan `session` dari komposisi saat callback diterima.
        // VM memakai UID+sessionId+processNonce dari SavedStateHandle saat launch.
        scanViewModel.completeCameraLaunch(saved)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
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
                    ) { Icon(Icons.Outlined.DocumentScanner, contentDescription = "Scan Struk") }
                    Spacer(Modifier.height(14.dp))
                    FloatingActionButton(
                        onClick = { formTarget = NEW_TRANSACTION },
                        containerColor = AppColors.SlateBlue,
                        contentColor = AppColors.White,
                    ) { Icon(Icons.Rounded.Add, contentDescription = "Tambah Transaksi") }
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
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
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
                LaunchedEffect(scan) {
                    scanPrefill = scan.receipt
                    formTarget = NEW_FROM_SCAN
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

/** Riwayat satu LazyColumn, kartu grafik dan indikator tetap memakai komponen lama. */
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
        contentPadding = PaddingValues(bottom = 160.dp),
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
