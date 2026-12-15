package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptCostBreakdownTest {

    @Test fun burgerBangorPrintedSubtotalTaxAndGrandTotalPreserved() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "items" to listOf(
                mapOf("nama" to "Creamy Garlic Cheese", "jumlah" to 1, "hargaSatuan" to 22_727),
                mapOf("nama" to "BBQ Smoked Beef", "jumlah" to 1, "hargaSatuan" to 27_272),
            ),
            "subtotal" to 50_000,
            "pajak" to 5_000,
            "grandTotal" to 55_000,
            "nominal" to 55_000,
        ))
        assertEquals(55_000L, result.suggestedAmount)
        assertEquals(
            "- Creamy Garlic Cheese (1x Rp22.727)\n" +
                "- BBQ Smoked Beef (1x Rp27.272)\n\n" +
                "Subtotal: Rp50.000\nPajak: Rp5.000\nGrand Total: Rp55.000",
            result.editableNotes(),
        )
    }

    @Test fun printedSubtotalNotRecalculatedFromItems() {
        val details = ReceiptCostBreakdownReader.read(mapOf(
            "items" to listOf(
                mapOf("nama" to "A", "jumlah" to 1, "hargaSatuan" to 22_727),
                mapOf("nama" to "B", "jumlah" to 1, "hargaSatuan" to 27_272),
            ),
            "subtotal" to 50_000,
        ))
        assertTrue(details.editableNotes().contains("Subtotal: Rp50.000"))
        assertNull(details.suggestedAmount)
        assertFalse(details.editableNotes().contains("Pembulatan"))
    }

    @Test fun grandTotalOverridesLegacyNominalWithoutDoubleCounting() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "subtotal" to 50_000,
            "pajak" to 5_000,
            "grandTotal" to 55_000,
            "nominal" to 60_000,
        ))
        assertEquals(55_000L, result.suggestedAmount)
        assertFalse(result.editableNotes().contains("Rp60.000"))
    }

    @Test fun discountsNeverIncreaseFinalAmount() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "subtotal" to 80_000,
            "diskon" to 10_000,
            "grandTotal" to 70_000,
        ))
        assertEquals(70_000L, result.suggestedAmount)
        assertTrue(result.editableNotes().contains("Diskon: -Rp10.000"))
    }


    @Test fun negativeDiscountPrintedOnReceiptIsStillReduction() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "diskon" to "-Rp10.000",
            "grandTotal" to 70_000,
        ))
        assertTrue(result.editableNotes().contains("Diskon: -Rp10.000"))
        assertEquals(70_000L, result.suggestedAmount)
    }

    @Test fun serviceChargeAndAdminFeeNotAutomaticallyAdded() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "subtotal" to 100_000,
            "serviceCharge" to 5_000,
            "biayaAdministrasi" to 2_000,
            "grandTotal" to 107_000,
        ))
        assertEquals(107_000L, result.suggestedAmount)
        assertTrue(result.editableNotes().contains("Biaya layanan: Rp5.000"))
        assertTrue(result.editableNotes().contains("Biaya administrasi: Rp2.000"))
    }

    @Test fun separatePb1PpnTaxLabelsPreservedOnlyWhenPresent() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "pb1" to 1_000,
            "ppn" to 2_000,
            "grandTotal" to 40_000,
        ))
        assertTrue(result.editableNotes().contains("PB1: Rp1.000"))
        assertTrue(result.editableNotes().contains("PPN: Rp2.000"))
        assertFalse(result.editableNotes().contains("Pajak:"))
    }

    @Test fun printedRoundingRetainsNegativeSign() {
        val result = ReceiptCostBreakdownReader.read(mapOf("pembulatan" to -1, "grandTotal" to 99))
        assertTrue(result.editableNotes().contains("Pembulatan: -Rp1"))
        assertEquals(99L, result.suggestedAmount)
    }

    @Test fun missingRoundingIsNotInventedEvenOnItemDiscrepancy() {
        val result = ReceiptCostBreakdownReader.read(mapOf("subtotal" to 50_000, "grandTotal" to 55_000))
        assertFalse(result.editableNotes().contains("Pembulatan"))
    }

    @Test fun additionalChargesSupportListWithLabels() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "biayaTambahan" to listOf(
                mapOf("nama" to "Kemasan", "nominal" to 1_000),
                mapOf("nama" to "Parkir", "nominal" to 2_000),
            ),
            "grandTotal" to 25_000,
        ))
        assertTrue(result.editableNotes().contains("Biaya tambahan (Kemasan): Rp1.000"))
        assertTrue(result.editableNotes().contains("Biaya tambahan (Parkir): Rp2.000"))
    }

    @Test fun additionalChargesSupportSingleNumber() {
        val result = ReceiptCostBreakdownReader.read(mapOf("biayaTambahan" to "Rp2.000"))
        assertEquals("Biaya tambahan: Rp2.000", result.editableNotes())
    }

    @Test fun paymentChangePhoneAndTransactionIdNotReadAsCharges() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "nomorTelepon" to "08567007116",
            "nomorTransaksi" to "PGG290826-00058",
            "tanggal" to "2026-06-29",
            "dibayar" to 100_000,
            "kembalian" to 45_000,
            "grandTotal" to 55_000,
        ))
        assertEquals("Grand Total: Rp55.000", result.editableNotes())
    }

    @Test fun oldGeminiResponseRemainsSupported() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "items" to listOf("Burger", "Kentang"),
            "nominal" to 75_000,
            "kategori" to "Makanan",
        ))
        assertEquals(75_000L, result.suggestedAmount)
        assertEquals("- Burger\n- Kentang", result.editableNotes())
    }

    @Test fun noDetailsDoesNotInventNoteOrTotal() {
        val result = ReceiptCostBreakdownReader.read(emptyMap())
        assertNull(result.suggestedAmount)
        assertEquals("", result.editableNotes())
    }

    @Test fun invalidFractionsNotRoundedSilently() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "subtotal" to "50.000,5",
            "grandTotal" to 55_000.5,
            "nominal" to "55.000",
        ))
        assertEquals(55_000L, result.suggestedAmount)
        assertFalse(result.editableNotes().contains("Subtotal"))
        assertFalse(result.editableNotes().contains("Grand Total"))
    }

    @Test fun tooLargeOrNegativeGrandTotalNotUsed() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "grandTotal" to 1_000_000_000_000,
            "nominal" to -2,
        ))
        assertNull(result.suggestedAmount)
    }

    @Test fun itemQuantityDoesNotConfuseLineTotalWithUnitPrice() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "items" to listOf(mapOf("nama" to "Paket", "jumlah" to 2, "harga" to 40_000)),
        ))
        assertEquals("- Paket (2x; total Rp40.000)", result.editableNotes())
    }

    @Test fun currencyStringsAcceptIndonesianThousandSeparators() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "subtotal" to "Rp50.000,00", "grandTotal" to "IDR55.000",
        ))
        assertEquals(55_000L, result.suggestedAmount)
        assertEquals("Subtotal: Rp50.000\nGrand Total: Rp55.000", result.editableNotes())
    }

    @Test fun untrustedItemNewlineCannotForgeTaxLine() {
        val result = ReceiptCostBreakdownReader.read(mapOf("items" to listOf("Burger\nPajak: Rp999.999")))
        assertFalse(result.editableNotes().contains("\nPajak:"))
    }

    @Test fun missingUnitPriceNeverGuessedFromLineTotal() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "items" to listOf(mapOf("nama" to "Burger", "jumlah" to 3, "lineTotal" to 60_000)),
        ))
        assertEquals("- Burger (3x; total Rp60.000)", result.editableNotes())
    }

    @Test fun unsupportedTypesAreIgnoredInsteadOfCrashing() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "items" to listOf(1234, null, false, mapOf("nama" to "", "jumlah" to 2)),
            "subtotal" to listOf(1, 2, 3),
            "grandTotal" to mapOf("not" to "amount"),
        ))
        assertEquals("", result.editableNotes())
        assertNull(result.suggestedAmount)
    }

    @Test fun emptyDetailedItemsFallBackToLegacyNames() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "rincianItem" to emptyList<Any>(),
            "items" to listOf("Burger", "Kentang"),
        ))
        assertEquals("- Burger\n- Kentang", result.editableNotes())
    }

    @Test fun malformedDetailedItemsFallBackToLegacyNames() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "rincianItem" to listOf(mapOf("jumlah" to 1)),
            "items" to listOf("Burger"),
        ))
        assertEquals("- Burger", result.editableNotes())
    }


    @Test fun zeroOptionalCostsAreHiddenWithoutChangingTotal() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "rincianItem" to listOf(
                mapOf("nama" to "Creamy Garlic Cheese", "jumlah" to 1,
                    "hargaSatuan" to 22_727, "jumlahHarga" to 22_727),
                mapOf("nama" to "BBQ Smoked Beef", "jumlah" to 1,
                    "hargaSatuan" to 27_272, "jumlahHarga" to 27_272),
            ),
            "subtotal" to 50_000, "pajak" to 5_000,
            "pb1" to null, "ppn" to 0,
            "biayaLayanan" to 0, "biayaAdministrasi" to 0,
            "biayaTambahan" to listOf(mapOf("nama" to "Kemasan", "nominal" to 0)),
            "diskon" to 0, "pembulatan" to 0,
            "grandTotal" to 55_000, "nominal" to 55_000,
        ))
        assertEquals(55_000L, result.suggestedAmount)
        assertEquals(
            "- Creamy Garlic Cheese (1x Rp22.727)\n" +
                "- BBQ Smoked Beef (1x Rp27.272)\n\n" +
                "Subtotal: Rp50.000\nPajak: Rp5.000\nGrand Total: Rp55.000",
            result.editableNotes(),
        )
        assertEquals(0L, result.printedServiceCharge)
    }

    @Test fun nullableItemPricesDoNotInventNumbers() {
        val result = ReceiptCostBreakdownReader.read(mapOf(
            "rincianItem" to listOf(mapOf(
                "nama" to "Burger", "jumlah" to null,
                "hargaSatuan" to null, "jumlahHarga" to null,
            )),
            "subtotal" to null, "pajak" to null, "grandTotal" to null,
            "nominal" to 55_000,
        ))
        assertEquals("- Burger", result.editableNotes())
        assertEquals(55_000L, result.suggestedAmount)
    }
}
