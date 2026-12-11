package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.utils.RupiahInput
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Isi form tambah/edit transaksi (padanan state `_AddTransactionSheetState` Flutter).
 *
 * @property amountDigits digit mentah tanpa titik, mis. "150000" (lihat [RupiahInput]).
 * @property selectedCategory chip yang aktif. Jika "Lainnya", nama sebenarnya
 *   diambil dari [customCategory] (kalau diisi).
 */
data class TransactionFormInput(
    val type: TransactionType,
    val title: String,
    val amountDigits: String,
    val selectedCategory: String,
    val customCategory: String,
    val date: Instant,
) : Serializable {
    // Serializable: supaya isi form bisa disimpan `rememberSaveable` dan
    // tidak hilang saat HP diputar. Semua field-nya (String, enum, Instant)
    // memang Serializable.
    private companion object {
        private const val serialVersionUID = 1L
    }
}

/**
 * Seluruh isi lembar form yang disimpan `rememberSaveable` (Tahap 5 final fix):
 * isian, ID dokumen yang dipesan, permintaan yang sedang ditunggu, dan pesan.
 *
 * @property ownerUid akun pemilik draf. Draf HANYA dipulihkan untuk akun yang
 *   sama dan target yang sama ([targetId]); selain itu dibuang.
 * @property targetId `null` = form tambah; berisi = ID transaksi yang diedit.
 * @property reservedTransactionId ID dokumen untuk form TAMBAH, dibuat sekali
 *   lalu dipakai ulang di setiap percobaan simpan (tanpa duplikat).
 * @property requestId permintaan yang sedang ditunggu hasilnya. Setelah proses
 *   aplikasi dipulihkan, ID ini tidak dikenal ViewModel baru -> form TIDAK
 *   menyimpan ulang otomatis, hanya memberi tahu hasilnya tidak diketahui.
 * @property closing hasil sukses SUDAH diterima dan lembar sedang ditutup.
 *   Ikut disimpan, jadi putar layar di tengah animasi tutup tetap berakhir
 *   dengan lembar tertutup, dan selama itu form tidak menerima submit baru.
 * @property fromScan (Tahap 7) form diisi dari hasil Scan Struk: tampilkan
 *   banner "Diisi otomatis dari struk — periksa dulu sebelum disimpan."
 * @property scanDateMissing (Tahap 7) tanggal struk tidak terbaca, jadi
 *   tanggal diisi hari ini; form memberi tahu pengguna.
 */
data class TransactionFormDraft(
    val ownerUid: String,
    val targetId: String?,
    val input: TransactionFormInput,
    val reservedTransactionId: String? = null,
    val requestId: String? = null,
    val submitted: Boolean = false,
    val message: String? = null,
    val closing: Boolean = false,
    val fromScan: Boolean = false,
    val scanDateMissing: Boolean = false,
) : Serializable {
    private companion object {
        private const val serialVersionUID = 1L
    }
}

/** Pesan error per field; semuanya `null` = form valid. */
data class TransactionFormErrors(
    val title: String? = null,
    val amount: String? = null,
    val category: String? = null,
    val general: String? = null,
) {
    val hasAny: Boolean get() = title != null || amount != null || category != null || general != null
}

/** Logika form transaksi — murni Kotlin, tanpa Compose, supaya bisa diuji. */
object TransactionForm {

    /** Chip kategori bebas (ada di daftar pemasukan maupun pengeluaran). */
    const val OTHER_CATEGORY = "Lainnya"

    /**
     * Isi awal form.
     *
     * - Tambah: jenis Pengeluaran (default Flutter), kategori pertama
     *   ("Makanan"), tanggal = sekarang.
     * - Edit: semua field dari transaksi. Kategori di luar daftar chip
     *   (mis. "bensin" dari data lama) -> chip "Lainnya" aktif dan nama
     *   aslinya masuk field kategori kustom, supaya tetap terlihat dan bisa
     *   diubah (perbaikan bug lama Flutter yang sudah ada di versi terakhirnya).
     */
    fun initial(existing: TransactionModel?, now: Instant): TransactionFormInput {
        val type = existing?.type ?: TransactionType.EXPENSE
        val categories = TransactionCategories.forType(type)
        val raw = existing?.category
        val isCustom = raw != null && raw !in categories
        return TransactionFormInput(
            type = type,
            title = existing?.title.orEmpty(),
            amountDigits = existing?.amount?.toString().orEmpty(),
            selectedCategory = if (isCustom) OTHER_CATEGORY else (raw ?: categories.first()),
            customCategory = if (isCustom) raw.orEmpty() else "",
            date = existing?.date ?: now,
        )
    }

