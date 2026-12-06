package com.example.moneytracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.ui.auth.ForgotPasswordDialog
import com.example.moneytracker.ui.auth.GuestSwitchDialog
import com.example.moneytracker.ui.auth.LoginScreen
import com.example.moneytracker.ui.components.AppSnackbarHost
import com.example.moneytracker.ui.components.AppSnackbarVisuals
import com.example.moneytracker.ui.home.HomePlaceholderScreen
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.viewmodel.AuthState
import com.example.moneytracker.viewmodel.AuthUiState
import com.example.moneytracker.viewmodel.AuthViewModel
import com.example.moneytracker.viewmodel.BusyAction
import kotlinx.coroutines.launch

/**
 * Root aplikasi + gerbang autentikasi (padanan `_AuthGate` di `main.dart`).
 *
 * Navigasi ditentukan oleh [AuthState] (tanpa Navigation Compose):
 * - Loading   -> layar spinner (tidak ada "kedip" halaman Login, bug B03).
 * - LoggedOut -> LoginScreen (lengkap dengan tombol Tamu).
 * - LoggedIn  -> HomePlaceholderScreen; pengguna TAMU bisa membuka
 *                LoginScreen di atasnya (tombol kembali / Back menutupnya).
 *
 * Semua Snackbar dan dialog autentikasi dipasang di sini supaya tetap
 * tampil walau layar di bawahnya berganti.
 */
@Composable
fun MoneyTrackerApp(viewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory)) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // Context di dalam setContent = Activity; dibutuhkan lembar pilih akun Google.
    val activityContext = LocalContext.current

    // Pesan dari ViewModel -> Snackbar. Pesan baru menggantikan pesan lama.
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            launch { snackbarHostState.showSnackbar(AppSnackbarVisuals(message.text, message.kind)) }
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
        GuestSwitchDialog(
            targetLabel = request.targetLabel,
            onConfirm = viewModel::confirmGuestSwitch,
            onDismiss = viewModel::dismissGuestSwitch,
        )
    }
}

/**
 * Isi saat sudah login. `null` = halaman login untuk tamu tertutup;
 * `false` = terbuka mode Masuk; `true` = terbuka mode Daftar.
 * Di-key dengan UID supaya otomatis tertutup jika akun berganti.
 */
@Composable
private fun LoggedInContent(
    user: SessionUser,
    uiState: AuthUiState,
    viewModel: AuthViewModel,
    onGoogleClick: () -> Unit,
) {
    var guestLoginMode by rememberSaveable(user.uid) { mutableStateOf<Boolean?>(null) }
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
        HomePlaceholderScreen(
            user = user,
            isLoggingOut = uiState.busy == BusyAction.LOGOUT,
            isBusy = uiState.busy != null,
            onRegisterClick = { guestLoginMode = true },
            onLoginClick = { guestLoginMode = false },
            onLogoutConfirmed = viewModel::signOut,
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
                Text("Menyiapkan sesi…", color = AppColors.DarkNavy.copy(alpha = 0.6f), fontSize = 13.sp)
            }
        }
    }
}
