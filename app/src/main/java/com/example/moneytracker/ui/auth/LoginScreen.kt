package com.example.moneytracker.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moneytracker.domain.AuthValidator
import com.example.moneytracker.ui.theme.AppColors
import com.example.moneytracker.ui.theme.AppRadius
import com.example.moneytracker.ui.theme.MoneyTrackerTheme
import com.example.moneytracker.viewmodel.BusyAction

/** Validasi email tampil setelah kolom kehilangan fokus / submit; teks tetap rememberSaveable. */
@Composable
fun LoginScreen(
    busy: BusyAction?,
    isGuestUpgrade: Boolean,
    startInRegisterMode: Boolean,
    onSubmit: (email: String, password: String, isRegisterMode: Boolean) -> Unit,
    onGoogleClick: () -> Unit,
    onGuestClick: () -> Unit,
    onForgotPasswordClick: (currentEmail: String) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var isRegisterMode by rememberSaveable { mutableStateOf(startInRegisterMode) }
    var email by rememberSaveable { mutableStateOf("") }
    // Password tidak disimpan ke Bundle.
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember(isRegisterMode) { mutableStateOf("") }
    var confirmPasswordVisible by remember(isRegisterMode) { mutableStateOf(false) }
    var confirmationTouched by remember(isRegisterMode) { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var emailFocusedOnce by rememberSaveable { mutableStateOf(false) }
    var emailBlurred by rememberSaveable { mutableStateOf(false) }
    var passwordTouched by rememberSaveable { mutableStateOf(false) }
    var submitAttempted by rememberSaveable { mutableStateOf(false) }

    val isBusy = busy != null
    val emailError = if (emailBlurred || submitAttempted) AuthValidator.validateEmail(email) else null
    val passwordError = if (passwordTouched || submitAttempted) AuthValidator.validatePassword(password) else null
    val focusManager = LocalFocusManager.current
    val passwordFocus = remember { FocusRequester() }
    val confirmationFocus = remember { FocusRequester() }
    val confirmationError = if (isRegisterMode && (confirmationTouched || submitAttempted)) {
        when {
            confirmPassword.isEmpty() -> "Masukkan ulang password."
            confirmPassword != password -> "Password tidak sama."
            else -> null
        }
    } else null
    val confirmationMatches = confirmPassword.isNotEmpty() && confirmPassword == password

    fun submit() {
        focusManager.clearFocus()
        submitAttempted = true
        if (isBusy) return
        if (isRegisterMode && !confirmationMatches) return
        if (AuthValidator.validateEmail(email) == null && AuthValidator.validatePassword(password) == null) {
            onSubmit(email.trim(), password, isRegisterMode)
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = AppColors.OffWhite) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight).padding(horizontal = 28.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Header(isRegisterMode, isGuestUpgrade)
                Spacer(Modifier.height(40.dp))
                LabeledField("Email") {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
                            if (state.isFocused) emailFocusedOnce = true
                            else if (emailFocusedOnce) emailBlurred = true
                        }.semantics { contentType = ContentType.EmailAddress },
                        enabled = !isBusy,
                        singleLine = true,
                        placeholder = { Text("nama@email.com", fontSize = 14.sp) },
                        leadingIcon = { FieldIcon(Icons.Outlined.MailOutline) },
                        isError = emailError != null,
                        supportingText = if (emailError != null) { { Text(emailError) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                        shape = RoundedCornerShape(AppRadius.Button),
                        colors = loginFieldColors(),
                    )
                }
                Spacer(Modifier.height(18.dp))
                LabeledField("Password") {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; passwordTouched = true },
                        modifier = Modifier.fillMaxWidth().focusRequester(passwordFocus)
                            .semantics { contentType = ContentType.Password },
                        enabled = !isBusy,
                        singleLine = true,
                        placeholder = { Text("Minimal ${AuthValidator.MIN_PASSWORD_LENGTH} karakter", fontSize = 14.sp) },
                        leadingIcon = { FieldIcon(Icons.Outlined.Lock) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = !isBusy) {
                                Icon(
                                    if (passwordVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    contentDescription = if (passwordVisible) "Sembunyikan password" else "Tampilkan password",
                                    tint = AppColors.GreyishBlue,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = passwordError != null,
                        supportingText = if (passwordError != null) { { Text(passwordError) } } else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (isRegisterMode) ImeAction.Next else ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { if (isRegisterMode) confirmationFocus.requestFocus() },
                            onDone = { submit() },
                        ),
                        shape = RoundedCornerShape(AppRadius.Button),
                        colors = loginFieldColors(),
                    )
                }
                if (isRegisterMode) {
                    Spacer(Modifier.height(18.dp))
                    LabeledField("Konfirmasi Password") {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                confirmationTouched = true
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(confirmationFocus),
                            enabled = !isBusy,
                            singleLine = true,
                            placeholder = { Text("Masukkan ulang password", fontSize = 14.sp) },
                            leadingIcon = { FieldIcon(Icons.Outlined.Lock) },
                            trailingIcon = {
                                IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }, enabled = !isBusy) {
                                    Icon(
                                        if (confirmPasswordVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = if (confirmPasswordVisible) "Sembunyikan konfirmasi password" else "Tampilkan konfirmasi password",
                                        tint = AppColors.GreyishBlue,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                            visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            isError = confirmationError != null,
                            supportingText = when {
                                confirmationError != null -> { { Text(confirmationError) } }
                                confirmationMatches -> { { Text("Password sudah cocok.", color = AppColors.Income) } }
                                else -> null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            shape = RoundedCornerShape(AppRadius.Button),
                            colors = loginFieldColors(),
                        )
                    }
                }
                if (!isRegisterMode) {
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(
                            onClick = { onForgotPasswordClick(email) },
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Text("Lupa Password?", color = AppColors.SlateBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                } else {
                    Spacer(Modifier.height(24.dp))
                }
                Button(
                    onClick = { submit() },
                    enabled = !isBusy && (!isRegisterMode ||
                        (confirmationMatches && AuthValidator.validatePassword(password) == null)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    shape = RoundedCornerShape(AppRadius.Button),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.SlateBlue,
                        contentColor = AppColors.White,
                        disabledContainerColor = AppColors.SlateBlue.copy(alpha = 0.6f),
                        disabledContentColor = AppColors.White,
                    ),
                    elevation = null,
                ) {
                    if (busy == BusyAction.EMAIL) ButtonSpinner(AppColors.White, 22)
                    else Text(if (isRegisterMode) "Daftar" else "Login", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        if (isRegisterMode) "Sudah punya akun?" else "Belum punya akun?",
                        color = AppColors.DarkNavy.copy(alpha = 0.6f), fontSize = 13.sp,
                    )
                    TextButton(
                        onClick = { isRegisterMode = !isRegisterMode; submitAttempted = false },
                        enabled = !isBusy,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text(if (isRegisterMode) "Masuk" else "Daftar", color = AppColors.SlateBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OrDivider()
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = "Lanjutkan dengan Google",
                    icon = null,
                    isLoading = busy == BusyAction.GOOGLE,
                    enabled = !isBusy,
                    onClick = onGoogleClick,
                )
                if (!isGuestUpgrade) {
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = "Lanjutkan sebagai Tamu",
                        icon = Icons.Rounded.PersonOutline,
                        isLoading = busy == BusyAction.GUEST,
                        enabled = !isBusy,
                        onClick = onGuestClick,
                    )
                }
                Spacer(Modifier.height(48.dp))
            }
            if (onBack != null) {
                IconButton(onClick = onBack, enabled = !isBusy, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = AppColors.DarkNavy)
                }
            }
        }
    }
}

@Composable
private fun Header(isRegisterMode: Boolean, isGuestUpgrade: Boolean) {
    Column {
        Box(
            Modifier.size(64.dp).background(AppColors.SlateBlue.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.AccountBalanceWallet, null, tint = AppColors.SlateBlue, modifier = Modifier.size(32.dp)) }
        Spacer(Modifier.height(24.dp))
        Text(if (isRegisterMode) "Buat Akun Baru" else "Selamat Datang", color = AppColors.DarkNavy, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                isRegisterMode && isGuestUpgrade -> "Daftarkan akun tamu Anda. Semua transaksi tamu tetap tersimpan di akun baru."
                isRegisterMode -> "Daftar untuk mulai mencatat keuanganmu."
                else -> "Masuk untuk melanjutkan pencatatan keuanganmu."
            }, color = AppColors.DarkNavy.copy(alpha = 0.6f), fontSize = 14.sp,
        )
    }
}

@Composable
private fun LabeledField(label: String, content: @Composable () -> Unit) {
    Column {
        Text(label, color = AppColors.DarkNavy, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun FieldIcon(icon: ImageVector) {
    Icon(icon, null, tint = AppColors.GreyishBlue, modifier = Modifier.size(20.dp))
}

@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = AppColors.GreyishBlue.copy(alpha = 0.5f))
        Text(
            "atau", modifier = Modifier.padding(horizontal = 12.dp),
            color = AppColors.DarkNavy.copy(alpha = 0.5f), fontSize = 12.sp,
        )
        HorizontalDivider(Modifier.weight(1f), color = AppColors.GreyishBlue.copy(alpha = 0.5f))
    }
}

/** Tombol login asli: spinner saat Google atau Tamu sedang diproses. */
@Composable
private fun SecondaryButton(
    text: String,
    icon: ImageVector?,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.Button),
        border = BorderStroke(1.dp, AppColors.GreyishBlue.copy(alpha = 0.8f)),
        contentPadding = PaddingValues(vertical = 14.dp, horizontal = 16.dp),
    ) {
        if (isLoading) {
            ButtonSpinner(color = AppColors.SlateBlue, size = 18)
        } else {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = AppColors.DarkNavy, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = AppColors.DarkNavy, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun ButtonSpinner(color: Color, size: Int) {
    CircularProgressIndicator(color = color, strokeWidth = 2.5.dp, modifier = Modifier.size(size.dp))
}

@Composable
internal fun loginFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = AppColors.DarkNavy,
    unfocusedTextColor = AppColors.DarkNavy,
    disabledTextColor = AppColors.DarkNavy.copy(alpha = 0.6f),
    focusedContainerColor = AppColors.OffWhite,
    unfocusedContainerColor = AppColors.OffWhite,
    disabledContainerColor = AppColors.OffWhite,
    errorContainerColor = AppColors.OffWhite,
    focusedBorderColor = AppColors.SlateBlue,
    unfocusedBorderColor = AppColors.GreyishBlue,
    disabledBorderColor = AppColors.GreyishBlue.copy(alpha = 0.5f),
    errorBorderColor = AppColors.Expense,
    focusedPlaceholderColor = AppColors.GreyishBlue,
    unfocusedPlaceholderColor = AppColors.GreyishBlue,
    cursorColor = AppColors.SlateBlue,
    errorCursorColor = AppColors.Expense,
    errorSupportingTextColor = AppColors.Expense,
)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun LoginScreenPreview() {
    MoneyTrackerTheme {
        LoginScreen(null, false, false, { _, _, _ -> }, {}, {}, {}, null)
    }
}