    /**
     * Isi awal form dari hasil Scan Struk (Tahap 7) — padanan prefill
     * `scannedData` di `AddTransactionSheet` Flutter:
     * - jenis selalu Pengeluaran (struk = belanja; pengguna tetap bisa mengganti),
     * - judul, nominal, kategori dari AI (kategori sudah dicocokkan ke daftar),
     * - tanggal = tanggal struk dengan JAM SEKARANG (bukan tengah malam), supaya
     *   transaksi baru tetap berada di atas transaksi lain hari itu.
     */
    fun fromScan(receipt: ScannedReceipt, now: Instant, zoneId: ZoneId): TransactionFormInput {
        val categories = TransactionCategories.EXPENSE
        val isCustom = receipt.category !in categories
        return TransactionFormInput(
            type = TransactionType.EXPENSE,
            title = receipt.title,
            amountDigits = receipt.amount.takeIf { it > 0 }?.toString().orEmpty(),
            selectedCategory = if (isCustom) OTHER_CATEGORY else receipt.category,
            customCategory = if (isCustom) receipt.category else "",
            date = TransactionDatePolicy.withDate(now, receipt.date, zoneId),
        )
    }

    /** Draf form TAMBAH yang diisi dari hasil scan (Tahap 7). */
    fun newScanDraft(ownerUid: String, receipt: ScannedReceipt, now: Instant, zoneId: ZoneId): TransactionFormDraft =
        TransactionFormDraft(
            ownerUid = ownerUid,
            targetId = null,
            input = fromScan(receipt, now, zoneId),
            fromScan = true,
            scanDateMissing = !receipt.dateFromReceipt,
        )

    /**
     * Ganti jenis. Kategori direset ke kategori pertama jenis baru jika
     * kategori lama tidak tersedia (sama dengan `_onTypeChanged` Flutter).
     * "Lainnya" ada di kedua daftar, jadi kategori kustom tetap terbawa.
     */
    fun changeType(input: TransactionFormInput, type: TransactionType): TransactionFormInput {
        val categories = TransactionCategories.forType(type)
        val category = if (input.selectedCategory in categories) input.selectedCategory else categories.first()
        return input.copy(type = type, selectedCategory = category)
    }

    /**
     * Kategori yang disimpan: teks kustom jika chip "Lainnya" aktif dan
     * teksnya tidak kosong; selain itu nama chip (padanan `_resolvedCategory`).
     */
    fun resolvedCategory(input: TransactionFormInput): String {
        val custom = input.customCategory.trim()
        return if (input.selectedCategory == OTHER_CATEGORY && custom.isNotEmpty()) custom else input.selectedCategory
    }

    /**
     * Validasi per field. Pesan judul/nominal mengikuti teks Flutter;
     * batas angka dari [TransactionValidator] (sama dengan Security Rules).
     * Terakhir [TransactionValidator.validate] dijalankan sebagai pengaman
     * akhir (mis. tanggal di luar tahun 1–9999).
     */
    fun validate(input: TransactionFormInput): TransactionFormErrors {
        val title = input.title.trim()
        val titleError = when {
            title.isEmpty() -> "Judul tidak boleh kosong"
            title.length > TransactionValidator.MAX_TITLE_LENGTH ->
                "Judul maksimal ${TransactionValidator.MAX_TITLE_LENGTH} karakter"
            title.contains('\n') || title.contains('\r') -> "Judul tidak boleh berisi baris baru"
            else -> null
        }

        val amount = RupiahInput.toAmount(input.amountDigits)
        val amountError = when {
            input.amountDigits.isEmpty() -> "Nominal tidak boleh kosong"
            amount == null || amount <= 0 -> "Nominal tidak valid"
            amount > TransactionValidator.MAX_AMOUNT -> "Nominal maksimum Rp999.999.999.999"
            else -> null
        }

        val category = resolvedCategory(input)
        val categoryError = when {
            category.isBlank() -> "Kategori wajib dipilih"
            category.length > TransactionValidator.MAX_CATEGORY_LENGTH ->
                "Nama kategori maksimal ${TransactionValidator.MAX_CATEGORY_LENGTH} karakter"
            category.contains('\n') || category.contains('\r') -> "Kategori tidak boleh berisi baris baru"
            else -> null
        }

        if (titleError != null || amountError != null || categoryError != null) {
            return TransactionFormErrors(title = titleError, amount = amountError, category = categoryError)
        }
        return TransactionFormErrors(general = TransactionValidator.validate(toDraft(input)))
    }

    /** Draf baru untuk [ownerUid] dan transaksi [existing] (`null` = tambah). */
    fun newDraft(ownerUid: String, existing: TransactionModel?, now: Instant): TransactionFormDraft =
        TransactionFormDraft(ownerUid = ownerUid, targetId = existing?.id, input = initial(existing, now))

