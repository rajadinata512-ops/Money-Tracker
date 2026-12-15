package com.example.moneytracker.ui.home

import com.example.moneytracker.data.model.TransactionModel
import java.math.BigInteger
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.io.OutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

internal val financeLocale = Locale("id", "ID")
internal fun financeMonth(month: YearMonth): String = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", financeLocale))
internal fun financeRp(n: BigInteger): String = (if (n.signum() < 0) "-" else "") + "Rp" + n.abs().toString().reversed().chunked(3).joinToString(".").reversed()
internal fun financeRp(n: Long): String = financeRp(BigInteger.valueOf(n))
internal fun financeItems(items: List<TransactionModel>, month: YearMonth?, zone: ZoneId): List<TransactionModel> =
    items.filter { month == null || YearMonth.from(it.date.atZone(zone)) == month }.sortedByDescending { it.date }
internal fun financeTotal(items: List<TransactionModel>, income: Boolean): BigInteger =
    items.filter { it.isIncome == income }.fold(BigInteger.ZERO) { sum, tx -> sum + BigInteger.valueOf(tx.amount) }
internal fun financePercent(spent: BigInteger, budget: Long): BigInteger =
    if (budget > 0) spent * BigInteger.valueOf(100) / BigInteger.valueOf(budget) else BigInteger.ZERO

internal data class FinanceExport(val items: List<TransactionModel>, val period: String, val zone: ZoneId, val warning: String) {
    val income = financeTotal(items, true)
    val expense = financeTotal(items, false)
    val balance = income - expense
    fun date(tx: TransactionModel): String = tx.date.atZone(zone).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", financeLocale))
}

// Inline string cells prevent spreadsheet formula interpretation of user-entered titles.
private fun financeXml(value: String): String = buildString {
    value.take(32767).forEach { c ->
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> if (c == '\n' || c == '\r' || c == '\t' || (c >= ' ' && c != '\uFFFE' && c != '\uFFFF')) append(c)
        }
    }
}

internal fun writeFinanceXlsx(report: FinanceExport, output: OutputStream) {
    val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    val pkg = "http://schemas.openxmlformats.org/package/2006/relationships"
    val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    ZipOutputStream(output).use { zip ->
        fun entry(name: String, text: String) {
            zip.putNextEntry(ZipEntry(name)); zip.write((xml + text).toByteArray(Charsets.UTF_8)); zip.closeEntry()
        }
        entry("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
        entry("_rels/.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        entry("xl/workbook.xml", """<workbook xmlns="$ns" xmlns:r="$rel"><sheets><sheet name="Laporan Keuangan" sheetId="1" r:id="rId1"/></sheets></workbook>""")
        entry("xl/_rels/workbook.xml.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="$rel/styles" Target="styles.xml"/></Relationships>""")
        entry("xl/styles.xml", """<styleSheet xmlns="$ns"><numFmts count="1"><numFmt numFmtId="164" formatCode="&quot;Rp&quot;#,##0;[Red]-&quot;Rp&quot;#,##0"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><color rgb="FFFFFFFF"/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF526D82"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")
        zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
        fun write(s: String) = zip.write(s.toByteArray(Charsets.UTF_8))
        fun text(ref: String, s: String, style: Int = 0) = """<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">${financeXml(s)}</t></is></c>"""
        fun amount(ref: String, n: BigInteger) = if (n.abs().toString().length <= 15) """<c r="$ref" s="2"><v>$n</v></c>""" else text(ref, financeRp(n))
        fun row(n: Int, vararg cells: String) = write("<row r=\"$n\">" + cells.joinToString("") + "</row>")
        write(xml + """<worksheet xmlns="$ns"><sheetViews><sheetView workbookViewId="0"><pane ySplit="8" topLeftCell="A9" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols><col min="1" max="1" width="24" customWidth="1"/><col min="2" max="2" width="42" customWidth="1"/><col min="3" max="3" width="24" customWidth="1"/><col min="4" max="4" width="16" customWidth="1"/><col min="5" max="5" width="24" customWidth="1"/></cols><sheetData>""")
        row(1, text("A1", "MONEY TRACKER | LAPORAN KEUANGAN", 1))
        row(2, text("A2", "Periode"), text("B2", report.period))
        row(3, text("A3", "Pemasukan"), amount("B3", report.income))
        row(4, text("A4", "Pengeluaran"), amount("B4", report.expense))
        row(5, text("A5", "Saldo"), amount("B5", report.balance))
        row(6, text("A6", "Status data"), text("B6", report.warning.ifBlank { "Data yang tersedia pada saat ekspor" }))
        row(7, text("A7", "Jumlah transaksi"), "<c r=\"B7\"><v>${report.items.size}</v></c>")
        row(8, *listOf("Tanggal", "Judul", "Kategori", "Jenis", "Nominal (Rp)").mapIndexed { i, s -> text("${'A'+i}8", s, 1) }.toTypedArray())
        report.items.forEachIndexed { i, tx ->
            val n = i + 9
            row(n, text("A$n", report.date(tx)), text("B$n", tx.title), text("C$n", tx.category), text("D$n", tx.type.label), amount("E$n", BigInteger.valueOf(tx.amount)))
        }
        write("</sheetData><autoFilter ref=\"A8:E${report.items.size+8}\"/><mergeCells count=\"1\"><mergeCell ref=\"A1:E1\"/></mergeCells></worksheet>")
        zip.closeEntry()
    }
}
