package com.example.moneytracker.data.repository

import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.remote.ReceiptImageLoader
import com.example.moneytracker.domain.ReceiptErrorMapper
import com.example.moneytracker.domain.ReceiptFields
import com.example.moneytracker.domain.ReceiptParseResult
import com.example.moneytracker.domain.ReceiptParser
import com.example.moneytracker.domain.ReceiptPrompt
import com.example.moneytracker.domain.TransactionCategories
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.time.LocalDate
import java.time.ZoneId

/** Pembaca struk. Antarmuka supaya ViewModel bisa diuji dengan pembaca palsu. */
interface ReceiptScanner {
    /**
     * @param imageUri URI content:// foto struk.
     * @throws ReceiptScanException pesan sudah siap tampil.
     */
    suspend fun scan(imageUri: String): ScannedReceipt

    /**
     * Foto [imageUri] tidak dipakai lagi: jika itu foto KAMERA sementara milik
     * aplikasi, hapus. Foto galeri tidak pernah disentuh. Aman dipanggil
     * berkali-kali dan tidak pernah melempar pengecualian.
     * Dipanggil ReceiptScanViewModel setiap scan selesai: berhasil, gagal,
     * dibatalkan, ditolak karena scan lain berjalan, atau sesi berganti.
     */
    fun release(imageUri: String)
}

/**
 * Scan struk lewat Gemini — pengganti `ReceiptScannerService` Flutter (B17).
 *
 * Flutter memanggil Gemini dengan API key yang ditanam di aplikasi
 * (`--dart-define`), yang bisa diekstrak dari APK. Di sini permintaan lewat
 * **Firebase AI Logic** (Gemini Developer API): TIDAK ADA API key Gemini di
 * kode, `strings.xml`, BuildConfig, maupun repository. Setiap permintaan
 * membawa token **App Check** (lihat `AppCheckSetup`).
 *
 * `useLimitedUseAppCheckTokens = true`: SDK membuat token App Check
 * *limited-use* BARU untuk setiap permintaan (tidak di-cache), berlaku
 * (TTL) 5 menit. Token itu baru benar-benar DIKONSUMSI (hanya bisa dipakai
 * sekali) setelah diverifikasi JIKA **Replay protection** diberlakukan
 * (Enforced) di Firebase Console untuk Firebase AI Logic. Selama replay
 * protection belum Enforced, token yang sama masih bisa dipakai ulang sampai
 * TTL-nya habis. Pengaturan Console: lihat TAHAP_7_SCAN.md bagian 3D.
 * Syarat SDK (BoM 34.14.0+ / App Check 19.1.0+) terpenuhi: BoM 35.2.0.
 *
 * Asal angka & pilihan:
 * - Model [MODEL_NAME] `gemini-3.5-flash-lite`: model Flutter; per 7 Des 2026
 *   masih "featured" di daftar model Firebase AI Logic, tanpa tanggal
 *   penghentian, dan tidak wajib billing (paket Spark).
 * - `temperature` SENGAJA tidak dicantumkan di `generationConfig` (begitu
 *   juga topK / topP). Flutter memakai 0,1, tetapi menurut dokumentasi
 *   Firebase AI Logic (Model parameters) model Gemini 3.x penggunaan umum
 *   tidak mendukung ketiga parameter itu dan mengabaikannya, dan
 *   dokumentasi meminta parameter tersebut dihapus dari kode.
 * - `responseSchema` membatasi STRUKTUR jawaban (field, tipe, daftar
 *   kategori). Schema tidak menjamin ISI yang dibaca dari foto benar,
 *   jadi jawaban tetap divalidasi ReceiptParser dan pengguna tetap
 *   memeriksa form sebelum menyimpan.
 * - JSON dipaksa dengan `responseSchema` (Flutter hanya `responseMimeType`);
 *   kategori dibatasi ke daftar pengeluaran lewat enum.
 * - [TIMEOUT_MS] 60 detik: batas tunggu agar dialog proses tidak berputar
 *   selamanya di jaringan buruk (Flutter tanpa batas).
 *
 * Hasil hanya untuk mengisi form; TIDAK disimpan otomatis.
 */
class ReceiptScannerRepository(
    private val imageLoader: ReceiptImageLoader,
    private val zoneId: () -> ZoneId = { ZoneId.systemDefault() },
) : ReceiptScanner {

    private val model: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI(), useLimitedUseAppCheckTokens = true)
            .generativeModel(
                modelName = MODEL_NAME,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = RESPONSE_SCHEMA
                },
            )
    }

    override suspend fun scan(imageUri: String): ScannedReceipt {
        val jpeg = imageLoader.loadJpeg(imageUri)
        val response = try {
            withTimeout(TIMEOUT_MS) {
                model.generateContent(
                    content {
                        inlineData(jpeg, "image/jpeg")
                        text(ReceiptPrompt.build())
                    },
                )
            }
        } catch (e: TimeoutCancellationException) {
            throw ReceiptScanException(ReceiptScanError.TIMEOUT, e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ReceiptScanException(ReceiptErrorMapper.map(e), e)
        }
        return when (val parsed = ReceiptParser.parse(response.text, LocalDate.now(zoneId()))) {
            is ReceiptParseResult.Success -> parsed.receipt
            is ReceiptParseResult.Failure -> throw ReceiptScanException(parsed.error)
        }
    }

    /** Foto kamera sementara dihapus (privasi: struk tidak tertinggal di HP). */
    override fun release(imageUri: String) {
        imageLoader.deleteCameraFile(imageUri)
    }

    companion object {
        const val MODEL_NAME = "gemini-3.5-flash-lite"
        const val TIMEOUT_MS = 60_000L

        /**
         * Bentuk jawaban yang DIPAKSA ke model. Semua field wajib; tanggal
         * berupa string (kosong jika tidak terbaca) dan divalidasi ReceiptParser.
         */
        private val RESPONSE_SCHEMA: Schema = Schema.obj(
            mapOf(
                ReceiptFields.IS_RECEIPT to Schema.boolean(),
                ReceiptFields.TITLE to Schema.string(),
                ReceiptFields.ITEMS to Schema.array(Schema.string()),
                ReceiptFields.AMOUNT to Schema.long(),
                ReceiptFields.CATEGORY to Schema.enumeration(TransactionCategories.EXPENSE),
                ReceiptFields.DATE to Schema.string(),
            ),
        )
    }
}
