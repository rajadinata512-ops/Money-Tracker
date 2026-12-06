package com.example.moneytracker.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.moneytracker.utils.FirebaseErrorMapper
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/**
 * Mengambil ID token Google lewat Credential Manager (API resmi Android
 * pengganti Google Sign-In lama yang sudah deprecated).
 *
 * Alur:
 * 1. Tampilkan lembar "pilih akun Google" milik sistem Android.
 * 2. Pengguna memilih akun -> sistem mengembalikan `CustomCredential`.
 * 3. Ambil `idToken` dari credential itu.
 * 4. `AuthRepository` menukar `idToken` menjadi login Firebase.
 *
 * Opsi yang dipakai: [GetSignInWithGoogleOption] — opsi khusus tombol
 * "Sign in with Google". Dibanding `GetGoogleIdOption` (lembar bawah
 * otomatis), opsi tombol ini bisa menampilkan SEMUA akun di HP, termasuk
 * menambah akun baru bila belum ada.
 *
 * Nonce tidak diisi: nonce bersifat opsional dan baru berguna jika ada
 * server sendiri yang memverifikasi token. Di aplikasi ini token
 * diverifikasi langsung oleh Firebase Authentication.
 */
class GoogleCredentialDataSource(private val appContext: Context) {

    private val credentialManager: CredentialManager = CredentialManager.create(appContext)

    /**
     * @param activityContext Context Activity yang sedang tampil. Wajib
     *   Activity (bukan Application) supaya lembar pilih akun bisa muncul.
     * @return ID token Google, atau `null` jika pengguna membatalkan.
     * @throws GoogleSignInNotConfiguredException jika `default_web_client_id`
     *   tidak ada di google-services.json.
     * @throws GoogleSignInInvalidResponseException jika respons bukan
     *   credential Google yang dikenali.
     * @throws androidx.credentials.exceptions.GetCredentialException untuk
     *   kegagalan lain (tidak ada akun, SHA-1 belum didaftarkan, dll.).
     */
    suspend fun requestIdToken(activityContext: Context): String? {
        val webClientId = findWebClientId() ?: throw GoogleSignInNotConfiguredException()

        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(
            serverClientId = webClientId,
        ).build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        val response = try {
            credentialManager.getCredential(context = activityContext, request = request)
        } catch (e: GetCredentialException) {
            // Yang dicatat HANYA nama kelas + pesan error dari Credential Manager
            // (berisi kode seperti "[16]" atau "[28444]"), tidak pernah token/email.
            Log.w(TAG, "getCredential gagal: ${e::class.simpleName}: ${e.message}")
            // Di Android 13 ke bawah, Google Play services kadang melaporkan masalah
            // konfigurasi/akun sebagai "dibatalkan" (mis. "[16] Account reauth failed").
            // Hanya pembatalan murni yang dianggap batal; sisanya diteruskan sebagai error.
            if (e is GetCredentialCancellationException &&
                !FirebaseErrorMapper.isGoogleSetupProblem(e.message)
            ) {
                return null
            }
            throw e
        }

        val credential = response.credential
        if (credential is CustomCredential && credential.type in GOOGLE_CREDENTIAL_TYPES) {
            return try {
                GoogleIdTokenCredential.createFrom(credential.data).idToken
            } catch (e: GoogleIdTokenParsingException) {
                throw GoogleSignInInvalidResponseException(e)
            }
        }
        throw GoogleSignInInvalidResponseException(null)
    }

    /**
     * Menghapus status credential yang diingat Credential Manager, supaya
     * setelah logout lembar pilih akun tidak langsung memakai akun lama.
     * Kegagalan di sini tidak boleh menggagalkan logout, jadi ditelan.
     */
    suspend fun clearCredentialState() {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            // Sengaja diabaikan: sesi Firebase sudah keluar.
        }
    }

    /**
     * Membaca resource `default_web_client_id`. Resource ini DIBUAT OTOMATIS
     * oleh plugin google-services dari bagian `oauth_client` (client_type 3
     * = Web client) di google-services.json.
     *
     * Sengaja dicari berdasarkan nama (bukan `R.string.default_web_client_id`)
     * agar project TETAP bisa di-build walaupun google-services.json lama
     * belum memuat Web client. Jika belum ada, pengguna mendapat pesan yang
     * jelas, bukan build error.
     */
    @SuppressLint("DiscouragedApi")
    private fun findWebClientId(): String? {
        val resId = appContext.resources.getIdentifier(
            WEB_CLIENT_ID_RESOURCE,
            "string",
            appContext.packageName,
        )
        if (resId == 0) return null
        return appContext.getString(resId).takeIf { it.isNotBlank() }
    }

    private companion object {
        const val TAG = "MoneyTrackerAuth"
        const val WEB_CLIENT_ID_RESOURCE = "default_web_client_id"

        /**
         * Dua tipe credential Google: dari lembar bawah biasa dan dari
         * tombol "Sign in with Google" (SIWG). Keduanya berisi ID token.
         */
        val GOOGLE_CREDENTIAL_TYPES = setOf(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL,
        )
    }
}

/** `default_web_client_id` tidak ditemukan: konfigurasi Firebase belum lengkap. */
class GoogleSignInNotConfiguredException :
    Exception("default_web_client_id tidak ditemukan di google-services.json")

/** Credential Manager mengembalikan sesuatu yang bukan ID token Google. */
class GoogleSignInInvalidResponseException(cause: Throwable?) :
    Exception("Respons credential Google tidak dikenali", cause)
