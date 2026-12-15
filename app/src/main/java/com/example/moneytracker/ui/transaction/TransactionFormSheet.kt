package com.example.moneytracker.ui.transaction

import androidx.compose.foundation.layout.fillMaxHeight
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
import com.example.moneytracker.domain.TransactionValidator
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

/** Menolak aksi baru saat ViewModel sedang melakukan permintaan lain. */
private const val MSG_NOT_STARTED = "Belum bisa diproses. Tunggu operasi sebelumnya selesai, lalu coba lagi."

/** Hasil tidak diketahui setelah proses mati: jangan pernah membuat ID dokumen baru. */
private const val MSG_UNKNOWN_RESULT =
    "Hasil penyimpanan sebelumnya belum diketahui (aplikasi sempat ditutup). Periksa riwayat transaksi. " +
        "Menyimpan lagi dari form ini menimpa transaksi yang sama, tidak membuat transaksi ganda."

/**
 * Desain form asli Tahap 10 dipertahankan: TypeChip, banner scan, warna field,
 * tombol tanggal dan spinner simpan. Hanya ditambah Catatan (opsional).
 * Seluruh mutasi tetap melalui ViewModel dengan SessionKey dan ID stabil.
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
    categoryTransactions: List<TransactionModel> = emptyList(),
) {
    val draftSaver = remember(owner, targetId) {
        Saver<MutableState<TransactionFormDraft>, TransactionFormDraft>(
            save = { it.value },
            restore = { saved ->
                mutableStateOf(TransactionForm.draftFor(saved, owner.uid, targetId, existing, Instant.now()))
            },
        )
    }
    var draft by rememberSaveable(owner, targetId, saver = draftSaver) {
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
    val requests by viewModel.formRequests.collectAsStateWithLifecycle()
    val locked = TransactionForm.isLocked(draft)
    val waiting = draft.requestId != null
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        // Original protection: swipe and system Back cannot hide a pending write.
        confirmValueChange = { target -> target != SheetValue.Hidden || draft.requestId == null },
    )

    LaunchedEffect(draft.requestId, requests) {
        val id = draft.requestId ?: return@LaunchedEffect
        when (val request = requests[id]?.takeIf { it.owner == owner }) {
            is FormRequestState.Running -> Unit
            is FormRequestState.Finished -> {
                viewModel.consumeFormRequest(id)
                draft = if (request.succeeded) {
                    draft.copy(requestId = null, closing = true)
                } else {
                    draft.copy(requestId = null, message = request.errorMessage ?: MSG_NOT_STARTED)
                }
            }
            null -> draft = draft.copy(requestId = null, message = MSG_UNKNOWN_RESULT)
        }
    }
    LaunchedEffect(draft.closing) {
        if (draft.closing) {
            sheetState.hide()
            onDismiss()
        }
    }
    val closeMissing = TransactionForm.shouldCloseForMissingTarget(draft, listLoaded, existing != null)
    LaunchedEffect(closeMissing) {
        if (closeMissing) draft = draft.copy(closing = true)
    }

    fun updateInput(transform: (TransactionFormInput) -> TransactionFormInput) {
        if (!TransactionForm.isLocked(draft)) {
            draft = draft.copy(input = transform(draft.input), message = null)
        }
    }
    fun startAction(id: String?) {
        draft = if (id == null) draft.copy(message = MSG_NOT_STARTED)
        else draft.copy(requestId = id, message = null)
    }
    fun submit() {
        if (TransactionForm.isLocked(draft)) return
        draft = draft.copy(submitted = true, message = null)
        if (TransactionForm.validate(draft.input).hasAny) return
        val payload = TransactionForm.toDraft(draft.input)
        if (targetId == null && draft.fromScan) {
            val history = com.example.moneytracker.viewmodel.TransactionListState.visibleFor(
                viewModel.listState.value, owner,
            ) as? com.example.moneytracker.viewmodel.TransactionListState.Ready
            if (history == null) {
                draft = draft.copy(message = "Riwayat transaksi belum tersedia. Silakan coba lagi.")
                return
            }
            val duplicate = scanned?.let {
                com.example.moneytracker.domain.ReceiptDuplicateCheck.find(
                    history.items, it, zoneId, draft.reservedTransactionId,
                )
            } ?: com.example.moneytracker.domain.ReceiptDuplicateCheck.find(
                history.items, payload, zoneId, draft.reservedTransactionId,
            )
            if (duplicate != null) {
                draft = draft.copy(message = com.example.moneytracker.domain.ReceiptDuplicateCheck.MESSAGE)
                return
            }
        }
        if (targetId == null) {
            val id = draft.reservedTransactionId
                ?: viewModel.reserveTransactionId(owner)?.also { draft = draft.copy(reservedTransactionId = it) }
            if (id == null) startAction(null)
            else startAction(viewModel.addTransaction(owner, payload, fromForm = true, transactionId = id))
        } else {
            startAction(viewModel.updateTransaction(owner, targetId, payload, fromForm = true))
        }
    }

    val input = draft.input
    val errors = if (draft.submitted) TransactionForm.validate(input) else TransactionFormErrors()
    val noteTooLong = input.note.trim().length > TransactionValidator.MAX_NOTE_LENGTH

    ModalBottomSheet(
        onDismissRequest = { if (!locked) onDismiss() },
        sheetState = sheetState,
        containerColor = AppColors.OffWhite,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.80f).dp)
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
                    IconButton(onClick = { showDeleteDialog = true }, enabled = !locked) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Hapus Transaksi", tint = AppColors.Expense)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (draft.fromScan) {
                ScanPrefillBanner(dateMissing = draft.scanDateMissing)
                Spacer(Modifier.height(16.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TypeChip(
                    label = TransactionType.EXPENSE.label,
                    icon = Icons.Rounded.ArrowDownward,
                    selected = input.type == TransactionType.EXPENSE,
                    color = AppColors.Expense,
                    enabled = !locked,
                    onClick = { updateInput { TransactionForm.changeType(it, TransactionType.EXPENSE) } },
                    modifier = Modifier.weight(1f),
                )
                TypeChip(
                    label = TransactionType.INCOME.label,
                    icon = Icons.Rounded.ArrowUpward,
                    selected = input.type == TransactionType.INCOME,
                    color = AppColors.Income,
                    enabled = !locked,
                    onClick = { updateInput { TransactionForm.changeType(it, TransactionType.INCOME) } },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = input.title,
                onValueChange = { text -> updateInput { it.copy(title = text.replace('\n', ' ').replace('\r', ' ')) } },
                modifier = Modifier.fillMaxWidth(),
                enabled = !locked,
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
                enabled = !locked,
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
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionCategories.forType(input.type).forEach { category ->
                    val selected = category == input.selectedCategory
                    FilterChip(
                        selected = selected,
                        onClick = { updateInput { it.copy(selectedCategory = category) } },
                        enabled = !locked,
                        label = { Text(category, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        shape = RoundedCornerShape(AppRadius.Chip),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AppColors.CardWhite,
                            labelColor = AppColors.DarkNavy,
                            selectedContainerColor = AppColors.SlateBlue,
                            selectedLabelColor = AppColors.White,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = !locked,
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
                    enabled = !locked,
                    singleLine = true,
                    placeholder = { Text("Nama kategori (wajib diisi)") },
                    isError = errors.category != null,
                    supportingText = if (errors.category != null) { { Text(errors.category) } } else null,
                    shape = RoundedCornerShape(AppRadius.Field),
                    colors = formFieldColors(),
                )
                val query = TransactionCategories.normalizedName(input.customCategory)
                val suggestions = TransactionCategories.customNames(input.type, categoryTransactions)
                    .filter { query.isBlank() || it.contains(query, ignoreCase = true) }
                    .take(8)
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Kategori yang sudah digunakan", color = AppColors.DarkNavy, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { name ->
                            FilterChip(
                                selected = name == TransactionCategories.canonicalName(input.customCategory, input.type),
                                onClick = { updateInput { it.copy(customCategory = name) } },
                                enabled = !locked,
                                label = { Text(name, fontSize = 12.sp) },
                            )
                        }
                    }
                }
            } else if (errors.category != null) {
                Text(errors.category, color = AppColors.Expense, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))

            SectionLabel("Tanggal")
            DateButton(
                text = DateLabels.longDate(input.date.atZone(zoneId).toLocalDate()),
                enabled = !locked,
                onClick = { showDatePicker = true },
            )
            Spacer(Modifier.height(16.dp))

            SectionLabel("Catatan (opsional)")
            if (existing?.hasInvalidNote == true) {
                Text(
                    "Catatan tersimpan tidak dapat dibaca. Nominal tetap aman. " +
                        "Jika ingin menggantinya, isi catatan baru; data lama tidak diubah jika kolom ini dibiarkan kosong.",
                    color = AppColors.Expense,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(6.dp))
            }
            OutlinedTextField(
                value = input.note,
                onValueChange = { text -> updateInput { it.copy(note = text, preserveUnreadableNote = false) } },
                modifier = Modifier.fillMaxWidth(),
                enabled = !locked,
                placeholder = { Text("Rincian struk atau keterangan lain") },
                minLines = 3,
                maxLines = 8,
                isError = noteTooLong,
                supportingText = {
                    Column {
                        Text("${input.note.trim().length}/${TransactionValidator.MAX_NOTE_LENGTH} karakter")
                        if (noteTooLong) {
                            Text(
                                "Catatan ${if (draft.fromScan) "hasil scan " else "ini "}melebihi batas. " +
                                    "Rincian tidak dipotong otomatis; periksa dan ringkas sendiri sebelum menyimpan.",
                                color = AppColors.Expense,
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(AppRadius.Field),
                colors = formFieldColors(),
            )
            Spacer(Modifier.height(16.dp))

            draft.message?.let {
                Text(it, color = AppColors.Expense, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
            }
            errors.general?.let {
                // Includes validation errors such as note length > 3000.
                Text(it, color = AppColors.Expense, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
            }

            Button(
                onClick = ::submit,
                enabled = !locked,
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
                    CircularProgressIndicator(
                        color = AppColors.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp),
                    )
                } else {
                    Text(
                        if (targetId == null) "Simpan Transaksi" else "Simpan Perubahan",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss, enabled = !locked, modifier = Modifier.fillMaxWidth()) {
                Text("Batal", color = AppColors.SlateBlue)
            }
        }
    }

    if (showDatePicker) {
        TransactionDatePicker(
            current = draft.input.date,
            zoneId = zoneId,
            onPicked = { picked ->
                updateInput { it.copy(date = TransactionDatePolicy.withDate(it.date, picked, zoneId)) }
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
    if (showDeleteDialog && targetId != null) {
        DeleteTransactionDialog(
            title = draft.input.title,
            isBusy = locked,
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

/** Picker asli: rentang min/max, jam tersimpan, tanggal lama di luar rentang aman. */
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
                year in TransactionDatePolicy.MIN_PICKABLE.year..TransactionDatePolicy.maxPickable(today).year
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
                onClick = {
                    state.selectedDateMillis?.let { onPicked(TransactionDatePolicy.pickerMillisToDate(it)) }
                        ?: onDismiss()
                },
            ) { Text("Pilih", color = AppColors.SlateBlue, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = AppColors.SlateBlue) }
        },
    ) {
        DatePicker(state = state)
    }
}

/** TypeChip asli; warna, radius dan target sentuh tetap menggunakan tema. */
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
        modifier = Modifier.fillMaxWidth()
            .background(AppColors.CardWhite, shape)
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

/** Field colors from the actual Tahap 10 design, not generic Material defaults. */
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
