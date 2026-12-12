package com.example.moneytracker.ui.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.domain.TransactionCategories
import com.example.moneytracker.domain.TransactionDatePolicy
import com.example.moneytracker.domain.TransactionForm
import com.example.moneytracker.domain.TransactionFormDraft
import com.example.moneytracker.domain.TransactionFormErrors
import com.example.moneytracker.domain.TransactionFormInput
import com.example.moneytracker.ui.components.RupiahVisualTransformation
import com.example.moneytracker.ui.scanner.ScanPrefillBanner
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.utils.DateLabels
import com.example.moneytracker.utils.RupiahInput
import com.example.moneytracker.viewmodel.FormRequestState
import com.example.moneytracker.viewmodel.TransactionViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pesan jika ViewModel menolak memulai aksi (akun berganti / operasi lain masih berjalan). */
private const val MSG_NOT_STARTED = "Belum bisa diproses. Tunggu operasi sebelumnya selesai, lalu coba lagi."

/** Hasil permintaan sebelumnya tidak diketahui (mis. aplikasi sempat ditutup sistem). */
private const val MSG_UNKNOWN_RESULT =
    "Hasil penyimpanan sebelumnya belum diketahui (aplikasi sempat ditutup). Periksa riwayat transaksi. " +
        "Menyimpan lagi dari form ini menimpa transaksi yang sama, tidak membuat transaksi ganda."

