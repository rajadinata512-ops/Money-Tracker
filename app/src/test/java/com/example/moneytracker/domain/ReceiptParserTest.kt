package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ScannedReceipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReceiptParserTest {

    private val today = LocalDate.of(2026, 12, 7)

    private fun json(
        isReceipt: String = "true",
        title: String = "\"Indomaret\"",
        items: String = "[\"Teh Botol\", \"Roti Tawar\"]",
        amount: String = "75000",
        category: String = "\"Makanan\"",
        date: String = "\"2026-12-05\"",
    ) = """{"adalahStruk": $isReceipt, "judul": $title, "items": $items, "nominal": $amount, "kategori": $category, "tanggal": $date}"""

    private fun success(raw: String): ScannedReceipt {
        val result = ReceiptParser.parse(raw, today)
        if (result !is ReceiptParseResult.Success) throw AssertionError("harus sukses, hasil: $result")
        return result.receipt
    }

    private fun failure(raw: String?): ReceiptScanError {
        val result = ReceiptParser.parse(raw, today)
        if (result !is ReceiptParseResult.Failure) throw AssertionError("harus gagal, hasil: $result")
        return result.error
    }

    // ------------------------------------------------------------ jalur utama

    @Test
    fun validReceipt_fillsAllFields() {
        val receipt = success(json())
        assertEquals("Belanja: Teh Botol, Roti Tawar", receipt.title)
        assertEquals(75_000L, receipt.amount)
        assertEquals("Makanan", receipt.category)
        assertEquals(LocalDate.of(2026, 12, 5), receipt.date)
        assertTrue(receipt.dateFromReceipt)
    }

    @Test
    fun codeFence_isStripped() {
        assertEquals(75_000L, success("```json\n${json()}\n```").amount)
        assertEquals(75_000L, success("```\n${json()}\n```").amount)
    }

    // ------------------------------------------------------------ bukan struk (B21)

    @Test
    fun notReceipt_byFlag_orByTitleInAnyCase() {
        assertEquals(ReceiptScanError.NOT_RECEIPT, failure(json(isReceipt = "false")))
        assertEquals(ReceiptScanError.NOT_RECEIPT, failure(json(title = "\"Bukan struk belanja\"")))
        assertEquals(ReceiptScanError.NOT_RECEIPT, failure(json(title = "\"  BUKAN   STRUK belanja. \"")))
    }

    // ------------------------------------------------------------ field adalahStruk (final fix: wajib boolean)

    @Test
    fun isReceipt_missing_isUnreadable() {
        val raw = """{"judul": "Indomaret", "items": ["Teh"], "nominal": 75000, "kategori": "Makanan", "tanggal": "2026-12-05"}"""
        assertEquals(ReceiptScanError.UNREADABLE_RESPONSE, failure(raw))
    }

    @Test
    fun isReceipt_wrongType_isUnreadable() {
        assertEquals(ReceiptScanError.UNREADABLE_RESPONSE, failure(json(isReceipt = "\"true\"")))
        assertEquals(ReceiptScanError.UNREADABLE_RESPONSE, failure(json(isReceipt = "1")))
        assertEquals(ReceiptScanError.UNREADABLE_RESPONSE, failure(json(isReceipt = "null")))
    }

    @Test
    fun isReceipt_false_isNotReceipt_evenWithValidData() {
        assertEquals(ReceiptScanError.NOT_RECEIPT, failure(json(isReceipt = "false")))
    }

    @Test
    fun isReceipt_true_continuesNormalValidation() {
        assertEquals(75_000L, success(json(isReceipt = "true")).amount)
        // true tetapi nominal 0 -> tetap divalidasi seperti biasa.
        assertEquals(ReceiptScanError.AMOUNT_UNREADABLE, failure(json(isReceipt = "true", amount = "0")))
    }

    // ------------------------------------------------------------ nominal (B19)

    @Test
    fun amount_zeroOrMissing_isUnreadable() {
        assertEquals(ReceiptScanError.AMOUNT_UNREADABLE, failure(json(amount = "0")))
        assertEquals(ReceiptScanError.AMOUNT_UNREADABLE, failure(json(amount = "null")))
        assertEquals(ReceiptScanError.AMOUNT_UNREADABLE, failure(json(amount = "-5000")))
        assertEquals(ReceiptScanError.AMOUNT_UNREADABLE, failure(json(amount = "\"abc\"")))
    }

    @Test
    fun amount_aboveLimit_isRejected() {
        assertEquals(ReceiptScanError.AMOUNT_TOO_LARGE, failure(json(amount = "1000000000000")))
        assertEquals(999_999_999_999L, success(json(amount = "999999999999")).amount)
    }

    @Test
    fun amount_textIndonesianFormat_isNotDividedBy1000() {
        // Flutter: "75.000" -> [^0-9.] -> 75.0 (salah 1000×). Di sini 75.000.
        assertEquals(75_000L, success(json(amount = "\"Rp 75.000\"")).amount)
        assertEquals(75_000L, ReceiptParser.parseAmountText("75.000"))
        assertEquals(1_250_000L, ReceiptParser.parseAmountText("IDR 1.250.000"))
        assertEquals(1_250_001L, ReceiptParser.parseAmountText("1.250.000,50")) // ,50 dibulatkan ke atas
        assertEquals(1_250_000L, ReceiptParser.parseAmountText("1,250,000.00"))
        assertEquals(75_000L, ReceiptParser.parseAmountText("75,000"))
        assertEquals(76L, ReceiptParser.parseAmountText("75.5"))
        assertEquals(13L, ReceiptParser.parseAmountText("12,5"))
        assertEquals(15_000L, ReceiptParser.parseAmountText("15000"))
    }

    @Test
    fun amountText_currencyPrefixVariants() {
        // Final fix: "Rp. 75.000" dulu tidak terbaca (titik setelah "Rp" ikut dianggap pemisah).
        for (text in listOf("Rp 75.000", "Rp. 75.000", "Rp75.000", "rp.75.000", "IDR 75.000", "75.000", "75.000 IDR", "Rp 75.000,-")) {
            assertEquals("teks: $text", 75_000L, ReceiptParser.parseAmountText(text))
        }
        assertEquals(1_250_000L, ReceiptParser.parseAmountText("1.250.000"))
        assertEquals(1_250_001L, ReceiptParser.parseAmountText("1.250.000,50"))
        assertEquals(1_250_000L, ReceiptParser.parseAmountText("1,250,000.00"))
        assertEquals(75_000L, ReceiptParser.parseAmountText("75,000"))
        assertEquals(75_000L, success(json(amount = "\"Rp. 75.000\"")).amount)
    }

    @Test
    fun amountText_negative_isRejected_notTurnedPositive() {
        for (text in listOf("-75000", "-Rp 75.000", "Rp -75.000", "Rp. -75.000", "−75.000", "75.000-")) {
            assertNull("teks: $text", ReceiptParser.parseAmountText(text))
            assertEquals("teks: $text", ReceiptScanError.AMOUNT_UNREADABLE, failure(json(amount = "\"$text\"")))
        }
        assertNull(ReceiptParser.parseAmount(-75_000L))
        assertNull(ReceiptParser.parseAmount(-75_000.0))
    }

    @Test
    fun amountText_validGrouping_indonesianAndInternational() {
        // A. Format Indonesia (titik ribuan, koma desimal).
        assertEquals(1_250_000L, ReceiptParser.parseAmountText("1.250.000"))
        assertEquals(1_250_001L, ReceiptParser.parseAmountText("1.250.000,50")) // ,50 HALF_UP ke atas
        assertEquals(75_000L, ReceiptParser.parseAmountText("75.000"))
        assertEquals(76L, ReceiptParser.parseAmountText("75,5")) // 75,5 HALF_UP -> 76
        // B. Format internasional (koma ribuan, titik desimal).
        assertEquals(1_250_000L, ReceiptParser.parseAmountText("1,250,000.00"))
        assertEquals(75_000L, ReceiptParser.parseAmountText("75,000"))
        assertEquals(1_251L, ReceiptParser.parseAmountText("1,250.50")) // 1250,50 HALF_UP -> 1251
        assertEquals(1_250L, ReceiptParser.parseAmountText("1,250.49"))
    }

    @Test
    fun amountText_invalidGrouping_isRejected() {
        // C. Susunan kelompok salah -> null -> AMOUNT_UNREADABLE.
        for (text in listOf("1.2.3,50", "12.34,56", "1,2.3", "12345.678", "1.2345", "7.50.00", "1.250.000,505", "1.250,000.00", "1234.567,89")) {
            assertNull("teks: $text", ReceiptParser.parseAmountText(text))
            assertEquals("teks: $text", ReceiptScanError.AMOUNT_UNREADABLE, failure(json(amount = "\"$text\"")))
        }
    }

    @Test
    fun amountText_otherCharacters_isRejected() {
        assertNull(ReceiptParser.parseAmountText("75.000 rupiah"))
        assertNull(ReceiptParser.parseAmountText("USD 5"))
        assertNull(ReceiptParser.parseAmountText("Rp 7a5.000"))
    }

    @Test
    fun amountText_ambiguousOrEmpty_isNull() {
        assertNull(ReceiptParser.parseAmountText("Rp"))
        assertNull(ReceiptParser.parseAmountText("7.50.00"))
        assertNull(ReceiptParser.parseAmountText("1.2345"))
        assertNull(ReceiptParser.parseAmountText(".500"))
    }

    @Test
    fun amount_decimalNumber_isRounded() {
        assertEquals(75_001L, success(json(amount = "75000.5")).amount)
        assertEquals(75_000L, success(json(amount = "75000.4")).amount)
        assertNull(ReceiptParser.parseAmount(Double.NaN))
        assertNull(ReceiptParser.parseAmount(Double.POSITIVE_INFINITY))
        assertNull(ReceiptParser.parseAmount(1e30))
    }

    // ------------------------------------------------------------ kategori (B20)

    @Test
    fun category_matchedIgnoringCase_unknownBecomesLainnya() {
        assertEquals("Transportasi", success(json(category = "\" transportasi \"")).category)
        assertEquals("Lainnya", success(json(category = "\"Bensin\"")).category)
        assertEquals("Lainnya", success(json(category = "null")).category)
        assertEquals("Lainnya", ReceiptParser.matchCategory(""))
    }

    // ------------------------------------------------------------ tanggal (B18, B22)

    @Test
    fun date_emptyOrInvalid_usesToday_andFlagsIt() {
        for (date in listOf("\"\"", "null", "\"kemarin\"", "\"2026-13-40\"", "\"07/12/2026\"")) {
            val receipt = success(json(date = date))
            assertEquals(today, receipt.date)
            assertFalse(receipt.dateFromReceipt)
        }
    }

    @Test
    fun date_outsideRange_usesToday() {
        assertFalse(success(json(date = "\"1999-12-31\"")).dateFromReceipt) // sebelum 2000 (B22)
        assertFalse(success(json(date = "\"2026-12-09\"")).dateFromReceipt) // lusa
        assertTrue(success(json(date = "\"2026-12-08\"")).dateFromReceipt) // besok: toleransi zona waktu
        assertTrue(success(json(date = "\"2000-01-01\"")).dateFromReceipt)
    }

    @Test
    fun date_withTime_isAccepted() {
        assertEquals(LocalDate.of(2026, 12, 5), success(json(date = "\"2026-12-05T14:30:00\"")).date)
    }

    // ------------------------------------------------------------ judul

    @Test
    fun title_noItems_usesStoreName_orDefault() {
        assertEquals("SPBU Pertamina", success(json(title = "\"SPBU Pertamina\"", items = "[]")).title)
        assertEquals("Belanja", success(json(title = "\"\"", items = "[]")).title)
        assertEquals("Belanja", success(json(title = "null", items = "null")).title)
    }

    @Test
    fun title_lineBreaksRemoved() {
        val receipt = success(json(title = "\"Toko\\nMaju\"", items = "[\"Gula\\n1kg\"]"))
        assertEquals("Belanja: Gula 1kg", receipt.title)
        assertFalse(receipt.title.contains('\n'))
    }

    @Test
    fun titleBuilder_followsFlutterRules() {
        assertEquals(
            "Belanja: Sambal Udang, Sambal Bawang, dll",
            ReceiptTitleBuilder.build("Toko", listOf("Sambal Udang", "Sambal Bawang", "Teh")),
        )
        // Duplikat tanpa beda huruf dibuang.
        assertEquals("Belanja: Teh, Roti", ReceiptTitleBuilder.build("Toko", listOf("Teh", "TEH", "Roti")))
        // Nama barang > 24 karakter dipotong + "…".
        assertEquals(
            "Belanja: Minyak Goreng Sania Pouc…",
            ReceiptTitleBuilder.build("Toko", listOf("Minyak Goreng Sania Pouch 2 Liter")),
        )
    }

    @Test
    fun titleBuilder_totalLengthLimited() {
        val title = ReceiptTitleBuilder.build("Toko", listOf("A".repeat(30), "B".repeat(30), "C"))
        // "Belanja: " 9 + (24 + "…") 25 + ", " 2 + 25 + ", dll" 5 = 66 > 60 -> dipotong ke 60 + "…".
        assertEquals(ReceiptTitleBuilder.MAX_TITLE_LENGTH + 1, title.length)
        assertTrue(title.endsWith("…"))
        assertTrue(title.length <= TransactionValidator.MAX_TITLE_LENGTH)
    }

    @Test
    fun shorten_doesNotSplitEmoji() {
        val text = "ab😀cd" // "ab😀cd"
        assertEquals("ab…", ReceiptTitleBuilder.shorten(text, 3))
    }

    // ------------------------------------------------------------ jawaban rusak

    @Test
    fun brokenResponses_areReported() {
        assertEquals(ReceiptScanError.EMPTY_RESPONSE, failure(null))
        assertEquals(ReceiptScanError.EMPTY_RESPONSE, failure("   "))
        assertEquals(ReceiptScanError.UNREADABLE_RESPONSE, failure("Maaf, saya tidak bisa membaca struk ini."))
        assertEquals(ReceiptScanError.UNREADABLE_RESPONSE, failure("[1, 2]"))
    }

    @Test
    fun result_alwaysPassesTransactionValidator() {
        val receipt = success(json(items = "[\"${"X".repeat(200)}\", \"Y\", \"Z\"]"))
        val input = TransactionForm.fromScan(receipt, java.time.Instant.parse("2026-12-07T03:00:00Z"), java.time.ZoneOffset.UTC)
        assertEquals(TransactionFormErrors(), TransactionForm.validate(input))
    }

    // ------------------------------------------------------------ isi form dari scan

    @Test
    fun fromScan_expenseWithReceiptDateAndCurrentTime() {
        val zone = java.time.ZoneId.of("Asia/Jakarta")
        val now = java.time.Instant.parse("2026-12-07T08:45:30Z") // 15:45:30 WIB
        val receipt = ScannedReceipt("Belanja: Teh", 75_000, "Makanan", LocalDate.of(2026, 12, 5), true)
        val input = TransactionForm.fromScan(receipt, now, zone)
        assertEquals(com.example.moneytracker.data.model.TransactionType.EXPENSE, input.type)
        assertEquals("Belanja: Teh", input.title)
        assertEquals("75000", input.amountDigits)
        assertEquals("Makanan", input.selectedCategory)
        // 5 Des 2026 jam 15:45 WIB (detik dinolkan, sama dengan TransactionDatePolicy.withDate).
        assertEquals(java.time.Instant.parse("2026-12-05T08:45:00Z"), input.date)
    }

    @Test
    fun newScanDraft_marksBannerAndMissingDate() {
        val receipt = ScannedReceipt("Parkir", 5_000, "Lainnya", today, dateFromReceipt = false)
        val draft = TransactionForm.newScanDraft("uid-1", receipt, java.time.Instant.parse("2026-12-07T03:00:00Z"), java.time.ZoneOffset.UTC)
        assertTrue(draft.fromScan)
        assertTrue(draft.scanDateMissing)
        assertNull(draft.targetId)
        assertNull(draft.reservedTransactionId)
        assertEquals("Lainnya", draft.input.selectedCategory)
        assertEquals("", draft.input.customCategory)
    }

    // ------------------------------------------------------------ foto kamera sementara

    @Test
    fun cameraTempFile_onlyOwnCameraUriMatches() {
        val own = "content://com.example.moneytracker.fileprovider/scan/struk_kamera.jpg"
        assertTrue(CameraTempFile.isCameraFile(own, own))
        // Foto galeri / Photo Picker / aplikasi lain tidak pernah dihapus.
        assertFalse(CameraTempFile.isCameraFile("content://media/external/images/media/123", own))
        assertFalse(CameraTempFile.isCameraFile("content://media/picker/0/com.android.providers.media.photopicker/media/1000", own))
        assertFalse(CameraTempFile.isCameraFile("content://com.example.moneytracker.fileprovider/scan/lain.jpg", own))
        assertFalse(CameraTempFile.isCameraFile("content://com.lain.fileprovider/scan/struk_kamera.jpg", own))
        assertFalse(CameraTempFile.isCameraFile("", own))
    }

    // ------------------------------------------------------------ prompt & ukuran foto

    @Test
    fun prompt_listsAllExpenseCategoriesAndFields() {
        val prompt = ReceiptPrompt.build()
        TransactionCategories.EXPENSE.forEach { assertTrue(prompt.contains(it)) }
        listOf(
            ReceiptFields.IS_RECEIPT, ReceiptFields.TITLE, ReceiptFields.ITEMS,
            ReceiptFields.AMOUNT, ReceiptFields.CATEGORY, ReceiptFields.DATE,
        ).forEach { assertTrue(prompt.contains("\"$it\"")) }
    }

    @Test
    fun imageSizing_limitsWidthAndHeight_neverUpscales() {
        // Foto HP 4000×3000: lebar 2000 (asal Flutter maxWidth 2000) -> 2000×1500.
        assertEquals(Pair(2000, 1500), ScanImageSizing.targetSize(4000, 3000))
        // Struk panjang 3000×9000: tinggi dibatasi 3072 -> skala 0,3413 -> 1024×3072.
        assertEquals(Pair(1024, 3072), ScanImageSizing.targetSize(3000, 9000))
        // Foto kecil tidak diperbesar.
        assertEquals(Pair(800, 600), ScanImageSizing.targetSize(800, 600))
    }

    @Test
    fun imageSizing_sampleSize_keepsAtLeastTarget() {
        // 4000×3000 -> target 2000×1500: sample 2 (2000×1500), bukan 4 (1000×750).
        assertEquals(2, ScanImageSizing.sampleSize(4000, 3000, 2000, 1500))
        // 8000×6000 -> target 2000×1500: sample 4.
        assertEquals(4, ScanImageSizing.sampleSize(8000, 6000, 2000, 1500))
        assertEquals(1, ScanImageSizing.sampleSize(800, 600, 800, 600))
    }
}
