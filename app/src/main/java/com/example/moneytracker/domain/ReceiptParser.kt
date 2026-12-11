package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.utils.JsonParseException
import com.example.moneytracker.utils.SimpleJson
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Hasil [ReceiptParser.parse]. */
sealed interface ReceiptParseResult {
    data class Success(val receipt: ScannedReceipt) : ReceiptParseResult
    data class Failure(val error: ReceiptScanError) : ReceiptParseResult
}

/**
 * Nama field JSON yang diminta dari AI (dipakai prompt, schema, dan parser).
 * Nama Bahasa Indonesia disalin dari prompt Flutter; [IS_RECEIPT] baru.
 */
object ReceiptFields {
    const val IS_RECEIPT = "adalahStruk"
    const val TITLE = "judul"
    const val ITEMS = "items"
    const val AMOUNT = "nominal"
    const val CATEGORY = "kategori"
    const val DATE = "tanggal"
}

/**
 * Mengubah jawaban AI (teks JSON) menjadi [ScannedReceipt] — padanan
 * `_parseResponse` Flutter, murni Kotlin supaya bisa diuji tanpa internet.
 *
 * Perbaikan bug dari Tahap 1:
 * - B18: tanggal kosong / tidak terbaca / tidak masuk akal -> HARI INI dan
 *   `dateFromReceipt = false` (form memberi tahu). Flutter meminta model
 *   "mengira tanggal hari ini", padahal model tidak tahu hari ini.
 * - B19: nominal teks "75.000" dibaca 75.000 (Flutter: 75,0 — salah 1000×).
 * - B20: kategori dicocokkan ke daftar tanpa beda huruf besar/kecil; yang
 *   tidak ada di daftar -> "Lainnya".
 * - B21: "bukan struk" dikenali dari field [ReceiptFields.IS_RECEIPT] ATAU
 *   judul "Bukan struk belanja" dengan huruf/spasi apa pun.
 * - B22: tanggal sebelum 1 Jan 2000 atau setelah besok dianggap tidak terbaca
 *   (rentang date picker form).
 *
 * Final fix Tahap 7: field [ReceiptFields.IS_RECEIPT] WAJIB ada dan bertipe
 * boolean. Jawaban tanpa field itu / dengan tipe lain = tidak lengkap ->
 * [ReceiptScanError.UNREADABLE_RESPONSE] (tidak lagi dianggap struk).
 */
object ReceiptParser {

    private const val NOT_RECEIPT_TITLE = "bukan struk belanja"

    /** Judul cadangan jika AI tidak memberi judul maupun item. */
    const val DEFAULT_TITLE = "Belanja"

    /**
     * Toleransi tanggal ke depan: 1 hari, untuk struk dari zona waktu lain
     * (mis. struk WIT dibaca di HP berzona WIB dekat tengah malam).
     */
    const val MAX_DAYS_AHEAD = 1L

    /**
     * @param raw teks jawaban AI.
     * @param today tanggal hari ini di zona HP (pengganti tanggal yang tidak terbaca).
     */
    fun parse(raw: String?, today: LocalDate): ReceiptParseResult {
        if (raw.isNullOrBlank()) return ReceiptParseResult.Failure(ReceiptScanError.EMPTY_RESPONSE)
        val json = try {
            SimpleJson.parse(stripCodeFence(raw))
        } catch (e: JsonParseException) {
            return ReceiptParseResult.Failure(ReceiptScanError.UNREADABLE_RESPONSE)
        }
        val root = json as? Map<*, *> ?: return ReceiptParseResult.Failure(ReceiptScanError.UNREADABLE_RESPONSE)

        val isReceipt = root[ReceiptFields.IS_RECEIPT] as? Boolean
            ?: return ReceiptParseResult.Failure(ReceiptScanError.UNREADABLE_RESPONSE) // tidak ada / bukan boolean
        val title = cleanText(root[ReceiptFields.TITLE] as? String)
        if (!isReceipt || normalize(title) == NOT_RECEIPT_TITLE) {
            return ReceiptParseResult.Failure(ReceiptScanError.NOT_RECEIPT)
        }

        val amount = parseAmount(root[ReceiptFields.AMOUNT])
        when {
            amount == null || amount <= 0 -> return ReceiptParseResult.Failure(ReceiptScanError.AMOUNT_UNREADABLE)
            amount > TransactionValidator.MAX_AMOUNT -> return ReceiptParseResult.Failure(ReceiptScanError.AMOUNT_TOO_LARGE)
        }

        val items = (root[ReceiptFields.ITEMS] as? List<*>).orEmpty()
            .mapNotNull { item -> (item as? String ?: (item as? Number)?.toString())?.let(::cleanText) }
            .filter { it.isNotEmpty() }
        val receiptDate = parseDate(root[ReceiptFields.DATE] as? String, today)

        return ReceiptParseResult.Success(
            ScannedReceipt(
                title = ReceiptTitleBuilder.build(fallback = title, items = items).ifEmpty { DEFAULT_TITLE },
                amount = amount,
                category = matchCategory(root[ReceiptFields.CATEGORY] as? String),
                date = receiptDate ?: today,
                dateFromReceipt = receiptDate != null,
            ),
        )
    }

