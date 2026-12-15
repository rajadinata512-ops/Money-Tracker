package com.example.moneytracker.domain

import java.math.BigDecimal
import java.util.Locale
import java.text.NumberFormat

/**
 * Detail yang benar-benar TERBACA pada struk, bukan hasil penghitungan ulang.
 *
 * Komponen ini sengaja tidak mengakses Firebase, database, atau form transaksi.
 * Integrasi ke hasil scan harus dilakukan hanya setelah model/pemetaan Catatan
 * pada source Android Studio yang aktual bisa diverifikasi.
 */
data class ReceiptCostItem(
    val name: String,
    val quantity: Int? = null,
    val unitPrice: Long? = null,
    val printedLineTotal: Long? = null,
)

data class ReceiptExtraCharge(val label: String, val amount: Long)

data class ReceiptCostBreakdown(
    val items: List<ReceiptCostItem> = emptyList(),
    val printedSubtotal: Long? = null,
    val printedTax: Long? = null,
    val printedPb1: Long? = null,
    val printedPpn: Long? = null,
    val printedServiceCharge: Long? = null,
    val printedAdminFee: Long? = null,
    val printedExtraCharges: List<ReceiptExtraCharge> = emptyList(),
    val printedDiscount: Long? = null,
    val printedRounding: Long? = null,
    val printedGrandTotal: Long? = null,
    val legacyNominal: Long? = null,
) {
    /**
     * Gunakan total tercetak, bila ada. TIDAK menjumlah subtotal, pajak, atau item.
     * Kode pemanggil tetap wajib menerapkan TransactionValidator aslinya.
     */
    val suggestedAmount: Long?
        get() = (printedGrandTotal ?: legacyNominal)?.takeIf { it > 0L && it <= MAX_RUPIAH }

    /** Hanya menuliskan rincian yang tersedia; hasilnya adalah Catatan yang bisa diedit. */
    fun editableNotes(): String {
        val lines = mutableListOf<String>()
        items.forEach { item ->
            val safeName = item.name.trim().take(MAX_LABEL_LENGTH)
            if (safeName.isEmpty()) return@forEach
            val details = when {
                item.quantity != null && item.unitPrice != null ->
                    "${item.quantity}x ${rupiah(item.unitPrice)}"
                item.quantity != null && item.printedLineTotal != null ->
                    "${item.quantity}x; total ${rupiah(item.printedLineTotal)}"
                item.quantity != null -> "${item.quantity}x"
                item.unitPrice != null -> rupiah(item.unitPrice)
                item.printedLineTotal != null -> "total ${rupiah(item.printedLineTotal)}"
                else -> null
            }
            lines += if (details == null) "- $safeName" else "- $safeName ($details)"
        }

        val costs = mutableListOf<String>()
        // Nol pada biaya opsional tidak perlu memenuhi catatan.
        // Subtotal/total tetap dipertahankan; nilai yang disimpan tidak diubah.
        fun record(label: String, amount: Long?, showZero: Boolean = false) {
            if (amount != null && (showZero || amount != 0L)) {
                costs += "$label: ${rupiah(amount)}"
            }
        }
        record("Subtotal", printedSubtotal, showZero = true)
        record("Pajak", printedTax)
        record("PB1", printedPb1)
        record("PPN", printedPpn)
        record("Biaya layanan", printedServiceCharge)
        record("Biaya administrasi", printedAdminFee)
        printedExtraCharges.forEach {
            record(it.label.take(MAX_LABEL_LENGTH), it.amount)
        }
        if (printedDiscount != null && printedDiscount != 0L) {
            costs += "Diskon: -${rupiah(kotlin.math.abs(printedDiscount))}"
        }
        record("Pembulatan", printedRounding)
        record("Grand Total", printedGrandTotal, showZero = true)

        if (lines.isNotEmpty() && costs.isNotEmpty()) lines += ""
        lines += costs
        return lines.joinToString("\n")
    }

    private fun rupiah(amount: Long): String =
        (if (amount < 0L) "-Rp" else "Rp") +
            NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(kotlin.math.abs(amount))

    private companion object {
        const val MAX_LABEL_LENGTH = 150
        const val MAX_RUPIAH = 999_999_999_999L
    }
}

/**
 * Adapter defensif untuk peta JSON hasil model. Tidak pernah menebak angka yang
 * tidak ada. Field yang tidak valid dilewati; parser lama tetap diperlukan
 * untuk validasi struktur respons, status bukan-struk, kategori, dan tanggal.
 */
object ReceiptCostBreakdownReader {
    private const val MAX_RUPIAH = 999_999_999_999L
    private const val MAX_ITEMS = 200

