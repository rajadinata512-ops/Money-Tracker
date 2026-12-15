package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel

/** Satu transaksi tamu yang akan disalin: ID dokumen LAMA + isinya. */
data class GuestTransferItem(val id: String, val draft: TransactionDraft)

/**
 * Hasil membaca transaksi akun tamu SEBELUM pindah akun (Tahap 8, bug B05).
 *
 * Berisi data keuangan: tidak pernah masuk Bundle / SavedStateHandle /
 * SharedPreferences / log. Final fix Tahap 8: disimpan sementara HANYA dalam
 * bentuk terenkripsi (lihat `EncryptedFileTransferStore`).
 *
 * @property guestUid UID akun tamu asal.
 * @property items transaksi yang sah dan siap disalin.
 * @property skippedCount dokumen yang tidak bisa disalin (rusak / tidak lolos
 *   validasi) — dilaporkan ke pengguna, tidak diam-diam hilang.
 */
data class GuestTransferSnapshot(
    val guestUid: String,
    val items: List<GuestTransferItem>,
    val skippedCount: Int,
) {
    val isEmpty: Boolean get() = items.isEmpty()

    // Isi transaksi tidak ikut tercetak jika objek ini masuk log / pesan error.
    override fun toString(): String =
        "GuestTransferSnapshot(guestUid=${guestUid.take(6)}…, items=${items.size}, skipped=$skippedCount)"
}

/**
 * Aturan murni penyalinan transaksi tamu ke akun yang sudah terdaftar
 * (Tahap 8, perbaikan B05). Bisa diuji tanpa Firebase.
 *
 * Prinsip keamanan (tanpa melonggarkan Security Rules):
 * 1. Transaksi tamu DIBACA saat masih login sebagai tamu (hanya UID sendiri).
 * 2. Pengguna login ke akun tujuan.
 * 3. Transaksi DITULIS ke akun tujuan (hanya UID sendiri).
 * Tidak ada satu pun permintaan yang menyentuh UID orang lain.
 *
 * ID dokumen lama DIPAKAI ULANG, tetapi tidak pernah ditimpa: Firestore
 * transaction mengecek eksistensi dan WAL lokal mengingat ID yang telah dicoba.
 * ID yang diedit/dihapus setelah commit tidak dikirim ulang. Konflik ID
 * membutuhkan peninjauan, bukan `SetOptions.merge()` atau overwrite.
 */
object GuestTransferPlan {

    /**
     * Batas operasi dalam satu WriteBatch Firestore = 500 (dokumentasi
     * Firestore "Transactions and batched writes").
     */
    const val MAX_BATCH_WRITES = 500

    /**
     * Transaksi tamu yang sudah terbaca -> item siap salin. Setiap item
     * divalidasi ulang dengan [TransactionValidator] (aturan yang sama dengan
     * Security Rules), jadi tulisan ke akun tujuan tidak akan ditolak karena isi.
     */
    fun prepare(guestUid: String, transactions: List<TransactionModel>, unreadableCount: Int = 0): GuestTransferSnapshot {
        val items = ArrayList<GuestTransferItem>(transactions.size)
        var invalid = 0
        val seenIds = HashSet<String>()
        for (transaction in transactions) {
            val draft = TransactionDraft(
                title = transaction.title,
                amount = transaction.amount,
                date = transaction.date,
                type = transaction.type,
                category = transaction.category,
                note = transaction.note,
            )
            val valid = TransactionValidator.validateDocumentId(transaction.id) == null &&
                TransactionValidator.validate(draft) == null &&
                seenIds.add(transaction.id)
            if (valid) items += GuestTransferItem(transaction.id, draft) else invalid++
        }
        return GuestTransferSnapshot(guestUid, items, skippedCount = unreadableCount + invalid)
    }

    /** Dipecah per [MAX_BATCH_WRITES]; urutan dipertahankan. */
    fun batches(items: List<GuestTransferItem>): List<List<GuestTransferItem>> = items.chunked(MAX_BATCH_WRITES)

    /**
     * Pesan SETELAH semua batch dikonfirmasi server (satu-satunya pesan "berhasil disalin").
     * @param cleanedUp salinan pemulihan di HP berhasil dihapus.
     */
    fun completedMessage(targetLabel: String, copied: Int, skipped: Int, cleanedUp: Boolean = true): String {
        var text = if (copied == 0) {
            "Berhasil masuk ke $targetLabel. Tidak ada transaksi tamu untuk disalin."
        } else {
            "Berhasil masuk ke $targetLabel. $copied transaksi tamu sudah tersalin ke akun ini."
        }
        if (skipped > 0) text += " $skipped data tamu rusak tidak ikut disalin."
        if (!cleanedUp) text += " Salinan pemulihan di HP belum bisa dihapus dan akan dibersihkan lagi saat aplikasi dibuka."
        return text
    }