    /**
     * Draf yang dipakai form (pertama kali dibuka / setelah pemulihan).
     *
     * - [saved] dipakai jika pemilik DAN targetnya sama — termasuk saat
     *   transaksi yang diedit sudah hilang dari daftar (mis. sedang dihapus
     *   lalu HP diputar): draf & permintaan yang ditunggu tetap utuh.
     * - Selain itu draf baru. Draf akun / target lain tidak pernah tampil.
     * - `null` jika form EDIT tidak punya draf dan transaksinya tidak ada
     *   (tidak ada yang bisa ditampilkan; form ditutup).
     *
     * @param targetId `null` = tambah; berisi = ID transaksi yang diedit.
     * @param existing transaksi dengan [targetId] di daftar saat ini, jika ada.
     */
    fun restoreDraft(
        saved: TransactionFormDraft?,
        ownerUid: String,
        targetId: String?,
        existing: TransactionModel?,
        now: Instant,
    ): TransactionFormDraft? = when {
        saved != null && saved.ownerUid == ownerUid && saved.targetId == targetId -> saved
        targetId == null -> newDraft(ownerUid, null, now)
        existing != null && existing.id == targetId -> newDraft(ownerUid, existing, now)
        else -> null
    }

    /**
     * Seperti [restoreDraft], tetapi selalu menghasilkan draf: jika form EDIT
     * tidak bisa ditampilkan (tanpa draf dan transaksinya tidak ada), hasilnya
     * draf yang langsung DITUTUP (`closing = true`).
     */
    fun draftFor(
        saved: TransactionFormDraft?,
        ownerUid: String,
        targetId: String?,
        existing: TransactionModel?,
        now: Instant,
    ): TransactionFormDraft = restoreDraft(saved, ownerUid, targetId, existing, now)
        ?: TransactionFormDraft(ownerUid = ownerUid, targetId = targetId, input = initial(null, now), closing = true)

    /** Form sedang menunggu hasil atau sedang ditutup: tidak menerima aksi baru. */
    fun isLocked(draft: TransactionFormDraft): Boolean = draft.requestId != null || draft.closing

    /**
     * Form EDIT ditutup karena transaksinya sudah tidak ada (mis. dihapus dari
     * HP lain), HANYA jika daftar sudah termuat, tidak ada permintaan yang
     * ditunggu, tidak ada pesan yang perlu dibaca, dan belum sedang ditutup.
     * Penghapusan dari form sendiri tidak menutup form sebelum hasilnya datang.
     */
    fun shouldCloseForMissingTarget(
        draft: TransactionFormDraft,
        listLoaded: Boolean,
        targetExists: Boolean,
    ): Boolean = draft.targetId != null && listLoaded && !targetExists &&
        draft.requestId == null && draft.message == null && !draft.closing

    /** Form -> data yang dikirim ke repository. Panggil hanya jika [validate] bersih. */
    fun toDraft(input: TransactionFormInput): TransactionDraft = TransactionDraft(
        title = input.title.trim(),
        amount = RupiahInput.toAmount(input.amountDigits) ?: 0,
        date = input.date,
        type = input.type,
        category = resolvedCategory(input),
    )
}

/**
 * Rentang tanggal yang bisa DIPILIH di date picker (perbaikan bug B22).
 *
 * Asal angka: Flutter `firstDate: DateTime(2000)` dan
 * `lastDate: DateTime.now().add(Duration(days: 365))`.
 * Di Flutter, tanggal transaksi sebelum tahun 2000 membuat `showDatePicker`
 * gagal assertion (crash). Di sini rentang yang sama dipakai untuk MEMILIH,
 * sedangkan tanggal lama di luar rentang tetap boleh disimpan apa adanya
 * selama pengguna tidak menggantinya.
 */
object TransactionDatePolicy {

    val MIN_PICKABLE: LocalDate = LocalDate.of(2000, 1, 1)
    const val MAX_DAYS_AHEAD = 365L

    fun maxPickable(today: LocalDate): LocalDate = today.plusDays(MAX_DAYS_AHEAD)

    fun isPickable(date: LocalDate, today: LocalDate): Boolean =
        !date.isBefore(MIN_PICKABLE) && !date.isAfter(maxPickable(today))

    /**
     * Ganti TANGGAL saja; jam dan menit dipertahankan, detik dinolkan
     * (sama dengan Flutter `DateTime(y, m, d, hour, minute)`), supaya urutan
     * "terbaru di atas" tetap masuk akal.
     */
    fun withDate(current: Instant, picked: LocalDate, zoneId: ZoneId): Instant {
        val time = current.atZone(zoneId)
        return picked.atTime(time.hour, time.minute).atZone(zoneId).toInstant()
    }

    /**
     * Date picker Material 3 memakai milidetik UTC tengah malam untuk
     * mewakili satu tanggal. Dua fungsi ini mengubah bolak-balik tanpa
     * terpengaruh zona waktu HP.
     */
    /**
     * Tanggal yang ditandai saat date picker dibuka. `null` jika tanggal
     * transaksi di luar rentang pilihan (mis. data lama tahun 1999): picker
     * Material 3 menolak (crash) jika bulan awal di luar `yearRange`, jadi
     * picker dibuka di bulan HARI INI tanpa tanggal terpilih. Tanggal lama
     * tidak berubah kecuali pengguna memilih tanggal baru.
     */
    fun initialPickerDate(current: LocalDate, today: LocalDate): LocalDate? =
        current.takeIf { isPickable(it, today) }

    fun pickerMillisToDate(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

    fun dateToPickerMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}