    /**
     * Pengaman: kadang model tetap membungkus JSON dengan ```json … ```
     * walau diminta JSON murni (sama dengan jaring pengaman Flutter).
     */
    fun stripCodeFence(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```")
            if (text.startsWith("json", ignoreCase = true)) text = text.substring(4)
            text = text.removeSuffix("```")
        }
        return text.trim()
    }

    /** Kategori AI -> kategori pengeluaran bawaan (tanpa beda huruf), selain itu "Lainnya". */
    fun matchCategory(raw: String?): String {
        val name = normalize(cleanText(raw))
        return TransactionCategories.EXPENSE.firstOrNull { it.lowercase() == name } ?: TransactionForm.OTHER_CATEGORY
    }

    /**
     * Nominal dari angka JSON atau teks.
     * - Angka bulat -> apa adanya; angka desimal -> dibulatkan ke rupiah terdekat.
     * - Teks: lihat [parseAmountText].
     * @return `null` jika tidak terbaca atau negatif / bukan angka berhingga.
     */
    fun parseAmount(value: Any?): Long? = when (value) {
        is Long -> value.takeIf { it >= 0 }
        is Int -> value.toLong().takeIf { it >= 0 }
        is Double -> value.takeIf { it.isFinite() && it >= 0 }
            ?.let { BigDecimal.valueOf(it).setScale(0, RoundingMode.HALF_UP) }
            ?.takeIf { it <= BigDecimal.valueOf(Long.MAX_VALUE) }
            ?.toLong()
        is String -> parseAmountText(value)
        else -> null
    }

    /**
     * Nominal tertulis gaya Indonesia (perbaikan B19).
     * "Rp 75.000", "Rp. 75.000", "Rp75.000", "IDR 75.000", "75.000" -> 75000;
     * "Rp 75.000,-" -> 75000; "1.250.000,50" -> 1250001 (dibulatkan);
     * "1,250,000.00" -> 1250000; "75,000" -> 75000; "75.5" -> 76; "12,5" -> 13.
     *
     * Langkah:
     * 1. Akhiran ",-" / ".-" (gaya Indonesia "tanpa sen") dibuang.
     * 2. Tanda minus di mana pun (`-` atau `−`) -> DITOLAK (`null`). Nominal
     *    negatif tidak boleh diam-diam menjadi positif (final fix Tahap 7).
     * 3. Mata uang "Rp", "Rp.", "IDR" di awal atau di akhir dibuang; spasi dibuang.
     * 4. Sisa karakter selain angka, titik, koma -> ditolak.
     * 5. Aturan pemisah (final polish: susunan kelompok DIPERIKSA):
     *    - Ada titik DAN koma: yang muncul TERAKHIR = pemisah desimal (harus
     *      tepat satu, diikuti 1–2 digit), yang lain = pemisah ribuan.
     *      Bagian bulat harus berkelompok benar: kelompok pertama 1–3 digit,
     *      kelompok berikutnya tepat 3 digit.
     *      "1.250.000,50" dan "1,250.50" diterima; "1.2.3,50", "12.34,56",
     *      "1,2.3" ditolak.
     *    - Hanya satu jenis pemisah:
     *      a. berkelompok ribuan benar (pertama 1–3 digit, sisanya tepat 3)
     *         -> ribuan: "75.000", "1.250.000", "75,000";
     *      b. tepat satu pemisah dengan 1–2 digit di belakangnya -> desimal:
     *         "75,5", "75.5";
     *      c. selain itu ditolak: "12345.678", "1.2345", "7.50.00".
     *    - Tanpa pemisah: angka apa adanya.
     * 6. Dibulatkan ke rupiah terdekat (BigDecimal, HALF_UP).
     * Teks yang ditolak -> `null` -> AMOUNT_UNREADABLE.
     */
    fun parseAmountText(text: String): Long? {
        var t = text.trim().replace(Regex("[.,]-+$"), "")
        if (t.contains('-') || t.contains('\u2212')) return null
        t = t.replace(Regex("[\\s\u00A0]+"), "")
            .replace(Regex("(?i)^(rp\\.?|idr)"), "")
            .replace(Regex("(?i)(rp\\.?|idr)$"), "")
        if (t.isEmpty() || !t.all { it.isDigit() || it == '.' || it == ',' }) return null
        val cleaned = t
        if (cleaned.none { it.isDigit() }) return null
        val lastDot = cleaned.lastIndexOf('.')
        val lastComma = cleaned.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                val decimal = if (lastDot > lastComma) '.' else ','
                val thousands = if (decimal == '.') ',' else '.'
                if (cleaned.count { it == decimal } != 1) return null
                val integerPart = cleaned.substringBefore(decimal)
                val fraction = cleaned.substringAfter(decimal)
                if (fraction.length !in 1..2 || !isGroupedThousands(integerPart, thousands)) return null
                integerPart.replace(thousands.toString(), "") + "." + fraction
            }
            lastDot >= 0 || lastComma >= 0 -> {
                val separator = if (lastDot >= 0) '.' else ','
                val groups = cleaned.split(separator)
                when {
                    isGroupedThousands(cleaned, separator) -> groups.joinToString("")
                    groups.size == 2 && groups[0].isNotEmpty() && groups[1].length in 1..2 -> "${groups[0]}.${groups[1]}"
                    else -> return null
                }
            }
            else -> cleaned
        }
        val number = normalized.toBigDecimalOrNull() ?: return null
        val rounded = number.setScale(0, RoundingMode.HALF_UP)
        return if (rounded > BigDecimal.valueOf(Long.MAX_VALUE)) null else rounded.toLong()
    }

    /**
     * `true` jika [text] berkelompok ribuan dengan [separator] yang benar:
     * minimal satu pemisah, kelompok pertama 1–3 digit, kelompok berikutnya
     * tepat 3 digit, semuanya angka. Contoh benar: "1.250.000", "75,000".
     * Salah: "12345.678" (kelompok pertama 5 digit), "1.2345", "12.34", "7.50.00".
     */
    private fun isGroupedThousands(text: String, separator: Char): Boolean {
        val groups = text.split(separator)
        return groups.size >= 2 &&
            groups.first().length in 1..3 &&
            groups.drop(1).all { it.length == 3 } &&
            groups.all { group -> group.all { it.isDigit() } }
    }

    /**
     * Tanggal "YYYY-MM-DD" (boleh diikuti jam, mis. "2026-12-07T10:00").
     * @return `null` jika kosong, tidak valid, sebelum 1 Jan 2000, atau lebih
     *   dari [MAX_DAYS_AHEAD] hari setelah [today].
     */
    fun parseDate(raw: String?, today: LocalDate): LocalDate? {
        val text = raw?.trim().orEmpty()
        if (!Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(text)) return null
        val date = try {
            LocalDate.parse(text.substring(0, 10))
        } catch (e: java.time.format.DateTimeParseException) {
            return null
        }
        return date.takeIf {
            !it.isBefore(TransactionDatePolicy.MIN_PICKABLE) && !it.isAfter(today.plusDays(MAX_DAYS_AHEAD))
        }
    }

    /** Baris baru / tab -> spasi, spasi berurutan -> satu (judul transaksi harus satu baris). */
    private fun cleanText(text: String?): String =
        text.orEmpty().replace(Regex("\\s+"), " ").trim()

    private fun normalize(text: String): String = text.lowercase().trimEnd('.', '!', ' ')
}