    fun read(fields: Map<String, Any?>): ReceiptCostBreakdown {
        val detailedItems = (fields["rincianItem"] as? List<*>)
            ?.take(MAX_ITEMS)
            ?.mapNotNull { parseItem(it) }
            .orEmpty()
        val items = detailedItems.ifEmpty {
            (fields["items"] as? List<*>)
                ?.take(MAX_ITEMS)
                ?.mapNotNull { parseItem(it) }
                .orEmpty()
        }

        val otherRaw = field(fields, "biayaTambahan", "biaya_tambahan", "extraCharges")
        val extraCharges = when (otherRaw) {
            is List<*> -> otherRaw.take(MAX_ITEMS).mapNotNull { entry ->
                val map = entry.asFields() ?: return@mapNotNull null
                val amount = nonNegative(field(map, "nominal", "amount", "biaya")) ?: return@mapNotNull null
                val label = text(field(map, "nama", "label", "jenis"))
                    ?.let { "Biaya tambahan ($it)" } ?: "Biaya tambahan"
                ReceiptExtraCharge(label, amount)
            }
            else -> nonNegative(otherRaw)?.let { listOf(ReceiptExtraCharge("Biaya tambahan", it)) }.orEmpty()
        }

        return ReceiptCostBreakdown(
            items = items,
            printedSubtotal = nonNegative(field(fields, "subtotal", "subTotal")),
            printedTax = nonNegative(field(fields, "pajak", "tax")),
            printedPb1 = nonNegative(field(fields, "pb1", "PB1")),
            printedPpn = nonNegative(field(fields, "ppn", "PPN")),
            printedServiceCharge = nonNegative(field(fields, "biayaLayanan", "serviceCharge", "service_charge")),
            printedAdminFee = nonNegative(field(fields, "biayaAdministrasi", "biayaAdmin", "adminFee")),
            printedExtraCharges = extraCharges,
            printedDiscount = wholeRupiah(field(fields, "diskon", "discount")),
            printedRounding = wholeRupiah(field(fields, "pembulatan", "rounding")),
            printedGrandTotal = positive(field(fields, "grandTotal", "grand_total", "totalAkhir")),
            legacyNominal = positive(fields["nominal"]),
        )
    }

    private fun parseItem(raw: Any?): ReceiptCostItem? {
        if (raw is String) return text(raw)?.let { ReceiptCostItem(it) }
        val map = raw.asFields() ?: return null
        val name = text(field(map, "nama", "name", "item")) ?: return null
        val quantity = wholeRupiah(field(map, "jumlah", "quantity", "qty"))
            ?.takeIf { it in 1L..1_000_000L }?.toInt()
        // "harga" pada struk berjumlah > 1 dapat berarti jumlah keseluruhan.
        // Jangan diam-diam menyimpulkannya sebagai harga satuan.
        val explicitUnit = nonNegative(field(map, "hargaSatuan", "harga_satuan", "unitPrice"))
        val rawHarga = nonNegative(field(map, "harga"))
        val unit = explicitUnit ?: rawHarga.takeIf { quantity == null || quantity == 1 }
        val lineTotal = nonNegative(field(map, "jumlahHarga", "lineTotal", "totalItem"))
            ?: rawHarga.takeIf { quantity != null && quantity > 1 }
        return ReceiptCostItem(name, quantity, unit, lineTotal)
    }

    private fun field(fields: Map<String, Any?>, vararg names: String): Any? =
        names.firstNotNullOfOrNull { fields[it] }

    private fun text(raw: Any?): String? = (raw as? String)
        ?.replace(Regex("[\r\n\t]+"), " ")
        ?.trim()
        ?.take(150)
        ?.takeIf { it.isNotBlank() }

    private fun Any?.asFields(): Map<String, Any?>? =
        (this as? Map<*, *>)?.entries?.mapNotNull { (key, value) ->
            (key as? String)?.let { it to value }
        }?.toMap()

    private fun positive(raw: Any?): Long? = wholeRupiah(raw)?.takeIf { it > 0 }
    private fun nonNegative(raw: Any?): Long? = wholeRupiah(raw)?.takeIf { it >= 0 }

    private fun wholeRupiah(raw: Any?): Long? {
        val decimal = when (raw) {
            is BigDecimal -> raw
            is Number -> raw.toString().toBigDecimalOrNull()
            is String -> parseRupiahString(raw)
            else -> null
        } ?: return null
        return try {
            decimal.toBigIntegerExact().toString().toLongOrNull()?.takeIf { it in -MAX_RUPIAH..MAX_RUPIAH }
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun parseRupiahString(raw: String): BigDecimal? {
        var stripped = raw.trim().replace(Regex("\\s+"), "")
        var negative = false
        if (stripped.startsWith("-") || stripped.startsWith("+")) {
            negative = stripped.startsWith("-")
            stripped = stripped.drop(1)
        }
        stripped = stripped.replace(Regex("^(Rp\\.?|IDR)", RegexOption.IGNORE_CASE), "")
        if (stripped.startsWith("-") || stripped.startsWith("+")) {
            // Toleransi "Rp-10.000", tetapi tolak tanda berulang.
            if (negative) return null
            negative = stripped.startsWith("-")
            stripped = stripped.drop(1)
        }
        val plain = when {
            stripped.matches(Regex("\\d{1,3}(\\.\\d{3})+(,0+)?")) ->
                stripped.replace(".", "").replace(Regex(",0+$"), "")
            stripped.matches(Regex("\\d+(,0+)?")) ->
                stripped.replace(Regex(",0+$"), "")
            stripped.matches(Regex("\\d+\\.0+")) -> stripped
            else -> return null
        }
        return plain.toBigDecimalOrNull()?.let { if (negative) it.negate() else it }
    }
}
