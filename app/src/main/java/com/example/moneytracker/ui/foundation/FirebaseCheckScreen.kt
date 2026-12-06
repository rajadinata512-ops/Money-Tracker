package com.example.moneytracker.ui.foundation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.remote.FirestorePaths
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.viewmodel.CheckStatus
import com.example.moneytracker.viewmodel.FirebaseCheckUiState
import com.example.moneytracker.viewmodel.FirebaseCheckViewModel

/**
 * LAYAR SEMENTARA TAHAP 2 — pemeriksaan koneksi Firebase yang sebenarnya.
 *
 * 1. Konfigurasi : project ID & app ID terbaca dari google-services.json.
 * 2. Authentication : status sesi real-time + uji login tamu.
 * 3. Firestore : uji BACA dari server pada `users/{uid}/transactions`.
 *
 * Tidak ada data yang ditulis ke Firestore. Layar ini diganti oleh layar
 * Login/Dashboard sungguhan pada Tahap 3.
 */
@Composable
fun FirebaseCheckScreen(
    modifier: Modifier = Modifier,
    viewModel: FirebaseCheckViewModel = viewModel(factory = FirebaseCheckViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    FirebaseCheckContent(
        state = state,
        onTestAuth = viewModel::testGuestSignIn,
        onTestFirestore = viewModel::testFirestoreRead,
        modifier = modifier,
    )
}

@Composable
private fun FirebaseCheckContent(
    state: FirebaseCheckUiState,
    onTestAuth: () -> Unit,
    onTestFirestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AppColors.OffWhite,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text("Money Tracker", color = AppColors.DarkNavy, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Pemeriksaan koneksi Firebase Tahap 2 (layar sementara)",
                    color = AppColors.DarkNavy.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                )
            }

            CheckCard(title = "1. Konfigurasi Firebase") {
                InfoRow("Project ID", state.projectId.ifBlank { "(kosong — periksa google-services.json)" })
                InfoRow("App ID", state.appId)
                InfoRow("Package", state.packageName)
                StatusMessage(
                    if (state.projectId.isNotBlank()) {
                        CheckStatus.Success("google-services.json terbaca dan Firebase terinisialisasi.")
                    } else {
                        CheckStatus.Failure("Project ID kosong. Unduh ulang google-services.json.")
                    }
                )
            }

            CheckCard(title = "2. Firebase Authentication") {
                InfoRow("Sesi", sessionLabel(state.sessionLoaded, state.session))
                Hint("Tombol ini membuat 1 akun tamu di Firebase Authentication bila belum ada sesi. Tidak ada data yang ditulis ke Firestore.")
                CheckButton(
                    label = "Uji masuk sebagai tamu",
                    running = state.authStatus is CheckStatus.Running,
                    onClick = onTestAuth,
                )
                StatusMessage(state.authStatus)
            }

            CheckCard(title = "3. Cloud Firestore") {
                InfoRow(
                    "Path",
                    state.session?.let { FirestorePaths.transactionsPath(shortUid(it.uid)) }
                        ?: "${FirestorePaths.USERS}/{uid}/${FirestorePaths.TRANSACTIONS}",
                )
                Hint("Hanya MEMBACA dari server (read-only). Tidak ada data yang ditulis, diubah, atau dihapus.")
                CheckButton(
                    label = "Uji baca dari server",
                    running = state.firestoreStatus is CheckStatus.Running,
                    enabled = state.session != null,
                    onClick = onTestFirestore,
                )
                StatusMessage(state.firestoreStatus)
            }
        }
    }
}

/** UID dipendekkan (6 karakter awal…4 akhir) agar aman di-screenshot. */
private fun shortUid(uid: String): String =
    if (uid.length <= 10) uid else "${uid.take(6)}…${uid.takeLast(4)}"

private fun sessionLabel(loaded: Boolean, session: SessionUser?): String = when {
    !loaded -> "Memeriksa sesi…"
    session == null -> "Belum ada sesi login"
    session.isAnonymous -> "Tamu (anonymous) · UID ${shortUid(session.uid)}"
    else -> "Email ${session.email ?: "-"} · UID ${shortUid(session.uid)}"
}

@Composable
private fun CheckCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(AppRadius.Card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardWhite)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.3f), shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, color = AppColors.DarkNavy, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, color = AppColors.DarkNavy.copy(alpha = 0.55f), fontSize = 12.sp)
        Text(value, color = AppColors.DarkNavy, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = AppColors.DarkNavy.copy(alpha = 0.6f), fontSize = 12.sp)
}

@Composable
private fun CheckButton(
    label: String,
    running: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !running,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(AppRadius.Button),
        colors = ButtonDefaults.buttonColors(
            containerColor = AppColors.SlateBlue,
            contentColor = Color.White,
            disabledContainerColor = AppColors.SlateBlue.copy(alpha = 0.4f),
            disabledContentColor = Color.White,
        ),
    ) {
        if (running) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Memeriksa…", fontWeight = FontWeight.SemiBold)
        } else {
            Text(label, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatusMessage(status: CheckStatus) {
    val (message, color, success) = when (status) {
        is CheckStatus.Success -> Triple(status.message, AppColors.Income, true)
        is CheckStatus.Failure -> Triple(status.message, AppColors.Expense, false)
        CheckStatus.Idle, CheckStatus.Running -> return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Field))
            .background(color.copy(alpha = 0.10f))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = if (success) Icons.Outlined.CloudDone else Icons.Outlined.ErrorOutline,
            contentDescription = if (success) "Berhasil" else "Gagal",
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(message, color = AppColors.DarkNavy, fontSize = 12.sp)
    }
}
