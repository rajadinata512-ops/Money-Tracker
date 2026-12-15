package com.example.moneytracker.ui.home

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceReportDataTest {
    private val zone = ZoneId.of("Asia/Jakarta")
    private val month = YearMonth.of(2026, 12)
    private val items = listOf(
        TransactionModel("a", "=1+1 <&>", 1_000_000, Instant.parse("2026-11-30T17:00:00Z"), TransactionType.INCOME, "Gaji"),
        TransactionModel("b", "Bensin", 850_000, Instant.parse("2026-12-15T03:00:00Z"), TransactionType.EXPENSE, "Transportasi"),
        TransactionModel("c", "Makanan", 150_000, Instant.parse("2026-12-15T03:00:00Z"), TransactionType.EXPENSE, "Makanan"),
        TransactionModel("d", "Belanja", 60_000, Instant.parse("2026-11-30T16:59:59Z"), TransactionType.EXPENSE, "Lainnya"),
    )
    @Test fun monthFilterUsesLocalDate() {
        assertEquals(3, financeItems(items, month, zone).size)
        assertEquals(4, financeItems(items, null, zone).size)
    }
    @Test fun budgetUsesExpensesOnly() {
        val selected = financeItems(items, month, zone)
        assertEquals(BigInteger.valueOf(1_000_000), financeTotal(selected, false))
        assertEquals(BigInteger.valueOf(85), financePercent(BigInteger.valueOf(850_000), 1_000_000))
        assertEquals(BigInteger.valueOf(110), financePercent(BigInteger.valueOf(1_100_000), 1_000_000))
        assertEquals(BigInteger.ZERO, financePercent(BigInteger.ZERO, 0))
    }
    @Test fun reportTotalsAndNegativeBalance() {
        val report = FinanceExport(items, "Semua transaksi", zone, "")
        assertEquals(BigInteger.valueOf(-60_000), report.balance)
        assertEquals("-Rp60.000", financeRp(report.balance))
    }
    @Test fun xlsxUsesTextCellsForUserInput() {
        val bytes = ByteArrayOutputStream()
        writeFinanceXlsx(FinanceExport(items, "Semua transaksi", zone, ""), bytes)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        assertTrue(entries.containsKey("xl/workbook.xml"))
        val sheet = checkNotNull(entries["xl/worksheets/sheet1.xml"])
        assertTrue(sheet.contains("t=\"inlineStr\""))
        assertTrue(sheet.contains("=1+1 &lt;&amp;&gt;"))
        assertTrue(!sheet.contains("<f>"))
    }
}
