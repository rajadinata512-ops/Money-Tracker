package com.example.moneytracker.domain

import com.example.moneytracker.data.model.ReceiptScanError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Test integrasi parser asli Tahap 7 + rincian opsional Gemini. */
class ReceiptCostParserAdapterTest {
    private val today = LocalDate.of(2026, 12, 13)
    private fun valid(extra: String = ""): String =
        """{"adalahStruk":true,"judul":"Burger Bangor","items":["Creamy Garlic Cheese","BBQ Smoked Beef"],"nominal":55000,"kategori":"Makanan","tanggal":"2026-06-29"$extra}"""

    private fun parsed(text: String) =
        (ReceiptCostParserAdapter.parse(text, today) as ReceiptParseResult.Success).receipt

    @Test fun burgerBangorPrintedValuesBecomeEditableNoteWithoutDoubleTax() {
        val receipt = parsed(valid(""",
          "rincianItem":[{"nama":"Creamy Garlic Cheese","jumlah":1,"hargaSatuan":22727},{"nama":"BBQ Smoked Beef","jumlah":1,"hargaSatuan":27272}],
          "subtotal":50000,"pajak":5000,"grandTotal":55000"""))
        assertEquals("Burger Bangor", receipt.title)
        assertEquals(55_000L, receipt.amount)
        assertEquals(LocalDate.of(2026, 6, 29), receipt.date)
        assertTrue(receipt.note.contains("Creamy Garlic Cheese (1x Rp22.727)"))
        assertTrue(receipt.note.contains("BBQ Smoked Beef (1x Rp27.272)"))
        assertTrue(receipt.note.contains("Subtotal: Rp50.000"))
        assertTrue(receipt.note.contains("Pajak: Rp5.000"))
        assertTrue(receipt.note.contains("Grand Total: Rp55.000"))
    }

    @Test fun printedSubtotalNotRecomputedFromItems() {
        val receipt = parsed(valid(""",
          "rincianItem":[{"nama":"A","jumlah":1,"hargaSatuan":22727},{"nama":"B","jumlah":1,"hargaSatuan":27272}],
          "subtotal":50000,"grandTotal":55000"""))
        assertTrue(receipt.note.contains("Subtotal: Rp50.000"))
        assertTrue(!receipt.note.contains("Pembulatan:"))
        assertEquals(55_000L, receipt.amount)
    }

    @Test fun oldResponseWithoutExtraFieldsStillAccepted() {
        val receipt = parsed(valid())
        assertEquals(55_000L, receipt.amount)
        assertEquals("Burger Bangor", receipt.title)
    }

    @Test fun serviceDiscountAndRoundingOnlyWhenPrinted() {
        val receipt = parsed(valid(""",
          "subtotal":55000,"biayaLayanan":3000,"diskon":5000,"pembulatan":-1000,
          "biayaAdministrasi":1000,"grandTotal":53000"""))
        assertTrue(receipt.note.contains("Diskon: -Rp5.000"))
        assertTrue(receipt.note.contains("Biaya layanan: Rp3.000"))
        assertTrue(receipt.note.contains("Pembulatan: -Rp1.000"))
        assertTrue(receipt.note.contains("Biaya administrasi: Rp1.000"))
        assertEquals(53_000L, receipt.amount)
    }

    @Test fun notReceiptStillRejectedByOriginalParser() {
        val input = valid().replace("\"adalahStruk\":true", "\"adalahStruk\":false")
        val result = ReceiptCostParserAdapter.parse(input, today)
        assertEquals(ReceiptParseResult.Failure(ReceiptScanError.NOT_RECEIPT), result)
    }
    @Test fun codeFenceMatchesOriginalReceiptParserAndKeepsPrintedCosts() {
        val fenced = "```JSON\n" + valid(",\"subtotal\":50000,\"pajak\":5000,\"grandTotal\":55000") + "\n```"
        val receipt = parsed(fenced)
        assertEquals(55_000L, receipt.amount)
        assertTrue(receipt.note.contains("Subtotal: Rp50.000"))
        assertTrue(receipt.note.contains("Pajak: Rp5.000"))
    }

    @Test fun merchantLineBreakIsNormalizedBeforeFormValidation() {
        // The JSON contains a backslash-n escape, which parses to a real newline.
        val raw = valid().replace("Burger Bangor", "Burger\\nBangor")
        val receipt = parsed(raw)
        assertEquals("Burger Bangor", receipt.title)
        val form = TransactionForm.fromScan(receipt, java.time.Instant.parse("2026-12-13T05:00:00Z"), java.time.ZoneId.of("Asia/Jakarta"))
        assertTrue(TransactionForm.validate(form).title == null)
    }

    @Test fun veryLongScannedNoteIsNotSilentlyTruncatedAndIsRejectedWithMessage() {
        val lots = (1..120).joinToString(",") { index ->
            """{"nama":"Barang panjang $index untuk struk","jumlah":1,"hargaSatuan":1200}"""
        }
        val receipt = parsed(valid(",\"rincianItem\":[" + lots + "],\"grandTotal\":55000"))
        assertTrue(receipt.note.length > TransactionValidator.MAX_NOTE_LENGTH)
        // The form preserves all details for review, then explains why save is blocked.
        val form = TransactionForm.fromScan(receipt, java.time.Instant.parse("2026-12-13T05:00:00Z"), java.time.ZoneId.of("Asia/Jakarta"))
        assertEquals(receipt.note, form.note)
        val errors = TransactionForm.validate(form)
        assertTrue(errors.hasAny)
        assertTrue(errors.general.orEmpty().contains("Catatan"))
    }


    @Test fun missingPrintedGrandTotalUsesKnownFinalAmountWithoutInventingTax() {
        val receipt = parsed(valid(",\"subtotal\":50000"))
        assertEquals(55_000L, receipt.amount)
        assertTrue(receipt.note.contains("Subtotal: Rp50.000"))
        assertTrue(receipt.note.contains("Total akhir (hasil scan): Rp55.000"))
        assertTrue(!receipt.note.contains("Pajak:"))
        assertTrue(!receipt.note.contains("Grand Total:"))
        assertTrue(!receipt.note.contains("Rp5.000"))
    }

    @Test fun printedGrandTotalDoesNotGetDuplicateFallback() {
        val receipt = parsed(valid(",\"pajak\":5000,\"grandTotal\":55000"))
        assertTrue(receipt.note.contains("Pajak: Rp5.000"))
        assertTrue(receipt.note.contains("Grand Total: Rp55.000"))
        assertTrue(!receipt.note.contains("Total akhir (hasil scan):"))
        assertEquals(55_000L, receipt.amount)
    }


    @Test fun completeReceiptWithNullableAndZeroCostsKeepsOnlyRelevantNotes() {
        val receipt = parsed(valid(""",
          "rincianItem":[
            {"nama":"Creamy Garlic Cheese","jumlah":1,"hargaSatuan":22727,"jumlahHarga":22727},
            {"nama":"BBQ Smoked Beef","jumlah":1,"hargaSatuan":27272,"jumlahHarga":27272}],
          "subtotal":50000,"pajak":5000,"pb1":null,"ppn":null,
          "biayaLayanan":0,"biayaAdministrasi":0,"diskon":0,"pembulatan":0,
          "grandTotal":55000"""))
        assertEquals(55_000L, receipt.amount)
        assertEquals(
            "- Creamy Garlic Cheese (1x Rp22.727)\n" +
                "- BBQ Smoked Beef (1x Rp27.272)\n\n" +
                "Subtotal: Rp50.000\nPajak: Rp5.000\nGrand Total: Rp55.000",
            receipt.note,
        )
    }
}
