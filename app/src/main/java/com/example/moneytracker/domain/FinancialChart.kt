package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionModel
import com.example.moneytracker.data.model.TransactionType

/**
 * Satu potongan donut + satu baris legend.
 *
 * @property percent persen bulat. Semua potongan satu grafik dijumlah = 100
 *   (metode sisa terbesar), jadi legend tidak pernah berjumlah 99% / 101%.
 * @property isOthers potongan "Lainnya" (gabungan dan/atau kategori asli "Lainnya").
 */
data class ChartSlice(
    val label: String,
    val amount: Long,
    val percent: Int,
    val isOthers: Boolean = false,
) {
    /**
     * Ada nilainya tetapi < 0,5% sehingga bulat jadi 0: ditampilkan "<1%".
     * Label persen adalah hasil PEMBULATAN; sudut donut tetap memakai
     * proporsi nominal yang sebenarnya.
     */
    val isTiny: Boolean get() = amount > 0 && percent == 0

    val percentLabel: String get() = if (isTiny) "<1%" else "$percent%"
}

/**
 * Data satu halaman grafik.
 *
 * @property isApproximate `true` jika ada total yang mencapai batas `Long`
 *   (9.223.372.036.854.775.807) dan ditahan di batas itu. Nominal & persen
 *   lalu hanya PERKIRAAN dan UI wajib memberi tahu. Praktis tidak terjadi
 *   (butuh > 9,2 juta transaksi bernominal maksimum).
 */
data class ChartData(val slices: List<ChartSlice>, val isApproximate: Boolean = false) {
    val isEmpty: Boolean get() = slices.isEmpty()

    companion object {
        val EMPTY = ChartData(emptyList())
    }
}

/**
 * Data grafik kartu "Ringkasan Keuangan" (Tahap 6) — padanan perhitungan di
 * `summary_chart.dart` Flutter, tetapi murni Kotlin (bisa diuji) dan memakai
 * `Long` rupiah utuh.
 *
 * Sumber data: transaksi VALID milik sesi aktif (`TransactionListState.Ready`).
 * Dokumen yang dilewati tidak ikut, sama dengan kartu saldo; peringatannya
 * sudah tampil di dashboard (Tahap 5).
 *
 * Hasilnya `data class`, jadi data yang nominalnya sama dianggap SAMA walaupun
 * daftar transaksinya objek baru (mis. hanya metadata Firestore yang berubah).
 * UI memakai ini supaya animasi tidak diulang tanpa perubahan nominal.
 */
object FinancialChart {

    /**
     * Asal angka 3: `_explicitCategoryLimit = 3` di Flutter — maksimal 3 kategori
     * terbesar ditampilkan sendiri, sisanya digabung jadi "Lainnya" supaya
     * legend muat. Maksimal 4 potongan.
     */
    const val TOP_CATEGORY_LIMIT = 3

    const val OTHERS_LABEL = "Lainnya"

    /**
     * Halaman 1: Pemasukan vs Pengeluaran. Kosong jika totalnya 0 (padanan
     * `total <= 0` -> placeholder di Flutter). Hanya pengeluaran -> 0% / 100%.
     */
    fun incomeVsExpense(summary: FinancialSummary): ChartData {
        val amounts = listOf(summary.totalIncome.coerceAtLeast(0), summary.totalExpense.coerceAtLeast(0))
        if (amounts.all { it == 0L }) return ChartData.EMPTY
        val percents = percentages(amounts)
        return ChartData(
            slices = listOf(
                ChartSlice(TransactionType.INCOME.label, amounts[0], percents[0]),
                ChartSlice(TransactionType.EXPENSE.label, amounts[1], percents[1]),
            ),
            isApproximate = summary.hasOverflow,
        )
    }

