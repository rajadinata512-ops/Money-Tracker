package com.example.moneytracker.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.moneytracker.utils.RupiahInput

/**
 * Menampilkan digit mentah "150000" sebagai "150.000" TANPA mengubah isi
 * field (perbaikan bug B16). Perhitungan titik dan posisi kursor ada di
 * [RupiahInput] supaya bisa diuji tanpa Compose.
 *
 * Dibuat `object` (satu instance) supaya Compose tidak menganggapnya
 * berubah setiap recomposition.
 */
object RupiahVisualTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = RupiahInput.toTransformedOffset(digits, offset)
            override fun transformedToOriginal(offset: Int): Int = RupiahInput.toOriginalOffset(digits, offset)
        }
        return TransformedText(AnnotatedString(RupiahInput.format(digits)), mapping)
    }
}
