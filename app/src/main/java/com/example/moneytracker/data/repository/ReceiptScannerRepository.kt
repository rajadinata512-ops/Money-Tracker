package com.example.moneytracker.data.repository

import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.remote.ReceiptImageLoader
import com.example.moneytracker.domain.ReceiptCostParserAdapter
import com.example.moneytracker.domain.ReceiptErrorMapper
import com.example.moneytracker.domain.ReceiptFields
import com.example.moneytracker.domain.ReceiptParseResult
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

/** Kontrak lama scanner tetap sama; hasil HANYA mengisi form. */
interface ReceiptScanner {
    suspend fun scan(imageUri: String): ScannedReceipt
    fun release(imageUri: String)
}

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
        return when (val parsed = ReceiptCostParserAdapter.parse(response.text, LocalDate.now(zoneId()))) {
            is ReceiptParseResult.Success -> parsed.receipt
            is ReceiptParseResult.Failure -> throw ReceiptScanException(parsed.error)
        }
    }

    override fun release(imageUri: String) {
        imageLoader.deleteCameraFile(imageUri)
    }

    companion object {
        const val MODEL_NAME = "gemini-3.5-flash-lite"
        const val TIMEOUT_MS = 60_000L

        /** Rincian item dan ringkasan inti wajib; angka yang tak terbaca boleh null. */
        private val RESPONSE_SCHEMA: Schema = Schema.obj(
            mapOf(
                ReceiptFields.IS_RECEIPT to Schema.boolean(),
                ReceiptFields.TITLE to Schema.string(),
                ReceiptFields.ITEMS to Schema.array(Schema.string()),
                ReceiptFields.AMOUNT to Schema.long(),
                ReceiptFields.CATEGORY to Schema.enumeration(TransactionCategories.EXPENSE),
                ReceiptFields.DATE to Schema.string(),
                "rincianItem" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "nama" to Schema.string(),
                            "jumlah" to Schema.long(nullable = true),
                            "hargaSatuan" to Schema.long(nullable = true),
                            "jumlahHarga" to Schema.long(nullable = true),
                        ),
                    ),
                ),
                "subtotal" to Schema.long(nullable = true),
                "pajak" to Schema.long(nullable = true),
                "pb1" to Schema.long(nullable = true),
                "ppn" to Schema.long(nullable = true),
                "biayaLayanan" to Schema.long(),
                "biayaAdministrasi" to Schema.long(),
                "biayaTambahan" to Schema.array(
                    Schema.obj(mapOf("nama" to Schema.string(), "nominal" to Schema.long())),
                ),
                "diskon" to Schema.long(),
                "pembulatan" to Schema.long(),
                "grandTotal" to Schema.long(nullable = true),
            ),
            optionalProperties = listOf(
                "biayaLayanan",
                "biayaAdministrasi", "biayaTambahan", "diskon", "pembulatan",
            ),
        )
    }
}