    /**
     * Peringatan tombol Buang: menghapus file lokal tidak membatalkan
     * transaksi Firestore online yang sudah terlanjur berjalan maupun
     * antrean lama dari versi sebelum Audit Akhir.
     */
    fun discardWarning(total: Int, targetLabel: String): String =
        "Salinan pemulihan $total transaksi tamu akan dihapus dari HP ini. Transaksi yang belum tersalin ke " +
            "$targetLabel tidak bisa dipulihkan lagi, karena akun tamu lama sudah tidak bisa dibuka.\n\n" +
            "Menghapus salinan pemulihan di HP tidak membatalkan penulisan yang sebelumnya sudah masuk antrean Firestore " +
            "(pada versi lama), dan penulisan itu masih mungkin tersinkronisasi saat online. " +
            "Transaksi Firestore versi baru yang telah dimulai juga mungkin masih berjalan di server."

    /**
     * Hapus salinan LOKAL yang tidak mempunyai identitas tujuan yang bisa
     * diverifikasi, atau kuncinya hilang. Tidak ada data transaksi yang
     * ditampilkan kepada akun yang berbeda; hanya opsi penghapusan lokal.
     */
    fun localCleanupWarning(): String =
        "PERINGATAN: File pemulihan transfer lama di HP ini tidak dapat dikaitkan dengan akun tujuan secara aman " +
            "atau tidak dapat didekripsi. Menghapusnya akan menghilangkan satu-satunya salinan pemulihan lokal, " +
            "sehingga transaksi yang belum tersalin mungkin tidak bisa dikembalikan. " +
            "Penghapusan permanen hanya berlaku pada pending.bin dan pending.bin.tmp di HP ini. " +
            "Tidak ada transaksi di Cloud Firestore yang dihapus atau dibatalkan. " +
            "Transaksi Firestore yang telah dimulai atau antrean dari versi lama mungkin masih tersimpan. " +
            "Lanjutkan hanya jika Anda memahami konsekuensinya."