    /**
     * Halaman 2: pengeluaran per kategori — 3 terbesar + "Lainnya".
     *
     * Aturan (Tahap 6 final fix, sama dengan Flutter + perbaikan label ganda):
     * 1. Hanya pengeluaran. Kategori dikelompokkan menurut namanya, spasi
     *    awal/akhir diabaikan; nama kosong dihitung sebagai "Lainnya".
     *    Nama di Firestore TIDAK diubah (hanya untuk tampilan).
     * 2. SEMUA kategori asli — termasuk yang bernama "Lainnya" — diurutkan dari
     *    nominal terbesar (nominal sama -> urut nama), lalu diambil 3 teratas.
     * 3. Kategori di luar 3 teratas dijumlah menjadi sisa.
     * 4. Jika kategori asli "Lainnya" ada di 3 teratas, sisa DIGABUNG ke
     *    potongan itu (di posisinya), supaya tidak ada dua label "Lainnya".
     *    Jika tidak, sisa ditambahkan sebagai potongan "Lainnya" terakhir
     *    (seperti Flutter).
     * Hasil: maks. 4 potongan, satu "Lainnya", jumlah nominal potongan = total
     * pengeluaran (tanpa yang hilang / dihitung dua kali). Penjumlahan aman dari
     * overflow; jika sampai batas, [ChartData.isApproximate] = true.
     */
    fun expenseByCategory(transactions: List<TransactionModel>): ChartData {
        var overflow = false
        fun add(a: Long, b: Long): Long = try {
            Math.addExact(a, b)
        } catch (e: ArithmeticException) {
            overflow = true
            Long.MAX_VALUE
        }

        // Kunci tampilan: "Lainnya" (tanpa melihat huruf besar/kecil) disatukan.
        val totals = LinkedHashMap<String, Long>()
        for (transaction in transactions) {
            if (transaction.type != TransactionType.EXPENSE || transaction.amount <= 0) continue
            val name = displayName(transaction.category)
            totals[name] = add(totals[name] ?: 0L, transaction.amount)
        }
        if (totals.isEmpty()) return ChartData.EMPTY

        val sorted = totals.entries
            .map { it.key to it.value }
            .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
        val top = sorted.take(TOP_CATEGORY_LIMIT).toMutableList()
        var rest = 0L
        for ((_, amount) in sorted.drop(TOP_CATEGORY_LIMIT)) rest = add(rest, amount)

        val othersIndex = top.indexOfFirst { it.first == OTHERS_LABEL }
        if (rest > 0) {
            if (othersIndex >= 0) {
                top[othersIndex] = OTHERS_LABEL to add(top[othersIndex].second, rest)
            } else {
                top += OTHERS_LABEL to rest
            }
        }

        val percents = percentages(top.map { it.second })
        return ChartData(
            slices = top.mapIndexed { i, (label, amount) ->
                ChartSlice(label, amount, percents[i], isOthers = label == OTHERS_LABEL)
            },
            isApproximate = overflow,
        )
    }

    /**
     * Persen bulat dengan metode sisa terbesar (largest remainder):
     * setiap nilai dibulatkan ke bawah, lalu sisa poin dibagikan ke pecahan
     * terbesar (seri -> urutan lebih awal). Hasil selalu berjumlah 100 jika
     * total > 0. Perhitungan memakai `Double` dari nilai >= 0, jadi tidak ada
     * NaN / tak hingga (total maks. ±4 × 9,2e18, jauh di bawah batas Double).
     *
     * Contoh 1/3, 1/3, 1/3 -> 33,333… -> 33 + 33 + 33 = 99 -> sisa 1 ke yang
     * pertama -> 34, 33, 33. (Flutter: `toStringAsFixed(0)` -> 33, 33, 33.)
     */
    fun percentages(amounts: List<Long>): List<Int> {
        val total = amounts.fold(0.0) { sum, value -> sum + value.coerceAtLeast(0).toDouble() }
        if (total <= 0.0) return amounts.map { 0 }
        val exact = amounts.map { it.coerceAtLeast(0).toDouble() * 100.0 / total }
        val floors = exact.map { kotlin.math.floor(it).toInt() }.toMutableList()
        var remaining = 100 - floors.sum()
        val byRemainder = exact.indices.sortedWith(
            compareByDescending<Int> { exact[it] - floors[it] }.thenBy { it },
        )
        for (index in byRemainder) {
            if (remaining <= 0) break
            if (exact[index] > 0.0) {
                floors[index]++
                remaining--
            }
        }
        return floors
    }

    /** Proporsi untuk sudut donut (0..1, berjumlah 1), dari nominal sebenarnya. */
    fun fractions(slices: List<ChartSlice>): List<Float> {
        val total = slices.fold(0.0) { sum, slice -> sum + slice.amount.coerceAtLeast(0).toDouble() }
        return if (total <= 0.0) slices.map { 0f } else slices.map { (it.amount.coerceAtLeast(0) / total).toFloat() }
    }

    private fun displayName(category: String): String {
        val name = category.trim()
        return if (name.isEmpty() || name.equals(OTHERS_LABEL, ignoreCase = true)) OTHERS_LABEL else name
    }
}
