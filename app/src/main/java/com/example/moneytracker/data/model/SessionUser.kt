package com.example.moneytracker.data.model

/**
 * Ringkasan pengguna yang sedang login, terpisah dari kelas `FirebaseUser`
 * milik Firebase. Dengan begitu ViewModel & UI tidak bergantung langsung
 * pada SDK Firebase (lebih mudah diuji dan diganti).
 *
 * Padanan Flutter: `AuthProvider.user` / `uid` di `auth_provider.dart`.
 *
 * @property uid UID Firebase Authentication — kunci folder data pengguna di
 *   Firestore (`users/{uid}/transactions`).
 * @property email Email akun terdaftar; `null` untuk akun tamu (anonymous).
 * @property isAnonymous `true` bila login sebagai tamu.
 */
data class SessionUser(
    val uid: String,
    val email: String?,
    val isAnonymous: Boolean,
)