/**
 * Form tambah / edit transaksi dalam bottom sheet — padanan
 * `AddTransactionSheet` Flutter (satu form untuk dua mode).
 *
 * Perbaikan dari Flutter:
 * - B11: lembar HANYA ditutup jika penyimpanan berhasil (atau tersimpan di
 *   HP menunggu server). Jika gagal, pesan tampil di dalam form dan isian
 *   tidak hilang. Selama menyimpan, lembar tidak bisa ditutup.
 * - B16: nominal disimpan sebagai digit mentah; titik hanya tampilan.
 * - B22: date picker dibatasi 1 Jan 2000 s.d. hari ini + 365 hari, dan
 *   tidak crash untuk transaksi lama di luar rentang itu.
 *
 * @param owner sesi (UID + nomor sesi) yang ditampilkan layar induk; ikut
 *   dikirim ke ViewModel supaya aksi ditolak jika sesi sudah berganti.
 * @param targetId `null` = mode Tambah; berisi = ID transaksi yang diedit.
 *   Identitas target TIDAK bergantung pada [existing], jadi form tetap
 *   terbuka (beserta draf & permintaan yang ditunggu) walaupun transaksinya
 *   sudah hilang dari daftar, mis. sedang dihapus lalu HP diputar.
 * @param existing transaksi [targetId] di daftar saat ini (`null` jika tidak ada).
 * @param listLoaded `true` jika daftar sudah termuat (Ready). Saat Loading/Error,
 *   hilangnya [existing] tidak dianggap "transaksi sudah dihapus".
 * @param scanned (Tahap 7) hasil Scan Struk untuk mengisi form TAMBAH pertama
 *   kali. Hanya dipakai saat draf baru dibuat; setelah itu isinya hidup di
 *   draf (ikut tersimpan saat HP diputar). Tidak ada yang tersimpan ke
 *   Firestore sebelum pengguna menekan Simpan.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionFormSheet(
    owner: SessionKey,
    targetId: String?,
    existing: TransactionModel?,
    listLoaded: Boolean,
    viewModel: TransactionViewModel,
    zoneId: ZoneId,
    onDismiss: () -> Unit,
    scanned: ScannedReceipt? = null,
) {
    // Seluruh isi form (isian, ID dokumen yang dipesan, permintaan yang
    // ditunggu, pesan) disimpan sebagai SATU draf. Saat dipulihkan (putar layar
    // atau proses aplikasi dipulihkan), draf hanya dipakai jika akun DAN
    // targetnya sama (TransactionForm.restoreDraft); selain itu draf baru.
    val draftSaver = remember(owner.uid, targetId) {
        Saver<MutableState<TransactionFormDraft>, TransactionFormDraft>(
            save = { it.value },
            restore = { saved -> mutableStateOf(TransactionForm.draftFor(saved, owner.uid, targetId, existing, Instant.now())) },
        )
    }
    var draft by rememberSaveable(saver = draftSaver) {
        mutableStateOf(
            if (scanned != null && targetId == null) {
                TransactionForm.newScanDraft(owner.uid, scanned, Instant.now(), zoneId)
            } else {
                TransactionForm.draftFor(null, owner.uid, targetId, existing, Instant.now())
            },
        )
    }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    val input = draft.input
    // Terkunci saat menunggu hasil ATAU sedang ditutup: tidak ada submit baru.
    val waiting = TransactionForm.isLocked(draft)
    // SATU sumber status permintaan (berjalan / selesai + hasil), jadi form
    // tidak bisa melihat "selesai" sebelum hasilnya tersedia.
    val formRequests by viewModel.formRequests.collectAsStateWithLifecycle()

    fun updateInput(transform: (TransactionFormInput) -> TransactionFormInput) {
        draft = draft.copy(input = transform(draft.input))
    }

    // Selama menunggu hasil, lembar tidak boleh ditutup (geser ke bawah / tombol back),
    // supaya hasil gagal tetap terlihat di form.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value -> value != SheetValue.Hidden || draft.requestId == null },
    )

    // Mencocokkan hasil dengan permintaan form ini: ID permintaan DAN sesi.
    LaunchedEffect(draft.requestId, formRequests) {
        val id = draft.requestId ?: return@LaunchedEffect
        when (val request = viewModel.formRequests.value[id]?.takeIf { it.owner == owner }) {
            is FormRequestState.Running -> Unit // masih menunggu
            is FormRequestState.Finished -> {
                viewModel.consumeFormRequest(id)
                if (request.succeeded) {
                    // Status "sedang ditutup" ikut disimpan: putar layar di tengah
                    // animasi tetap berakhir tertutup, dan form tetap terkunci.
                    draft = draft.copy(requestId = null, closing = true)
                } else {
                    draft = draft.copy(requestId = null, message = request.errorMessage)
                }
            }
            // ID tidak dikenal ViewModel: proses aplikasi sempat dimatikan, atau sesi
            // berganti. Hasilnya tidak diketahui; TIDAK disimpan ulang otomatis.
            null -> draft = draft.copy(requestId = null, message = MSG_UNKNOWN_RESULT)
        }
    }

    // Menutup lembar. Di-key `closing` (bukan requestId), jadi tidak terbatalkan oleh
    // perubahan lain; setelah rotasi efek ini berjalan lagi dari draf yang dipulihkan.
    LaunchedEffect(draft.closing) {
        if (draft.closing) {
            sheetState.hide()
            onDismiss()
        }
    }

    // Transaksi yang diedit sudah tidak ada (mis. dihapus dari HP lain) dan form
    // tidak sedang menunggu apa pun: tutup. Penghapusan dari form ini sendiri
    // TIDAK menutup form sebelum hasilnya datang.
    val closeForMissingTarget = TransactionForm.shouldCloseForMissingTarget(draft, listLoaded, existing != null)
    LaunchedEffect(closeForMissingTarget) {
        if (closeForMissingTarget) draft = draft.copy(closing = true)
    }

    fun startAction(requestId: String?) {
        draft = if (requestId == null) {
            draft.copy(message = MSG_NOT_STARTED)
        } else {
            draft.copy(requestId = requestId, message = null)
        }
    }

    fun submit() {
        // Anti submit ganda: requestId / closing diisi SEBELUM tombol sempat ditekan lagi.
        if (TransactionForm.isLocked(draft)) return
        draft = draft.copy(submitted = true, message = null)
        if (TransactionForm.validate(draft.input).hasAny) return
        val payload = TransactionForm.toDraft(draft.input)
        if (targetId == null) {
            // ID dokumen dipesan SEKALI per form lalu dipakai ulang: simpan ulang
            // setelah gagal/timeout/pemulihan menimpa dokumen yang sama (tanpa dobel).
            val transactionId = draft.reservedTransactionId
                ?: viewModel.reserveTransactionId(owner)?.also { draft = draft.copy(reservedTransactionId = it) }
            if (transactionId == null) {
                startAction(null)
                return
            }
            startAction(viewModel.addTransaction(owner, payload, fromForm = true, transactionId = transactionId))
        } else {
            startAction(viewModel.updateTransaction(owner, targetId, payload, fromForm = true))
        }
    }

    // Error per field baru ditampilkan setelah tombol Simpan pernah ditekan
    // (Flutter juga baru memvalidasi saat submit), lalu ikut diperbarui saat mengetik.
    val errors = if (draft.submitted) TransactionForm.validate(input) else TransactionFormErrors()

    ModalBottomSheet(
        onDismissRequest = { if (draft.requestId == null) onDismiss() },
        sheetState = sheetState,
        containerColor = AppColors.OffWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (targetId != null) "Edit Transaksi" else "Tambah Transaksi",
                    color = AppColors.DarkNavy,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (targetId != null) {
                    IconButton(onClick = { showDeleteDialog = true }, enabled = !waiting) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Hapus Transaksi", tint = AppColors.Expense)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // Tahap 7: hanya untuk form yang diisi dari Scan Struk.
            if (draft.fromScan) {
                ScanPrefillBanner(dateMissing = draft.scanDateMissing)
                Spacer(Modifier.height(16.dp))
            }

            // Jenis: Pengeluaran / Pemasukan (urutan sama dengan Flutter).
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TypeChip(
                    label = TransactionType.EXPENSE.label,
                    icon = Icons.Rounded.ArrowDownward,
                    selected = input.type == TransactionType.EXPENSE,
                    color = AppColors.Expense,
                    enabled = !waiting,
                    onClick = { updateInput { TransactionForm.changeType(it, TransactionType.EXPENSE) } },
                    modifier = Modifier.weight(1f),
                )
                TypeChip(
                    label = TransactionType.INCOME.label,
                    icon = Icons.Rounded.ArrowUpward,
                    selected = input.type == TransactionType.INCOME,
                    color = AppColors.Income,
                    enabled = !waiting,
                    onClick = { updateInput { TransactionForm.changeType(it, TransactionType.INCOME) } },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = input.title,
                // Judul satu baris (sama dengan Flutter): baris baru dari tempelan diganti spasi.
                onValueChange = { text -> updateInput { it.copy(title = text.replace('\n', ' ').replace('\r', ' ')) } },
                modifier = Modifier.fillMaxWidth(),
                enabled = !waiting,
                singleLine = true,
                placeholder = { Text("Judul (mis. Belanja Bulanan)") },
                isError = errors.title != null,
                supportingText = if (errors.title != null) { { Text(errors.title) } } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(AppRadius.Field),
                colors = formFieldColors(),
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = input.amountDigits,
                onValueChange = { text -> updateInput { it.copy(amountDigits = RupiahInput.accept(it.amountDigits, text)) } },
                modifier = Modifier.fillMaxWidth(),
                enabled = !waiting,
                singleLine = true,
                placeholder = { Text("Nominal (Rp)") },
                prefix = { Text("Rp", color = AppColors.DarkNavy) },
                visualTransformation = RupiahVisualTransformation,
                isError = errors.amount != null,
                supportingText = if (errors.amount != null) { { Text(errors.amount) } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                shape = RoundedCornerShape(AppRadius.Field),
                colors = formFieldColors(),
            )
            Spacer(Modifier.height(12.dp))

            SectionLabel("Kategori")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TransactionCategories.forType(input.type).forEach { category ->
                    val selected = category == input.selectedCategory
                    FilterChip(
                        selected = selected,
                        onClick = { updateInput { it.copy(selectedCategory = category) } },
                        enabled = !waiting,
                        label = { Text(category, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        shape = RoundedCornerShape(AppRadius.Chip),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AppColors.CardWhite,
                            labelColor = AppColors.DarkNavy,
                            selectedContainerColor = AppColors.SlateBlue,
                            selectedLabelColor = AppColors.White,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = !waiting,
                            selected = selected,
                            borderColor = AppColors.GreyishBlue.copy(alpha = 0.5f),
                            selectedBorderColor = AppColors.SlateBlue,
                        ),
                    )
                }
            }
            if (input.selectedCategory == TransactionForm.OTHER_CATEGORY) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = input.customCategory,
                    onValueChange = { text -> updateInput { it.copy(customCategory = text.replace('\n', ' ').replace('\r', ' ')) } },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !waiting,
                    singleLine = true,
                    placeholder = { Text("Masukkan nama kategori... (boleh kosong)") },
                    isError = errors.category != null,
                    supportingText = if (errors.category != null) { { Text(errors.category) } } else null,
                    shape = RoundedCornerShape(AppRadius.Field),
                    colors = formFieldColors(),
                )
            } else if (errors.category != null) {
                Text(errors.category, color = AppColors.Expense, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))

            SectionLabel("Tanggal")
            DateButton(
                text = DateLabels.longDate(input.date.atZone(zoneId).toLocalDate()),
                enabled = !waiting,
                onClick = { showDatePicker = true },
            )

            val generalError = draft.message ?: errors.general
            if (generalError != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    generalError,
                    color = AppColors.Expense,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppColors.Expense.copy(alpha = 0.08f), RoundedCornerShape(AppRadius.Field))
                        .padding(12.dp),
                )
            }
            Spacer(Modifier.height(28.dp))

            Button(
                onClick = { submit() },
                enabled = !waiting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(AppRadius.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.SlateBlue,
                    contentColor = AppColors.White,
                    disabledContainerColor = AppColors.SlateBlue.copy(alpha = 0.6f),
                    disabledContentColor = AppColors.White,
                ),
            ) {
                if (waiting) {
                    CircularProgressIndicator(color = AppColors.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                } else {
                    Text(
                        if (targetId != null) "Update Transaksi" else "Simpan Transaksi",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (waiting) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Menyimpan… Jika sedang offline, tunggu paling lama ±10 detik; data tetap tersimpan di HP.",
                    color = AppColors.DarkNavy.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                )
            }
        }
    }

    if (showDatePicker) {
        TransactionDatePicker(
            current = input.date,
            zoneId = zoneId,
            onPicked = { picked ->
                showDatePicker = false
                updateInput { it.copy(date = TransactionDatePolicy.withDate(it.date, picked, zoneId)) }
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (showDeleteDialog && targetId != null) {
        DeleteTransactionDialog(
            title = existing?.title ?: draft.input.title,
            onConfirm = {
                showDeleteDialog = false
                if (!TransactionForm.isLocked(draft)) {
                    startAction(viewModel.deleteTransaction(owner, targetId, fromForm = true))
                }
            },
            onDismiss = { showDeleteDialog = false },
        )
    }
}

/**
 * Date picker dengan rentang pilihan 1 Jan 2000 s.d. hari ini + 365 hari
 * ([TransactionDatePolicy]). Jam:menit transaksi dipertahankan oleh pemanggil.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDatePicker(
    current: Instant,
    zoneId: ZoneId,
    onPicked: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = remember(zoneId) { LocalDate.now(zoneId) }
    val maxDate = TransactionDatePolicy.maxPickable(today)
    val initial = TransactionDatePolicy.initialPickerDate(current.atZone(zoneId).toLocalDate(), today)
    val selectable = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                TransactionDatePolicy.isPickable(TransactionDatePolicy.pickerMillisToDate(utcTimeMillis), today)

            override fun isSelectableYear(year: Int): Boolean =
                year in TransactionDatePolicy.MIN_PICKABLE.year..maxDate.year
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.let(TransactionDatePolicy::dateToPickerMillis),
        initialDisplayedMonthMillis = TransactionDatePolicy.dateToPickerMillis(initial ?: today),
        yearRange = TransactionDatePolicy.MIN_PICKABLE.year..maxDate.year,
        selectableDates = selectable,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onPicked(TransactionDatePolicy.pickerMillisToDate(it)) } ?: onDismiss() },
            ) { Text("Pilih", color = AppColors.SlateBlue, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = AppColors.SlateBlue) }
        },
    ) {
        DatePicker(state = state)
    }
}

/** Tombol jenis transaksi (padanan `_TypeChip` Flutter). */
@Composable
private fun TypeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadius.Field)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) color.copy(alpha = 0.16f) else AppColors.CardWhite)
            .border(1.4.dp, if (selected) color else AppColors.GreyishBlue.copy(alpha = 0.4f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val tint = if (selected) color else AppColors.DarkNavy
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.height(6.dp))
        Text(label, color = tint, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
private fun DateButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(AppRadius.Field)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.CardWhite)
            .border(1.dp, AppColors.GreyishBlue.copy(alpha = 0.5f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = AppColors.SlateBlue, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = AppColors.DarkNavy, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = AppColors.DarkNavy.copy(alpha = 0.5f))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = AppColors.DarkNavy.copy(alpha = 0.7f), fontSize = 13.sp)
    Spacer(Modifier.height(8.dp))
}

/**
 * Warna field form (Flutter `_inputDecoration`): latar putih, garis
 * GreyishBlue 50%, garis fokus SlateBlue, error merah palet.
 */
@Composable
private fun formFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = AppColors.DarkNavy,
    unfocusedTextColor = AppColors.DarkNavy,
    disabledTextColor = AppColors.DarkNavy.copy(alpha = 0.6f),
    focusedContainerColor = AppColors.CardWhite,
    unfocusedContainerColor = AppColors.CardWhite,
    disabledContainerColor = AppColors.CardWhite,
    errorContainerColor = AppColors.CardWhite,
    focusedBorderColor = AppColors.SlateBlue,
    unfocusedBorderColor = AppColors.GreyishBlue.copy(alpha = 0.5f),
    disabledBorderColor = AppColors.GreyishBlue.copy(alpha = 0.3f),
    errorBorderColor = AppColors.Expense,
    focusedPlaceholderColor = AppColors.GreyishBlue,
    unfocusedPlaceholderColor = AppColors.GreyishBlue,
    cursorColor = AppColors.SlateBlue,
    errorCursorColor = AppColors.Expense,
    errorSupportingTextColor = AppColors.Expense,
)
