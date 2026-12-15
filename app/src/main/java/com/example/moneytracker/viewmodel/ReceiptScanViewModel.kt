package com.example.moneytracker.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.moneytracker.MoneyTrackerApplication
import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.model.SessionUser
import com.example.moneytracker.data.repository.ReceiptScanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ReceiptScanState {
    val owner: SessionKey?
    data object Idle : ReceiptScanState { override val owner: SessionKey? = null }
    data class Scanning(override val owner: SessionKey) : ReceiptScanState
    data class Scanned(override val owner: SessionKey, val receipt: ScannedReceipt) : ReceiptScanState
    data class Failed(override val owner: SessionKey, val error: ReceiptScanError) : ReceiptScanState

    companion object {
        fun visibleFor(state: ReceiptScanState, active: SessionKey?): ReceiptScanState =
            if (active != null && state.owner == active) state else Idle
    }
}

/**
 * Setiap scan dan hasil ActivityResult harus sesuai dengan SESI asal (UID + sessionId).
 * Register launch disimpan di SavedStateHandle sehingga callback setelah rotasi tetap
 * terikat pada SESI ASAL, tidak pada sesi terbaru di komposisi Compose.
 */
class ReceiptScanViewModel(
    private val scanner: ReceiptScanner,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val authSessions: StateFlow<SessionUser?>? = null,
    private val processNonce: String = PROCESS_NONCE,
) : ViewModel() {
    private val _state = MutableStateFlow<ReceiptScanState>(ReceiptScanState.Idle)
    val state: StateFlow<ReceiptScanState> = _state.asStateFlow()
    private var job: Job? = null

    // Sebelum ada sesi aktif, pemindaian selalu ditolak (fail-closed).
    private var activeSession: SessionKey? = authSessions?.value?.sessionKey

    /**
     * StateFlow Auth dibaca saat setiap aksi/callback (bukan hanya menunggu collector).
     * Ini menutup jendela kecil ketika logout sudah diterbitkan oleh AuthRepository
     * tetapi coroutine pengamat sesi di VM belum mendapat giliran berjalan.
     */
    private fun authoritativeSession(): SessionKey? {
        val latest = authSessions?.value?.sessionKey
        if (authSessions != null && latest != activeSession) resetFor(latest)
        return activeSession
    }

    init {
        // Sumber otoritatif adalah stream repository auth, BUKAN hanya SideEffect UI.
        authSessions?.let { sessions ->
            viewModelScope.launch {
                sessions.collect { user -> resetFor(user?.sessionKey) }
            }
        }
    }

    /** API lama dipertahankan, tetapi sekarang WAJIB mempunyai sesi aktif eksplisit. */
    fun scan(owner: SessionKey, imageUri: String): Boolean {
        if (owner != authoritativeSession()) {
            scanner.release(imageUri)
            return false
        }
        if (_state.value is ReceiptScanState.Scanning) {
            scanner.release(imageUri)
            return false
        }
        val scanning = ReceiptScanState.Scanning(owner)
        _state.value = scanning
        val newJob = viewModelScope.launch {
            val result = try {
                ReceiptScanState.Scanned(owner, scanner.scan(imageUri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReceiptScanException) {
                logReceiptDiagnostic(e, e.error)
                ReceiptScanState.Failed(owner, e.error)
            } catch (e: Exception) {
                logReceiptDiagnostic(e, ReceiptScanError.UNKNOWN)
                ReceiptScanState.Failed(owner, ReceiptScanError.UNKNOWN)
            }
            if (_state.value === scanning && owner == authoritativeSession()) {
                _state.value = result
            }
        }
        // Release foto tepat satu kali, juga ketika coroutine dibatalkan.
        newJob.invokeOnCompletion { scanner.release(imageUri) }
        job = newJob
        return true
    }

    /**
     * Dipanggil SEBELUM TakePicture.launch(). Foto belum dikirim ke Gemini.
     * Satu launcher hanya boleh memiliki satu request tertunda.
     */
    fun beginCameraLaunch(owner: SessionKey, uri: String): Boolean {
        if (owner != authoritativeSession() || savedStateHandle.get<String>(CAMERA_URI) != null) {
            scanner.release(uri)
            return false
        }
        saveLaunch(CAMERA, owner, uri)
        return true
    }

    /** Mengembalikan false ketika kamera dibatalkan atau callback sudah kedaluwarsa. */
    fun completeCameraLaunch(saved: Boolean): Boolean {
        val launch = takeLaunch(CAMERA) ?: return false
        if (!saved || !launch.isAuthorized(authoritativeSession(), processNonce)) {
            scanner.release(launch.uri)
            return false
        }
        return scan(launch.owner, launch.uri)
    }

    /** Jika TakePicture.launch() melempar error, file yang dialokasikan dibuang. */
    fun abortCameraLaunch() {
        takeLaunch(CAMERA)?.let { scanner.release(it.uri) }
    }

    fun beginGalleryLaunch(owner: SessionKey): Boolean {
        if (owner != authoritativeSession() || savedStateHandle.get<String>(GALLERY_UID) != null) return false
        saveLaunch(GALLERY, owner, "")
        return true
    }

    /** Galeri milik pengguna: release() tidak menghapus content URI pihak lain. */
    fun completeGalleryLaunch(uri: String?): Boolean {
        val launch = takeLaunch(GALLERY) ?: return false
        if (uri == null) return false
        if (!launch.isAuthorized(authoritativeSession(), processNonce)) {
            scanner.release(uri)
            return false
        }
        return scan(launch.owner, uri)
    }

    fun abortGalleryLaunch() { takeLaunch(GALLERY) }

    fun cancel() {
        job?.cancel()
        job = null
        if (_state.value is ReceiptScanState.Scanning) _state.value = ReceiptScanState.Idle
    }

    fun consume(owner: SessionKey) {
        val current = _state.value
        if (current !is ReceiptScanState.Scanning && current.owner == owner) {
            _state.value = ReceiptScanState.Idle
        }
    }

    /** Juga dipanggil oleh repository auth saat keluar (null) atau UID/sesi berubah. */
    fun resetFor(active: SessionKey?) {
        activeSession = active
        val current = _state.value
        if (current.owner != null && current.owner != active) {
            job?.cancel()
            job = null
            _state.value = ReceiptScanState.Idle
        }
        // Pending ActivityResult TIDAK diikat ke `active` yang baru.
        // Tetap simpan origin sampai callback bisa ditolak + file lama dirilis.
    }

    private data class PendingLaunch(
        val owner: SessionKey,
        val uri: String,
        val process: String,
    ) {
        fun isAuthorized(active: SessionKey?, nonce: String): Boolean =
            active != null && owner == active && process == nonce
    }

    private fun saveLaunch(prefix: String, owner: SessionKey, uri: String) {
        savedStateHandle["$prefix.uid"] = owner.uid
        savedStateHandle["$prefix.sid"] = owner.sessionId
        savedStateHandle["$prefix.process"] = processNonce
        savedStateHandle["$prefix.uri"] = uri
    }

    private fun takeLaunch(prefix: String): PendingLaunch? {
        val uri = savedStateHandle.get<String>("$prefix.uri")
        val uid = savedStateHandle.get<String>("$prefix.uid")
        val sid = savedStateHandle.get<Long>("$prefix.sid")
        val process = savedStateHandle.get<String>("$prefix.process")
        listOf("uid", "sid", "process", "uri").forEach { suffix ->
            savedStateHandle.remove<Any>("$prefix.$suffix")
        }
        if (uri == null || uid == null || sid == null || process == null) {
            // Record parsial: boleh membersihkan foto kamera milik aplikasi saja.
            if (prefix == CAMERA && uri != null) scanner.release(uri)
            return null
        }
        return PendingLaunch(SessionKey(uid, sid), uri, process)
    }

    companion object {
        private const val CAMERA = "camera"
        private const val GALLERY = "gallery"
        private const val CAMERA_URI = "camera.uri"
        private const val GALLERY_UID = "gallery.uid"
        // Berubah pada restart proses, namun stabil saat rotasi dalam proses yang sama.
        private val PROCESS_NONCE: String = UUID.randomUUID().toString()

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MoneyTrackerApplication
                ReceiptScanViewModel(
                    scanner = app.container.receiptScanner,
                    savedStateHandle = createSavedStateHandle(),
                    authSessions = app.container.authRepository.session,
                )
            }
        }
    }
}


