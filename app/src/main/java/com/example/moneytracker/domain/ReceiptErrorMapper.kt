package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ReceiptScanError
import java.io.IOException

/**
 * Error dari SDK Firebase AI Logic -> [ReceiptScanError] (pesan ramah).
 *
 * Dicocokkan dari NAMA kelas pengecualian (mis. `QuotaExceededException`)
 * dan pesannya, bukan dari tipe kelas, supaya logika ini murni Kotlin (bisa
 * diuji tanpa SDK) dan tidak rusak jika SDK menambah subkelas baru.
 * Seluruh rantai `cause` diperiksa.
 *
 * Sumber pesan server: dokumentasi App Check Firebase AI Logic menyebut
 * permintaan tanpa token App Check yang sah ditolak 403 `PERMISSION_DENIED`.
 */
object ReceiptErrorMapper {

    fun map(error: Throwable): ReceiptScanError {
        val chain = generateSequence(error) { it.cause }.take(8).toList()
        val names = chain.joinToString(" ") { it.javaClass.simpleName }
        val text = chain.joinToString(" ") { it.message.orEmpty() }.lowercase()
        return when {
            "Timeout" in names -> ReceiptScanError.TIMEOUT
            "QuotaExceeded" in names || "resource_exhausted" in text || "quota" in text -> ReceiptScanError.QUOTA
            "PromptBlocked" in names || "ResponseStopped" in names || "ContentBlocked" in names -> ReceiptScanError.BLOCKED
            "ServiceDisabled" in names || "APINotConfigured" in names ||
                "service_disabled" in text || "has not been used" in text || "is disabled" in text ->
                ReceiptScanError.NOT_ENABLED
            "app check" in text || "appcheck" in text || "app_check" in text ||
                "permission_denied" in text || Regex("\\b403\\b").containsMatchIn(text) -> ReceiptScanError.APP_CHECK
            chain.any { it is IOException } -> ReceiptScanError.NETWORK
            else -> ReceiptScanError.UNKNOWN
        }
    }
}
