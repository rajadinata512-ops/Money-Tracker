package com.example.moneytracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.ui.auth.ForgotPasswordDialog
import com.example.moneytracker.ui.auth.GuestSwitchDialog
import com.example.moneytracker.ui.auth.LoginScreen
import com.example.moneytracker.ui.auth.PendingGuestTransferDialog
import com.example.moneytracker.ui.components.AppSnackbarHost
import com.example.moneytracker.ui.components.AppSnackbarVisuals
import com.example.moneytracker.ui.home.HomeScreen
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.viewmodel.AuthState
import com.example.moneytracker.viewmodel.AuthUiState
import com.example.moneytracker.viewmodel.AuthViewModel
import com.example.moneytracker.viewmodel.BusyAction
import com.example.moneytracker.viewmodel.PendingWriteStatus
import com.example.moneytracker.viewmodel.ReceiptScanViewModel
import com.example.moneytracker.viewmodel.TransactionListState
import com.example.moneytracker.viewmodel.TransactionViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * Root aplikasi + gerbang autentikasi (padanan `_AuthGate` di `main.dart`).
 *
 * Navigasi ditentukan oleh [AuthState] (tanpa Navigation Compose):
 * - Loading   -> layar spinner (tidak ada "kedip" halaman Login, bug B03).
 * - LoggedOut -> LoginScreen (lengkap dengan tombol Tamu).
 * - LoggedIn  -> HomeScreen (dashboard Tahap 5); pengguna TAMU bisa membuka
 *                LoginScreen di atasnya (tombol kembali / Back menutupnya).
 *                Info akun & Keluar ada di lembar Akun (ikon profil).
 *
 * Semua Snackbar dan dialog autentikasi dipasang di sini supaya tetap
 * tampil walau layar di bawahnya berganti.
 */
