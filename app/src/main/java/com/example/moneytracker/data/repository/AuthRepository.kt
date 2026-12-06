package com.example.moneytracker.data.repository

import com.example.moneytracker.data.model.SessionUser
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

/**
 * Semua akses ke Firebase Authentication lewat kelas ini.
 *
 * Tahap 2 hanya berisi fungsi yang dibutuhkan untuk menguji koneksi:
 * memantau sesi dan login tamu (anonymous). Tahap 3 akan MENAMBAHKAN login
 * email, registrasi + account linking, reset password, dan logout pada
 * kelas yang sama.
 *
 * Padanan Flutter: bagian AUTH di `firestore_service.dart` +
 * listener di `auth_provider.dart`.
 */
class AuthRepository(private val auth: FirebaseAuth) {

    /** Pengguna yang login saat ini, atau `null` bila belum ada sesi. */
    val currentUser: SessionUser?
        get() = auth.currentUser?.toSessionUser()

    /**
     * Aliran status login secara real-time (setara `authStateChanges()` Flutter).
     * Firebase langsung memanggil listener sekali saat didaftarkan, sehingga
     * nilai pertama = status sesi saat ini. Listener dilepas otomatis saat
     * pengumpul Flow berhenti (mis. ViewModel dihancurkan).
     */
    fun observeSession(): Flow<SessionUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.toSessionUser())
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    /**
     * Login sebagai tamu. Melempar exception Firebase bila gagal (mis.
     * Anonymous belum diaktifkan di Console, atau tidak ada internet);
     * pemanggil menerjemahkannya lewat `FirebaseErrorMapper`.
     */
    suspend fun signInAnonymously(): SessionUser {
        val result = auth.signInAnonymously().await()
        return result.user?.toSessionUser()
            ?: error("Login tamu berhasil tetapi data pengguna kosong")
    }

    private fun FirebaseUser.toSessionUser() = SessionUser(
        uid = uid,
        email = email,
        isAnonymous = isAnonymous,
    )
}
