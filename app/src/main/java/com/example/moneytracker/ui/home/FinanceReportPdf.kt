package com.example.moneytracker.ui.home

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

internal fun writeFinancePdf(report: FinanceExport, output: OutputStream) {
    val doc = PdfDocument()
    val navy = Color.rgb(39, 55, 77)
    val blue = Color.rgb(82, 109, 130)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var pageNumber = 0
    var page: PdfDocument.Page? = null
    var y = 0f
    fun text(c: Canvas, value: String, x: Float, baseline: Float, size: Float = 11f, bold: Boolean = false, color: Int = navy) {
        p.color = color; p.textSize = size; p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(value, x, baseline, p)
    }
    fun lines(value: String, width: Float): List<String> {
        p.textSize = 11f; p.typeface = Typeface.DEFAULT
        var rest = value.replace(Regex("[\\r\\n\\t]+"), " ").trim()
        val result = mutableListOf<String>()
        while (rest.isNotEmpty()) {
            var count = p.breakText(rest, true, width, null).coerceAtLeast(1)
            if (count < rest.length) {
                val space = rest.lastIndexOf(' ', count - 1)
                if (space > 0) count = space
            }
            result.add(rest.take(count)); rest = rest.drop(count).trimStart()
        }
        return result.ifEmpty { listOf("-") }
    }
    fun finish() {
        page?.let { current ->
            text(current.canvas, "Money Tracker  |  Halaman $pageNumber", 36f, 816f, 10f, color = blue)
            doc.finishPage(current)
        }; page = null
    }
    fun start() {
        finish(); pageNumber++
        val current = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
        page = current
        val c = current.canvas
        p.color = navy; c.drawRect(0f, 0f, 595f, 76f, p)
        text(c, "MONEY TRACKER", 36f, 34f, 20f, true, Color.WHITE)
        text(c, "Laporan keuangan | ${report.period}", 36f, 56f, 12f, color = Color.WHITE)
        text(c, "Pemasukan: ${financeRp(report.income)}", 36f, 100f, 11f, true)
        text(c, "Pengeluaran: ${financeRp(report.expense)}", 36f, 118f, 11f, true)
        text(c, "Saldo: ${financeRp(report.balance)}", 36f, 136f, 11f, true,
            if (report.balance.signum() < 0) Color.rgb(167, 51, 64) else navy)
        y = 158f
        text(c, "${report.items.size} transaksi", 36f, y, 10f, color = blue); y += 16f
        if (report.warning.isNotBlank()) {
            lines(report.warning, 523f).forEach { text(c, it, 36f, y, 10f, color = blue); y += 14f }
        }
        y += 8f
        p.color = blue; c.drawRect(36f, y - 13f, 559f, y + 9f, p)
        text(c, "Tanggal / Jenis", 43f, y, 10f, true, Color.WHITE)
        text(c, "Judul / Kategori", 170f, y, 10f, true, Color.WHITE)
        text(c, "Nominal", 435f, y, 10f, true, Color.WHITE)
        y += 26f
    }
    try {
        start()
        report.items.forEach { tx ->
            val detail = lines(tx.title, 250f) + lines(tx.category, 250f)
            var offset = 0
            while (offset < detail.size) {
                if (y + 42f > 785f) start()
                val capacity = ((785f - y - 15f) / 15f).toInt().coerceAtLeast(1)
                val count = minOf(detail.size - offset, capacity)
                val c = checkNotNull(page).canvas
                if (offset == 0) {
                    text(c, report.date(tx), 43f, y, 10f)
                    text(c, tx.type.label, 43f, y + 15f, 10f, color = blue)
                    text(c, financeRp(tx.amount), 435f, y, 10f, true)
                } else text(c, "Lanjutan", 43f, y, 10f, color = blue)
                for (i in 0 until count) text(c, detail[offset + i], 170f, y + i * 15f)
                y += maxOf(2, count) * 15f + 12f
                p.color = Color.rgb(221, 230, 237); c.drawLine(36f, y - 8f, 559f, y - 8f, p)
                offset += count
            }
        }
        if (report.items.isEmpty()) text(checkNotNull(page).canvas, "Belum ada transaksi pada periode ini.", 43f, y)
        finish(); doc.writeTo(output)
    } finally {
        // A page must be finished before closing PdfDocument.
        finish(); doc.close()
    }
}