/**
 * Judul transaksi dari daftar barang — padanan `_buildTitle` + `_shorten`
 * Flutter, dengan angka yang sama:
 * - tiap nama barang dipendekkan ke [MAX_ITEM_LENGTH] = 24 karakter,
 * - barang ganda (tanpa beda huruf) dibuang, urutan cetak dipertahankan,
 * - maksimal [MAX_ITEMS_SHOWN] = 2 barang, lebih dari itu diberi ", dll",
 * - judul dipendekkan ke [MAX_TITLE_LENGTH] = 60 karakter.
 * Contoh: ["Sambal Udang", "Sambal Bawang", "Teh"] -> "Belanja: Sambal Udang, Sambal Bawang, dll".
 * Tanpa barang -> [fallback] (nama toko dari AI).
 */
object ReceiptTitleBuilder {

    const val MAX_ITEM_LENGTH = 24
    const val MAX_ITEMS_SHOWN = 2
    const val MAX_TITLE_LENGTH = 60
    const val ELLIPSIS = "…"

    fun build(fallback: String, items: List<String>): String {
        val seen = HashSet<String>()
        val cleaned = items.map { shorten(it.trim(), MAX_ITEM_LENGTH) }
            .filter { it.isNotEmpty() && seen.add(it.lowercase()) }
        if (cleaned.isEmpty()) return shorten(fallback.trim(), MAX_TITLE_LENGTH)
        val shown = cleaned.take(MAX_ITEMS_SHOWN).joinToString(", ")
        val title = if (cleaned.size > MAX_ITEMS_SHOWN) "Belanja: $shown, dll" else "Belanja: $shown"
        return shorten(title, MAX_TITLE_LENGTH)
    }

