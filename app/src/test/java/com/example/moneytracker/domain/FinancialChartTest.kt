package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FinancialChartTest {

    private var counter = 0
    private fun expense(category: String, amount: Long, id: String = "e${++counter}", pending: Boolean = false) =
        TransactionModel(id, "x", amount, Instant.parse("2026-12-07T03:00:00Z"), TransactionType.EXPENSE, category, pending)

    private fun income(amount: Long) = TransactionModel(
        "i${++counter}", "x", amount, Instant.parse("2026-12-07T03:00:00Z"), TransactionType.INCOME, "Gaji",
    )

    private fun labels(data: ChartData) = data.slices.map { it.label }
    private fun amounts(data: ChartData) = data.slices.map { it.amount }
    private fun percents(data: ChartData) = data.slices.map { it.percent }

    // --------------------------------------------- halaman 1: pemasukan vs pengeluaran

    @Test
    fun incomeVsExpense_usesRealTotals() {
        // Data asli akun utama (Tahap 4): pemasukan Rp1.122.000, pengeluaran Rp1.068.100.
        val data = FinancialChart.incomeVsExpense(FinancialSummary(1_122_000, 1_068_100, 53_900, 10, 47))
        assertEquals(listOf("Pemasukan", "Pengeluaran"), labels(data))
        // 1.122.000 / 2.190.100 = 51,23% ; 1.068.100 / 2.190.100 = 48,77% -> 51 + 49 = 100.
        assertEquals(listOf(51, 49), percents(data))
        assertFalse(data.isApproximate)
    }

    @Test
    fun incomeVsExpense_emptyWhenTotalZero() {
        assertTrue(FinancialChart.incomeVsExpense(FinancialSummary.EMPTY).isEmpty)
    }

    @Test
    fun incomeOnly_isHundredAndZero() {
        val data = FinancialChart.incomeVsExpense(FinancialSummary(150_000, 0, 150_000, 1, 0))
        assertEquals(listOf(100, 0), percents(data))
        assertEquals("0%", data.slices[1].percentLabel)
    }

    @Test
    fun expenseOnly_isZeroAndHundred() {
        val data = FinancialChart.incomeVsExpense(FinancialSummary(0, 50_000, -50_000, 0, 1))
        assertEquals(listOf(0, 100), percents(data))
        assertEquals(listOf(0f, 1f), FinancialChart.fractions(data.slices))
    }

    @Test
    fun incomeEqualsExpense_isFiftyFifty() {
        val data = FinancialChart.incomeVsExpense(FinancialSummary(75_000, 75_000, 0, 1, 1))
        assertEquals(listOf(50, 50), percents(data))
    }

    @Test
    fun overflowedSummary_isMarkedApproximate() {
        val data = FinancialChart.incomeVsExpense(
            FinancialSummary(Long.MAX_VALUE, 1_000, Long.MAX_VALUE - 1_000, 1, 1, hasOverflow = true),
        )
        assertTrue(data.isApproximate)
        assertEquals(100, data.slices.sumOf { it.percent })
    }

    // --------------------------------------------- persen & proporsi

    @Test
    fun percentages_alwaysSumTo100() {
        assertEquals(listOf(34, 33, 33), FinancialChart.percentages(listOf(1, 1, 1)))
        assertEquals(100, FinancialChart.percentages(listOf(1, 2, 3, 4, 5, 6, 7)).sum())
        assertEquals(listOf(0, 0), FinancialChart.percentages(listOf(0, 0)))
    }

    @Test
    fun tinyShare_showsLessThanOnePercent() {
        val data = FinancialChart.incomeVsExpense(FinancialSummary(999_000, 1_000, 998_000, 1, 1))
        // 1.000 / 1.000.000 = 0,1% -> bulat 0 -> "<1%" (pembulatan), bukan "0%".
        assertTrue(data.slices[1].isTiny)
        assertEquals("<1%", data.slices[1].percentLabel)
        assertEquals(listOf(100, 0), percents(data))
        // Sudut donut tetap dari nominal sebenarnya: 0,1%, bukan 0.
        assertEquals(0.001f, FinancialChart.fractions(data.slices)[1], 1e-6f)
    }

    @Test
    fun fractions_matchAmounts_andAreFinite() {
        val slices = listOf(ChartSlice("a", 1, 25), ChartSlice("b", 3, 75))
        assertEquals(listOf(0.25f, 0.75f), FinancialChart.fractions(slices))
        val huge = listOf(ChartSlice("a", Long.MAX_VALUE, 50), ChartSlice("b", Long.MAX_VALUE, 50))
        val fractions = FinancialChart.fractions(huge)
        assertTrue(fractions.all { it.isFinite() })
        assertEquals(1f, fractions.sum(), 1e-6f)
        assertEquals(listOf(0f, 0f), FinancialChart.fractions(listOf(ChartSlice("a", 0, 0), ChartSlice("b", 0, 0))))
    }

    // --------------------------------------------- halaman 2: kategori

    @Test
    fun categories_allNames_sortedByAmount() {
        val data = FinancialChart.expenseByCategory(
            listOf(
                expense("Makanan", 50_000), expense("Makanan", 30_000), // 80.000
                expense("bensin", 60_000), // kategori kustom
                expense("Belanja", 40_000),
                expense("Hiburan", 10_000),
                expense("Tagihan", 5_000),
                income(1_000_000), // pemasukan tidak ikut
            ),
        )
        assertEquals(listOf("Makanan", "Bensin", "Belanja", "Hiburan", "Tagihan"), labels(data))
        assertEquals(listOf(80_000L, 60_000L, 40_000L, 10_000L, 5_000L), amounts(data))
        assertFalse(data.slices.any { it.isOthers })
        assertEquals(100, data.slices.sumOf { it.percent })
    }

    @Test
    fun categories_legacyLainnya_staysSeparate() {
        val data = FinancialChart.expenseByCategory(
            listOf(
                expense("Lainnya", 90_000),
                expense("Makanan", 50_000),
                expense("Belanja", 40_000),
                expense("Tagihan", 30_000),
                expense("Hiburan", 10_000),
            ),
        )
        // 3 teratas dari SEMUA kategori asli: Lainnya 90.000, Makanan 50.000, Belanja 40.000.
        // Sisa (Tagihan 30.000 + Hiburan 10.000 = 40.000) digabung ke "Lainnya" di posisinya.
        assertEquals(listOf("Lainnya", "Makanan", "Belanja", "Tagihan", "Hiburan"), labels(data))
        assertEquals(listOf(90_000L, 50_000L, 40_000L, 30_000L, 10_000L), amounts(data))
        assertEquals(1, data.slices.count { it.label == "Lainnya" })
        assertEquals(220_000L, data.slices.sumOf { it.amount })
    }

    @Test
    fun categories_legacyLainnyaOutsideTopThree_staysSeparate() {
        val data = FinancialChart.expenseByCategory(
            listOf(
                expense("Makanan", 50_000), expense("Belanja", 40_000), expense("Tagihan", 30_000),
                expense("lainnya", 5_000), // huruf kecil pun dianggap "Lainnya"
                expense("Hiburan", 10_000),
            ),
        )
        assertEquals(listOf("Makanan", "Belanja", "Tagihan", "Hiburan", "Lainnya"), labels(data))
        assertEquals(5_000L, data.slices.last().amount)
        assertEquals(1, data.slices.count { it.label == "Lainnya" })
    }

    @Test
    fun categories_exactlyThree_noOthers() {
        val data = FinancialChart.expenseByCategory(
            listOf(expense("Makanan", 30), expense("Belanja", 20), expense("Tagihan", 10)),
        )
        assertEquals(listOf("Makanan", "Belanja", "Tagihan"), labels(data))
        assertFalse(data.slices.any { it.isOthers })
    }

    @Test
    fun categories_manyCategories_allSegments_totalPreserved() {
        val names = listOf("A", "B", "C", "D", "E", "F", "G", "H")
        val items = names.mapIndexed { i, name -> expense(name, (100 - i * 10).toLong()) }
        val data = FinancialChart.expenseByCategory(items)
        assertEquals(8, data.slices.size)
        assertEquals(items.sumOf { it.amount }, data.slices.sumOf { it.amount })
        assertEquals(100, data.slices.sumOf { it.percent })
    }

    @Test
    fun categories_tieIsDeterministic() {
        val first = FinancialChart.expenseByCategory(listOf(expense("Makanan", 1), expense("Belanja", 1)))
        val second = FinancialChart.expenseByCategory(listOf(expense("Belanja", 1), expense("Makanan", 1)))
        assertEquals(listOf("Belanja", "Makanan"), labels(first))
        assertEquals(first, second)
    }

    @Test
    fun categories_emptyWithoutExpenses() {
        assertTrue(FinancialChart.expenseByCategory(listOf(income(10_000))).isEmpty)
        assertTrue(FinancialChart.expenseByCategory(emptyList()).isEmpty)
    }

    @Test
    fun categories_sameNameIgnoringCaseAndSpaces() {
        val data = FinancialChart.expenseByCategory(listOf(expense("bensin", 15000), expense(" BENSIN ", 20000), expense("Paket   data", 5000), expense("paket data", 10000)))
        assertEquals(listOf("Bensin", "Paket data"), labels(data))
        assertEquals(listOf(35000L, 15000L), amounts(data))
    }

    @Test
    fun categories_trimAndBlankName() {
        val data = FinancialChart.expenseByCategory(listOf(expense(" Makanan ", 10), expense("Makanan", 5), expense("  ", 5)))
        assertEquals(listOf("Makanan", "Lainnya"), labels(data))
        assertEquals(15L, data.slices[0].amount)
    }

    @Test
    fun categories_overflowOfSeveralCategories_isSaturatedAndMarked() {
        val big = Long.MAX_VALUE / 2
        val data = FinancialChart.expenseByCategory(
            listOf(
                expense("A", big), expense("B", big), expense("C", big),
                // Satu kategori dengan total melebihi batas Long.
                expense("D", big), expense("d", big), expense(" D ", big),
            ),
        )
        assertTrue(data.isApproximate)
        assertTrue(data.slices.all { it.amount >= 0 })
        assertEquals(Long.MAX_VALUE, data.slices.first().amount)
        assertTrue(FinancialChart.fractions(data.slices).all { it.isFinite() && it >= 0f })
        assertEquals(100, data.slices.sumOf { it.percent })
    }

    // --------------------------------------------- perubahan data

    @Test
    fun chartFollowsAddEditDelete() {
        val makan = expense("Makanan", 50_000, id = "m")
        val belanja = expense("Belanja", 30_000, id = "b")
        val before = FinancialChart.expenseByCategory(listOf(makan, belanja))
        assertEquals(listOf(63, 37), percents(before)) // 62,5 / 37,5 -> seri, yang pertama dapat sisa

        // Tambah
        val added = FinancialChart.expenseByCategory(listOf(makan, belanja, expense("Tagihan", 20_000, id = "t")))
        assertEquals(listOf("Makanan", "Belanja", "Tagihan"), labels(added))
        // Edit (Belanja jadi 80.000 -> naik ke urutan pertama)
        val edited = FinancialChart.expenseByCategory(listOf(makan, belanja.copy(amount = 80_000)))
        assertEquals(listOf("Belanja", "Makanan"), labels(edited))
        // Hapus
        val deleted = FinancialChart.expenseByCategory(listOf(makan))
        assertEquals(listOf(100), percents(deleted))
    }

    @Test
    fun metadataOnlyChange_producesEqualChartData() {
        // Snapshot baru yang hanya mengubah hasPendingWrites -> data grafik SAMA,
        // jadi animasi tidak diulang.
        val pending = FinancialChart.expenseByCategory(listOf(expense("Makanan", 10, id = "x", pending = true)))
        val confirmed = FinancialChart.expenseByCategory(listOf(expense("Makanan", 10, id = "x", pending = false)))
        assertEquals(pending, confirmed)
    }

    /** Skenario uji manual G4 di TAHAP_6_GRAFIK.md. */
    @Test
    fun manualScenarioG4_percentagesAsDocumented() {
        val data = FinancialChart.expenseByCategory(
            listOf(
                expense("Makanan", 50_000), expense("Transportasi", 40_000), expense("Belanja", 30_000),
                expense("Hiburan", 10_000), expense("Tagihan", 5_000),
            ),
        )
        assertEquals(listOf("Makanan", "Transportasi", "Belanja", "Hiburan", "Tagihan"), labels(data))
        assertEquals(listOf(37, 30, 22, 7, 4), percents(data))
        assertEquals(5_000L, data.slices.last().amount)
    }
}