    /**
     * Isi dialog penyalinan tertunda (Tahap 8 final fix). Tidak pernah
     * menyebut transaksi yang SUDAH terkonfirmasi sebagai gagal.
     *
     * @param total jumlah transaksi yang disalin.
     * @param confirmedItems jumlah yang SUDAH dikonfirmasi server sebelum berhenti.
     */
    fun pendingMessage(status: PendingTransferStatus, total: Int, confirmedItems: Int, targetLabel: String): String =
        when (status) {
            PendingTransferStatus.RESUMABLE ->
                "Ada penyalinan $total transaksi tamu ke $targetLabel yang belum selesai" +
                    confirmedPart(confirmedItems, total) + ". Salinannya tersimpan terenkripsi " +
                    "di HP ini. Lanjutkan sekarang?"
            PendingTransferStatus.NOT_CONFIRMED ->
                "Penyalinan $total transaksi tamu belum dapat dikonfirmasi server (koneksi lambat atau terputus)" +
                    confirmedPart(confirmedItems, total) + ". Pengiriman dihentikan; sebagian yang sudah masuk " +
                    "antrean masih mungkin tersinkron saat online. Salinannya tetap tersimpan terenkripsi di HP ini. " +
                    "Bila tulisan sudah pernah dikirim, aplikasi tidak akan membuat ulang dokumen yang mungkin telah Anda hapus. " +
                    "Pilih Coba Lagi saat koneksi tersedia; transaksi yang hasilnya belum pasti perlu ditinjau."
            PendingTransferStatus.INCOMPLETE ->
                "Penyalinan transaksi belum selesai. " +
                    (if (confirmedItems > 0) "$confirmedItems dari $total transaksi sudah dikonfirmasi tersalin. "
                    else "Sebagian transaksi mungkin sudah berhasil disalin. ") +
                    "Periksa koneksi internet dan pilih Coba Lagi untuk melanjutkan."
            PendingTransferStatus.BIND_FAILED ->
                "Akun tujuan belum berhasil dicatat di salinan pemulihan HP ini, jadi penyalinan $total transaksi " +
                    "tamu belum dimulai (belum ada yang ditulis). Pilih Coba Lagi."
            PendingTransferStatus.STORAGE_UNAVAILABLE ->
                "Salinan pemulihan transaksi tamu di HP ini belum bisa dibaca saat ini (gangguan penyimpanan atau " +
                    "keamanan HP). Tidak ada yang dihapus. Pilih Coba Lagi beberapa saat lagi."
            PendingTransferStatus.REJECTED ->
                "Server menolak penyalinan transaksi tamu (bukan masalah koneksi). " +
                    (if (confirmedItems > 0) "$confirmedItems dari $total transaksi sudah dikonfirmasi tersalin. "
                    else "Belum ada transaksi dari proses ini yang dikonfirmasi server. ") +
                    "Salinannya tetap tersimpan; Anda bisa mencoba lagi nanti."
            PendingTransferStatus.SESSION_CHANGED ->
                "Sesi login berubah saat proses menyalin ke $targetLabel. " +
                    "$confirmedItems dari $total transaksi telah dikonfirmasi server sebelum proses berhenti. " +
                    "Tidak ada batch berikutnya yang dikirim. Masuk kembali ke akun tujuan untuk melanjutkan."
            PendingTransferStatus.LEGACY_UNIDENTIFIED ->
                "Ditemukan file pemulihan transfer lama yang tidak menyimpan UID atau email akun tujuan. " +
                    "Pemiliknya tidak dapat dibuktikan, jadi file ini TIDAK akan dibuka atau disalin ke akun mana pun. " +
                    "Anda dapat menghapus file lokal setelah membaca peringatan eksplisit."
            PendingTransferStatus.LOCAL_UNRECOVERABLE ->
                "File pemulihan transfer tidak dapat didekripsi dengan aman (data rusak atau kunci hilang). " +
                    "File tetap disimpan; tidak ada reset kunci atau penghapusan otomatis. " +
                    "Jika yakin tidak dapat dipulihkan, Anda dapat menghapus file lokal setelah membaca peringatan."
            PendingTransferStatus.REVIEW_REQUIRED ->
                "$confirmedItems dari $total transaksi telah terkonfirmasi. Ada ID tujuan yang sudah ada atau penulisan " +
                    "sebelumnya belum pasti. Dokumen tujuan tidak ditimpa dan yang pernah dicoba tidak dikirim " +
                    "ulang otomatis, termasuk yang mungkin telah dihapus pengguna. Periksa transaksi di akun " +
                    "ini sebelum memutuskan membuang salinan pemulihan."
            PendingTransferStatus.CHECKPOINT_FAILED ->
                "Checkpoint lokal gagal disimpan. $confirmedItems dari $total transaksi telah dikonfirmasi " +
                    "dalam checkpoint aman. Tidak ada penulisan ulang berisiko. Perbaiki penyimpanan HP dan " +
                    "pilih Coba Lagi; penulisan lama yang belum tercatat tetap dianggap tidak pasti."
            PendingTransferStatus.IDENTITY_UNVERIFIED ->
                "Ditemukan persiapan transfer ke email akun ini, tetapi email tersebut belum diverifikasi. " +
                    "Demi keamanan, isi snapshot tidak ditampilkan dan UID tujuan belum diikat. " +
                    "Verifikasi email akun melalui penyedia login, lalu pilih Coba Lagi. " +
                    "Tidak ada file yang dihapus otomatis."
            PendingTransferStatus.CLEANUP_PENDING ->
                "Pembersihan file pemulihan lama milik sesi Tamu ini belum selesai. " +
                    "File utama atau file sementara masih ada. Transaksi asli tetap tersimpan di akun Tamu. " +
                    "Anda dapat menghapus salinan lokal setelah membaca peringatan."
        }

    private fun confirmedPart(confirmed: Int, total: Int) =
        if (confirmed > 0) "; $confirmed dari $total sudah dikonfirmasi" else ""
}

/** Status dialog penyalinan tertunda. */
enum class PendingTransferStatus {
    /** Ditemukan saat aplikasi dibuka / sesi berganti; belum dicoba di sesi ini. */
    RESUMABLE,

    /** Batas waktu habis; belum pasti. */
    NOT_CONFIRMED,

    /** Gagal karena jaringan / sebab sementara. */
    INCOMPLETE,

    /** Ditolak server (mis. izin), bukan masalah jaringan. */
    REJECTED,

    /** Login berhasil, tetapi UID tujuan gagal disimpan: penyalinan belum dimulai. */
    BIND_FAILED,

    /** Salinan di HP sementara tidak bisa dibaca (I/O / Keystore). */
    STORAGE_UNAVAILABLE,

    /** UID akun berubah saat menunggu batch berikutnya; progres lama valid. */
    SESSION_CHANGED,

    /** Rekaman legacy tanpa UID dan email tujuan; hanya dapat dihapus lokal. */
    LEGACY_UNIDENTIFIED,

    /** Snapshot rusak atau kunci hilang; jangan hapus sebelum konfirmasi. */
    LOCAL_UNRECOVERABLE,

    /** Konflik ID atau penulisan yang pernah dimulai tetapi tidak pasti. */
    REVIEW_REQUIRED,

    /** Tidak boleh menganggap WAL gagal tersimpan sebagai transfer selesai. */
    CHECKPOINT_FAILED,

    /** Hanya email belum terverifikasi; UID belum boleh dibind. */
    IDENTITY_UNVERIFIED,

    /** Penghapusan salinan tamu lama gagal; masih dapat dicoba secara aman. */
    CLEANUP_PENDING,
}