    /**
     * Dipotong ke [maxLength] karakter + "…" jika lebih panjang (seperti
     * Flutter: hasilnya bisa maxLength + 1 karakter). Tidak memotong di
     * tengah pasangan surrogate (emoji).
     */
    fun shorten(text: String, maxLength: Int): String {
        if (text.length <= maxLength) return text
        var end = maxLength
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
        return text.substring(0, end).trimEnd() + ELLIPSIS
    }
}

/**
 * Ukuran foto yang dikirim ke AI. Asal angka:
 * - [MAX_WIDTH] 2000 px dan [JPEG_QUALITY] 85: `pickImage(maxWidth: 2000,
 *   imageQuality: 85)` Flutter.
 * - [MAX_HEIGHT] 3072 px: Gemini mengecilkan gambar agar muat 3072 × 3072
 *   (dokumentasi Firebase AI Logic), jadi piksel di atas itu hanya
 *   memperbesar unggahan tanpa menambah detail.
 */
object ScanImageSizing {

    const val MAX_WIDTH = 2000
    const val MAX_HEIGHT = 3072
    const val JPEG_QUALITY = 85

    /** Ukuran akhir (lebar, tinggi) foto berukuran [width] × [height]; tidak pernah diperbesar. */
    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Ukuran foto tidak valid" }
        val scale = minOf(1.0, MAX_WIDTH.toDouble() / width, MAX_HEIGHT.toDouble() / height)
        return Pair(
            maxOf(1, Math.round(width * scale).toInt()),
            maxOf(1, Math.round(height * scale).toInt()),
        )
    }

    /**
     * `inSampleSize` BitmapFactory: pangkat 2 terbesar yang hasil decode-nya
     * masih >= ukuran target, supaya foto 12–50 MP tidak dimuat penuh ke memori.
     */
    fun sampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= targetWidth && height / (sample * 2) >= targetHeight) sample *= 2
        return sample
    }
}