private fun logReceiptDiagnostic(
    error: Throwable,
    category: ReceiptScanError,
) {
    runCatching {
        val serverMessages = generateSequence(error) { it.cause }
            .take(8)
            .map { it.message.orEmpty() }
            .joinToString("\n")

        val httpCodes = Regex(
            """(?i)(?:\b(?:http|status|code|error)\b["']?\s*[:=]?\s*|^\s*)([45]\d{2})\b"""
        ).findAll(serverMessages)
            .map { it.groupValues[1] }
            .distinct()
            .joinToString(",")

        val serverHints = listOf(
            "INVALID_ARGUMENT",
            "PERMISSION_DENIED",
            "RESOURCE_EXHAUSTED",
            "FAILED_PRECONDITION",
            "UNAUTHENTICATED",
            "NOT_FOUND",
            "UNAVAILABLE",
            "INTERNAL",
            "schema",
            "app check",
            "appcheck",
            "billing",
            "quota",
            "api key",
            "model",
            "disabled"
        ).filter {
            serverMessages.contains(it, ignoreCase = true)
        }.joinToString(",")

        val details = generateSequence(error) { it.cause }
            .take(6)
            .joinToString(" <- ") { cause ->
                val origin = cause.stackTrace.firstOrNull()
                "${cause.javaClass.simpleName}@${origin?.className}:${origin?.lineNumber}"
            }

        android.util.Log.w(
            "MTReceipt",
            "category=${category.name}; http=$httpCodes; hints=$serverHints; cause=$details"
        )
    }
}