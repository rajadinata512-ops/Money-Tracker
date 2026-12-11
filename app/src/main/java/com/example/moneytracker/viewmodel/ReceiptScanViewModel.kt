package com.example.moneytracker.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.moneytracker.MoneyTrackerApplication
import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.repository.ReceiptScanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Status Scan Struk. Setiap status (selain Idle) membawa sesi pemiliknya. */
sealed interface ReceiptScanState {
    val owner: SessionKey?

    data object Idle : ReceiptScanState {
        override val owner: SessionKey? = null
    }

    /** AI sedang membaca struk ("AI sedang membaca struk…"). */
    data class Scanning(override val owner: SessionKey) : ReceiptScanState

    /** Hasil siap; layar membuka form Tambah yang sudah terisi lalu memanggil [ReceiptScanViewModel.consume]. */
    data class Scanned(override val owner: SessionKey, val receipt: ScannedReceipt) : ReceiptScanState

    /** Gagal; layar menampilkan pesan [error] sampai ditutup. */
    data class Failed(override val owner: SessionKey, val error: ReceiptScanError) : ReceiptScanState

    companion object {
        /** Status milik sesi LAIN tidak pernah ditampilkan (sama dengan pola TransactionListState). */
        fun visibleFor(state: ReceiptScanState, active: SessionKey?): ReceiptScanState =
            if (active != null && state.owner == active) state else Idle
    }
}

/**
 * ViewModel Scan Struk (Tahap 7) — padanan `_startReceiptScan` Flutter,
 * tanpa logika layar:
 * Idle -> [scan] -> Scanning -> Scanned / Failed -> [consume] -> Idle.
 *
 * - Satu scan pada satu waktu (tombol tidak bisa memulai scan kedua).
 * - Hasil TIDAK pernah disimpan ke Firestore di sini; hanya diteruskan ke
 *   form Tambah. Pengguna yang menekan "Simpan" (aturan proyek).
 * - Terikat sesi: ganti akun / logout ([resetFor]) membatalkan scan yang
 *   berjalan dan membuang hasil sesi lama.
 * - [cancel] (tombol Batal di dialog proses) menghentikan permintaan.
 * - Foto: setiap scan yang DITERIMA berakhir dengan `scanner.release(uri)`
 *   (berhasil, gagal, dibatalkan, sesi berganti — lewat `invokeOnCompletion`,
 *   yang tetap jalan walau coroutine dibatalkan sebelum sempat mulai); scan
 *   yang DITOLAK (masih ada scan lain) langsung di-release. Foto kamera
 *   sementara jadi tidak pernah tertinggal; foto galeri tidak disentuh.
 */
class ReceiptScanViewModel(
    private val scanner: ReceiptScanner,
) : ViewModel() {

    private val _state = MutableStateFlow<ReceiptScanState>(ReceiptScanState.Idle)
    val state: StateFlow<ReceiptScanState> = _state.asStateFlow()

    private var job: Job? = null

    /**
     * Mulai membaca foto [imageUri] (content:// dari kamera atau galeri) untuk [owner].
     * @return `false` jika masih ada scan lain yang berjalan (permintaan ini diabaikan).
     */
    fun scan(owner: SessionKey, imageUri: String): Boolean {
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
                ReceiptScanState.Failed(owner, e.error)
            } catch (e: Exception) {
                ReceiptScanState.Failed(owner, ReceiptScanError.UNKNOWN)
            }
            // Hanya jika scan INI masih yang aktif (tidak dibatalkan / diganti sesi).
            if (_state.value === scanning) _state.value = result
        }
        newJob.invokeOnCompletion { scanner.release(imageUri) }
        job = newJob
        return true
    }

    /** Batalkan scan yang berjalan (tombol Batal). Hasil yang terlambat datang dibuang. */
    fun cancel() {
        job?.cancel()
        job = null
        if (_state.value is ReceiptScanState.Scanning) _state.value = ReceiptScanState.Idle
    }

    /** Hasil / pesan gagal milik [owner] sudah dipakai layar -> kembali Idle. */
    fun consume(owner: SessionKey) {
        val current = _state.value
        if (current !is ReceiptScanState.Scanning && current.owner == owner) _state.value = ReceiptScanState.Idle
    }

    /**
     * Dipanggil saat sesi yang tampil berubah. Semua milik sesi lain (scan yang
     * berjalan, hasil, pesan gagal) dibatalkan / dibuang.
     */
    fun resetFor(active: SessionKey?) {
        val current = _state.value
        if (current.owner != null && current.owner != active) {
            job?.cancel()
            job = null
            _state.value = ReceiptScanState.Idle
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MoneyTrackerApplication
                ReceiptScanViewModel(scanner = app.container.receiptScanner)
            }
        }
    }
}
