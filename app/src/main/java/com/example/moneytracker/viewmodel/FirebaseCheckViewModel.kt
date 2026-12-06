package com.example.moneytracker.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.moneytracker.MoneyTrackerApplication
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.repository.AuthRepository
import com.example.moneytracker.data.repository.FirebaseDiagnosticsRepository
import com.example.moneytracker.data.repository.FirestoreReadReport
import com.example.moneytracker.utils.FirebaseErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Status satu pemeriksaan pada layar uji. */
sealed interface CheckStatus {
    data object Idle : CheckStatus
    data object Running : CheckStatus
    data class Success(val message: String) : CheckStatus
    data class Failure(val message: String) : CheckStatus
}

/** Seluruh isi layar pemeriksaan Firebase dalam satu objek immutable. */
data class FirebaseCheckUiState(
    val projectId: String,
    val appId: String,
    val packageName: String,
    val sessionLoaded: Boolean = false,
    val session: SessionUser? = null,
    val authStatus: CheckStatus = CheckStatus.Idle,
    val firestoreStatus: CheckStatus = CheckStatus.Idle,
)

/**
 * ViewModel layar pemeriksaan Firebase Tahap 2 (MVVM):
 * UI hanya membaca [uiState] dan memanggil fungsi publik; semua akses
 * Firebase lewat repository. Dihapus bersama layarnya di Tahap 3.
 */
class FirebaseCheckViewModel(
    private val authRepository: AuthRepository,
    private val diagnosticsRepository: FirebaseDiagnosticsRepository,
    packageName: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        diagnosticsRepository.projectInfo().let { project ->
            FirebaseCheckUiState(
                projectId = project.projectId,
                appId = project.appId,
                packageName = packageName,
            )
        },
    )
    val uiState: StateFlow<FirebaseCheckUiState> = _uiState.asStateFlow()

    init {
        // Sesi login dipantau real-time: jika login tamu berhasil, kartu
        // Authentication langsung berubah tanpa perlu muat ulang.
        viewModelScope.launch {
            authRepository.observeSession().collect { user ->
                _uiState.update { it.copy(sessionLoaded = true, session = user) }
            }
        }
    }

    /**
     * Uji Firebase Authentication dengan login tamu (anonymous).
     * Tidak membuat akun baru bila sudah ada sesi, supaya pengujian berulang
     * tidak menumpuk akun tamu di Firebase.
     */
    fun testGuestSignIn() {
        val state = _uiState.value
        if (state.authStatus is CheckStatus.Running) return
        if (state.session != null) {
            _uiState.update {
                it.copy(authStatus = CheckStatus.Success("Sesi login sudah ada. Tidak perlu membuat akun tamu baru."))
            }
            return
        }
        _uiState.update { it.copy(authStatus = CheckStatus.Running) }
        viewModelScope.launch {
            val status = runCheck {
                authRepository.signInAnonymously()
                "Berhasil masuk sebagai tamu. Firebase Authentication terhubung."
            }
            _uiState.update { it.copy(authStatus = status) }
        }
    }

    /** Uji baca Firestore dari server untuk folder milik pengguna yang login. */
    fun testFirestoreRead() {
        val state = _uiState.value
        if (state.firestoreStatus is CheckStatus.Running) return
        val uid = state.session?.uid
        if (uid == null) {
            _uiState.update {
                it.copy(firestoreStatus = CheckStatus.Failure("Lakukan uji Authentication dulu (perlu sesi login)."))
            }
            return
        }
        _uiState.update { it.copy(firestoreStatus = CheckStatus.Running) }
        viewModelScope.launch {
            val status = runCheck { describe(diagnosticsRepository.readOwnTransactionsFromServer(uid)) }
            _uiState.update { it.copy(firestoreStatus = status) }
        }
    }

    /**
     * Menjalankan satu pemeriksaan dengan batas waktu [CHECK_TIMEOUT_MS].
     * CancellationException dilempar ulang (aturan coroutine: pembatalan
     * tidak boleh "ditelan"); error lain diterjemahkan ke Bahasa Indonesia.
     */
    private suspend fun runCheck(block: suspend () -> String): CheckStatus = try {
        val message = withTimeoutOrNull(CHECK_TIMEOUT_MS) { block() }
        if (message == null) {
            CheckStatus.Failure("Waktu tunggu habis. Periksa koneksi internet lalu coba lagi.")
        } else {
            CheckStatus.Success(message)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CheckStatus.Failure(FirebaseErrorMapper.fromThrowable(e))
    }

    private fun describe(report: FirestoreReadReport): String {
        if (report.documentCount == 0) {
            return "Terhubung ke server Firestore dan izin baca diterima. " +
                "Belum ada transaksi di ${report.path} (normal untuk akun tamu baru)."
        }
        val incompatible = report.documentCount - report.compatibleCount
        return buildString {
            append("Terhubung ke server Firestore. ")
            append("Terbaca ${report.documentCount} dokumen (dibatasi maks ${report.limit}). ")
            append("Sesuai struktur Flutter lama: ${report.compatibleCount}. ")
            if (report.missingCategoryCount > 0) {
                append("Tanpa field category (akan tampil sebagai \"Lainnya\"): ${report.missingCategoryCount}. ")
            }
            if (incompatible > 0) {
                append("Tidak sesuai struktur: $incompatible — laporkan ke tahap berikutnya.")
            }
        }.trim()
    }

    companion object {
        /**
         * 15 detik: batas tunggu wajar untuk satu permintaan jaringan.
         * Tanpa batas ini, saat sinyal buruk tombol bisa berputar terus.
         */
        private const val CHECK_TIMEOUT_MS = 15_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MoneyTrackerApplication
                FirebaseCheckViewModel(
                    authRepository = app.container.authRepository,
                    diagnosticsRepository = app.container.firebaseDiagnosticsRepository,
                    packageName = app.packageName,
                )
            }
        }
    }
}
