package com.example.moneytracker.utils

/**
 * Logika field "Nominal" di form transaksi — pengganti `RupiahInputFormatter`
 * Flutter, dengan perbaikan bug B16.
 *
 * Bug B16 (Flutter): titik pemisah ribuan ikut tersimpan di teks field.
 * Backspace tepat setelah titik hanya menghapus titik itu, lalu formatter
 * memasang titik yang sama lagi, sehingga tombol hapus terasa "macet".
 *
 * Perbaikan: yang disimpan HANYA digit mentah (mis. "150000"). Titik hanya
 * tampilan (lewat `RupiahVisualTransformation`), jadi backspace selalu
 * menghapus satu digit.
 *
 * Asal angka [MAX_DIGITS] = 12: `RupiahInputFormatter(maxDigits: 12)` Flutter,
 * selaras dengan nominal maksimum Rp999.999.999.999 (12 digit) di
 * `TransactionValidator.MAX_AMOUNT` dan `firestore.rules`.
 */
object RupiahInput {

    const val MAX_DIGITS = 12

    /**
     * Menerima perubahan teks dari field.
     *
     * - Semua karakter selain 0–9 dibuang (mis. hasil tempel "Rp 15.000").
     * - Nol di depan dibuang ("007" -> "7"), jadi "0" saja = kosong.
     * - Jika hasilnya lebih dari [maxDigits] digit, perubahan DITOLAK dan
     *   nilai lama dipertahankan (perilaku sama dengan Flutter), bukan
     *   dipotong diam-diam.
     */
    fun accept(current: String, incoming: String, maxDigits: Int = MAX_DIGITS): String {
        val digits = incoming.filter { it in '0'..'9' }.trimStart('0')
        return if (digits.length > maxDigits) current else digits
    }

    /** Digit mentah -> nominal, `null` jika kosong. 12 digit selalu muat di `Long`. */
    fun toAmount(digits: String): Long? = digits.takeIf { it.isNotEmpty() }?.toLongOrNull()

    /** "1500000" -> "1.500.000" (titik setiap 3 digit dari kanan). */
    fun format(digits: String): String {
        val result = StringBuilder(digits.length + digits.length / 3)
        digits.forEachIndexed { index, char ->
            result.append(char)
            if (hasSeparatorAfter(digits.length, index)) result.append('.')
        }
        return result.toString()
    }

    /**
     * Posisi kursor di digit mentah -> posisi di teks bertitik.
     * Posisi = jumlah digit di kiri kursor + jumlah titik di antara digit-digit itu.
     * Contoh "1500" (tampil "1.500"): kursor setelah "1" (1) -> 2, yaitu setelah titik.
     */
    fun toTransformedOffset(digits: String, offset: Int): Int {
        val safe = offset.coerceIn(0, digits.length)
        var separators = 0
        for (index in 0 until safe) {
            if (hasSeparatorAfter(digits.length, index)) separators++
        }
        return safe + separators
    }

    /** Posisi di teks bertitik -> posisi di digit mentah (titik tidak dihitung). */
    fun toOriginalOffset(digits: String, transformedOffset: Int): Int {
        val formatted = format(digits)
        val safe = transformedOffset.coerceIn(0, formatted.length)
        return formatted.take(safe).count { it != '.' }
    }

    /**
     * Titik dipasang setelah digit ke-[index] jika sisa digit dari posisi itu
     * (termasuk dirinya) lebih dari 1 dan sisa bagi 3 = 1.
     * Contoh panjang 7 ("1500000"): setelah indeks 0 (sisa 7) dan 3 (sisa 4).
     */
    private fun hasSeparatorAfter(length: Int, index: Int): Boolean {
        val remaining = length - index
        return remaining > 1 && remaining % 3 == 1
    }
}
