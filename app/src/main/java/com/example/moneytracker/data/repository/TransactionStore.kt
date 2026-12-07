package com.example.moneytracker.data.repository

import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionSnapshot
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow

/** Status penulisan ke Firestore, dilihat dari sisi yang menunggu (ViewModel). */
enum class WriteStatus {
    /** Server sudah mengonfirmasi. */
    SYNCED,

    /**
     * Server belum mengonfirmasi dalam batas waktu (biasanya karena offline).
     * Perubahan TETAP ada di antrean lokal Firestore dan dikirim otomatis
     * saat online. Ini BUKAN sukses final: transaksi ditandai
     * "menunggu server" sampai server mengonfirmasi.
     */
    PENDING_SYNC,
}

enum class WriteOperation(val label: String) {
    ADD("menambah"),
    UPDATE("mengubah"),
    DELETE("menghapus"),
}

/** Sesi login berganti/keluar sebelum operasi dimulai. */
class SessionChangedException :
    IllegalStateException("Sesi login berubah sebelum operasi transaksi dijalankan")

/**
 * Operasi transaksi yang dibutuhkan ViewModel. Implementasi nyata:
 * [TransactionRepository] (Firestore). Di unit test diganti versi palsu.
 */
interface TransactionStore {

    fun observeTransactions(uid: String): Flow<TransactionSnapshot>

    /**
     * Membuat ID dokumen baru di HP (tanpa menulis apa pun). ID ini dipakai
     * ulang untuk mencoba lagi operasi tambah yang SAMA, sehingga retry
     * tidak pernah membuat transaksi ganda.
     */
    fun newTransactionId(uid: String): String

    /*
     * Tiga fungsi tulis di bawah TIDAK menunggu server. Masing-masing:
     * 1. memeriksa sesi, ID, dan data SEBELUM mengirim (gagal = exception
     *    langsung, tidak ada yang terkirim);
     * 2. menyerahkan penulisan ke Firestore (yang langsung menerapkannya di
     *    cache HP dan mengantrekannya ke server);
     * 3. mengembalikan [Deferred] yang selesai saat SERVER memberi hasil:
     *    selesai normal = dikonfirmasi, selesai dengan exception = ditolak.
     *
     * Batas waktu tunggu dan pelacakan "menunggu server" diatur ViewModel,
     * yang mencatat operasi SEBELUM hasilnya bisa datang (Tahap 4, audit
     * akhir: menghindari race pending delete). Membatalkan coroutine yang
     * menunggu Deferred ini TIDAK membatalkan penulisan di Firestore.
     */

    /** Menulis transaksi baru dengan ID yang sudah ditentukan (idempoten). */
    fun submitAdd(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*>

    fun submitUpdate(uid: String, transactionId: String, draft: TransactionDraft): Deferred<*>

    fun submitDelete(uid: String, transactionId: String): Deferred<*>

    /**
     * Menunggu SEMUA penulisan tertunda milik pengguna aktif DIPROSES
     * server, paling lama [timeoutMs].
     *
     * Catatan: "diproses" termasuk DITOLAK. `true` bukan bukti setiap
     * penulisan berhasil; hasil per operasi tetap dibaca dari Deferred
     * masing-masing (lihat `TransactionViewModel.syncPendingWrites`).
     *
     * @return `true` jika server sudah memproses semuanya; `false` jika batas
     *   waktu habis (biasanya offline). Penulisan tidak dibatalkan.
     */
    suspend fun waitForPendingWrites(timeoutMs: Long): Boolean
}
