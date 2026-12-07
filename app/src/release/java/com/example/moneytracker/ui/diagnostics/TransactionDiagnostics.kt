package com.example.moneytracker.ui.diagnostics

import androidx.compose.runtime.Composable
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.viewmodel.TransactionViewModel

/**
 * Versi BUILD RELEASE: sengaja kosong.
 *
 * Halaman diagnostik transaksi hanya ada di `app/src/debug`. File ini
 * menyediakan fungsi dengan nama dan parameter yang sama supaya kode di
 * `app/src/main` tetap bisa di-compile untuk release, tanpa satu pun tombol
 * uji atau data uji ikut masuk ke APK rilis.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun TransactionDiagnostics(viewModel: TransactionViewModel, expectedSession: SessionKey) {
    // Tidak menampilkan apa pun di build release.
}