@Composable
fun MoneyTrackerApp(
    viewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory),
    transactionViewModel: TransactionViewModel = viewModel(factory = TransactionViewModel.Factory),
    receiptScanViewModel: ReceiptScanViewModel = viewModel(factory = ReceiptScanViewModel.Factory),
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // Context di dalam setContent = Activity; dibutuhkan lembar pilih akun Google.
    val activityContext = LocalContext.current

    val pendingWrites by transactionViewModel.pendingWrites.collectAsStateWithLifecycle()
    val transactionList by transactionViewModel.listState.collectAsStateWithLifecycle()
    val isSyncingPending by transactionViewModel.isSyncingPending.collectAsStateWithLifecycle()
    // Identitas SESI (UID + nomor sesi): keluar lalu masuk lagi ke akun yang
    // sama dianggap sesi baru, jadi Snackbar sesi lama tetap ditutup.
    val currentSession = (authState as? AuthState.LoggedIn)?.user?.sessionKey

    // ReceiptScanViewModel berlangganan langsung authRepository.session.
    // Callback ActivityResult tidak menunggu recomposition untuk mengetahui logout.

    // Pesan dari kedua ViewModel -> satu Snackbar. Hanya ADA SATU slot: pesan
    // baru membatalkan pesan sebelumnya (yang tampil maupun yang masih antre),
    // jadi tidak ada antrean Snackbar lama yang bisa "menyusul" ke akun lain.
    // Pesan transaksi membawa UID pemiliknya (sudah disaring di ViewModel);
    // pesan autentikasi tidak punya pemilik (null).
    val latestSession by rememberUpdatedState(currentSession)
    val snackbarSlot = remember { SnackbarSlot() }
    LaunchedEffect(viewModel, transactionViewModel) {
        merge(
            viewModel.messages.map { AppSnackbarVisuals(it.text, it.kind, ownerUid = null) },
            transactionViewModel.messages.map {
                AppSnackbarVisuals(it.message.text, it.message.kind, ownerUid = it.ownerUid, ownerSessionId = it.sessionId)
            },
        ).collect { visuals ->
            // Lapisan pengaman kedua: pesan milik sesi lain dibuang.
            if (!visuals.belongsTo(latestSession)) return@collect
            snackbarSlot.job?.cancel()
            snackbarSlot.visuals = visuals
            // Membatalkan showSnackbar = Snackbar langsung ditutup (finally di SnackbarHostState).
            snackbarSlot.job = launch { snackbarHostState.showSnackbar(visuals) }
        }
    }

    // Saat sesi berganti/logout, Snackbar transaksi milik sesi lain ditutup.
    // Snackbar autentikasi (mis. "Berhasil masuk.") tidak disentuh.
    LaunchedEffect(currentSession) {
        val shown = snackbarSlot.visuals
        if (shown != null && !shown.belongsTo(currentSession)) {
            snackbarSlot.job?.cancel()
            snackbarSlot.job = null
            snackbarSlot.visuals = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (val state = authState) {
            AuthState.Loading -> LoadingScreen()

            AuthState.LoggedOut -> LoginScreen(
                busy = uiState.busy,
                isGuestUpgrade = false,
                startInRegisterMode = false,
                onSubmit = viewModel::submitEmailForm,
                onGoogleClick = { viewModel.signInWithGoogle(activityContext) },
                onGuestClick = viewModel::continueAsGuest,
                onForgotPasswordClick = viewModel::openForgotPassword,
                onBack = null,
            )

            is AuthState.LoggedIn -> LoggedInContent(
                user = state.user,
                uiState = uiState,
                viewModel = viewModel,
                transactionViewModel = transactionViewModel,
                receiptScanViewModel = receiptScanViewModel,
                pendingWrites = pendingWrites,
                isSyncingPending = isSyncingPending,
                onGoogleClick = { viewModel.signInWithGoogle(activityContext) },
            )
        }

        AppSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(8.dp),
        )
    }

    uiState.forgotPasswordEmail?.let { initialEmail ->
        ForgotPasswordDialog(
            initialEmail = initialEmail,
            isSending = uiState.busy == BusyAction.RESET_PASSWORD,
            onSend = viewModel::sendPasswordReset,
            onDismiss = viewModel::dismissForgotPassword,
        )
    }

    uiState.pendingGuestSwitch?.let { request ->
        // Tahap 8: jumlah transaksi tamu = daftar dashboard akun tamu ini (null = belum termuat).
        val guestCount = (transactionList as? TransactionListState.Ready)
            ?.takeIf { it.owner == currentSession && it.owner?.uid == request.guestUid }
            ?.items?.size
        GuestSwitchDialog(
            targetLabel = request.targetLabel,
            onConfirm = { copy -> viewModel.confirmGuestSwitch(copyGuestData = copy) },
            onDismiss = viewModel::dismissGuestSwitch,
            guestUid = request.guestUid,
            guestTransactionCount = guestCount,
            copyAllowed = request.canCopySafely,
            pendingWrites = pendingWrites,
            isSyncingPending = isSyncingPending,
            onSyncPending = transactionViewModel::syncPendingWrites,
        )
    }

    uiState.pendingGuestTransfer?.let { transfer ->
        // Hanya untuk akun tujuan yang sedang login (disaring juga di ViewModel).
        if (transfer.targetUid == (authState as? AuthState.LoggedIn)?.user?.uid) {
            PendingGuestTransferDialog(
                transfer = transfer,
                isBusy = uiState.busy == BusyAction.GUEST_TRANSFER,
                onRetry = viewModel::retryGuestTransfer,
                onLater = viewModel::postponeGuestTransfer,
                onDiscard = viewModel::discardGuestTransfer,
            )
        }
    }
}

/**
 * Isi saat sudah login. `null` = halaman login untuk tamu tertutup;
 * `false` = terbuka mode Masuk; `true` = terbuka mode Daftar.
 * Di-key dengan SESI (UID + nomor sesi) supaya otomatis tertutup jika akun
 * berganti atau keluar lalu masuk lagi.
 */
@Composable
private fun LoggedInContent(
    user: SessionUser,
    uiState: AuthUiState,
    viewModel: AuthViewModel,
    transactionViewModel: TransactionViewModel,
    receiptScanViewModel: ReceiptScanViewModel,
    pendingWrites: PendingWriteStatus,
    isSyncingPending: Boolean,
    onGoogleClick: () -> Unit,
) {
    var guestLoginMode by rememberSaveable(user.sessionKey) { mutableStateOf<Boolean?>(null) }
    val registerMode = guestLoginMode
    // Halaman login hanya untuk tamu. Begitu akun tamu berhasil di-upgrade
    // (isAnonymous = false), kondisi ini false dan dashboard tampil lagi.
    val showGuestLogin = user.isAnonymous && registerMode != null

    BackHandler(enabled = showGuestLogin && uiState.busy == null) { guestLoginMode = null }

    if (showGuestLogin) {
        LoginScreen(
            busy = uiState.busy,
            isGuestUpgrade = true,
            startInRegisterMode = registerMode == true,
            onSubmit = viewModel::submitEmailForm,
            onGoogleClick = onGoogleClick,
            onGuestClick = {},
            onForgotPasswordClick = viewModel::openForgotPassword,
            onBack = { guestLoginMode = null },
        )
    } else {
        HomeScreen(
            user = user,
            viewModel = transactionViewModel,
            scanViewModel = receiptScanViewModel,
            isLoggingOut = uiState.busy == BusyAction.LOGOUT,
            isBusy = uiState.busy != null,
            pendingWrites = pendingWrites,
            isSyncingPending = isSyncingPending,
            onRegisterClick = { guestLoginMode = true },
            onLoginClick = { guestLoginMode = false },
            onLogoutConfirmed = viewModel::signOut,
            accountExtraContent = {
                if (!user.isAnonymous) {
                    // Tahap 8: pengguna dapat membuka kembali pemulihan yang
                    // dipilih "Nanti" tanpa harus restart aplikasi.
                    var showManualRecoveryResult by remember(user.sessionKey) { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = {
                            showManualRecoveryResult = true
                            viewModel.checkPendingTransfer()
                        },
                        enabled = uiState.busy == null && !uiState.manualRecoveryChecking,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(
                            if (uiState.manualRecoveryChecking) "Memeriksa Pemulihan..."
                            else if (uiState.pendingGuestTransfer != null) "Selesaikan Transfer"
                            else "Periksa Pemulihan Transaksi",
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (showManualRecoveryResult && !uiState.manualRecoveryChecking) {
                        uiState.manualRecoveryMessage?.let { result ->
                            val isEmpty = result.text.startsWith(
                                "Tidak ada transaksi yang dipulihkan."
                            )

                            val statusColor = when {
                                result.kind == com.example.moneytracker.viewmodel.MessageKind.ERROR ->
                                    AppColors.Expense
                                isEmpty || result.kind == com.example.moneytracker.viewmodel.MessageKind.SUCCESS ->
                                    AppColors.Income
                                else -> AppColors.SlateBlue
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                color = statusColor.copy(alpha = 0.14f),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    statusColor.copy(alpha = 0.25f)
                                ),
                            ) {
                                Text(
                                    text = if (isEmpty)
                                        "Tidak ada transaksi yang dipulihkan."
                                    else result.text,
                                    modifier = Modifier.padding(14.dp),
                                    color = androidx.compose.ui.graphics.lerp(
                                        statusColor,
                                        AppColors.DarkNavy,
                                        0.40f
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                    lineHeight = 20.sp,
                                )
                            }
                        }
                    }
                }
                // Panel diagnostik tidak dipasang di profil, termasuk build debug.
                // Kode source set debug/release dan seluruh unit test tetap ada.
            },
        )
    }
}

@Composable
private fun LoadingScreen() {
    Surface(Modifier.fillMaxSize(), color = AppColors.OffWhite) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = AppColors.SlateBlue)
                Spacer(Modifier.height(16.dp))
                Text("Menyiapkan sesi…", color = AppColors.DarkNavy.copy(alpha = 0.85f), fontSize = 13.sp)
            }
        }
    }
}

/** Satu-satunya Snackbar yang sedang tampil/antre beserta pemiliknya. */
private class SnackbarSlot {
    var job: Job? = null
    var visuals: AppSnackbarVisuals? = null
}
