package com.example.moneytracker.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimpleJsonTest {

    @Test
    fun parsesReceiptShapedObject() {
        val json = SimpleJson.parse(
            """{"adalahStruk": true, "judul": "Indomaret", "items": ["Teh", "Roti"], "nominal": 75000, "kategori": "Makanan", "tanggal": ""}""",
        ) as Map<*, *>
        assertEquals(true, json["adalahStruk"])
        assertEquals("Indomaret", json["judul"])
        assertEquals(listOf("Teh", "Roti"), json["items"])
        assertEquals(75000L, json["nominal"])
        assertEquals("", json["tanggal"])
        assertEquals(listOf("adalahStruk", "judul", "items", "nominal", "kategori", "tanggal"), json.keys.toList())
    }

    @Test
    fun numbers_integerIsLong_decimalIsDouble() {
        assertEquals(-12L, SimpleJson.parse("-12"))
        assertEquals(75000.5, SimpleJson.parse("75000.5"))
        assertEquals(1.5e3, SimpleJson.parse("1.5E3"))
        // Melebihi Long -> Double, bukan error.
        assertTrue(SimpleJson.parse("99999999999999999999") is Double)
    }

    @Test
    fun strings_escapesAndUnicode() {
        assertEquals("a\"b\\c/d\ne\tf", SimpleJson.parse(""""a\"b\\c\/d\ne\tf""""))
        assertEquals("Kopi ☕ é", SimpleJson.parse(""""Kopi \u2615 \u00e9""""))
    }

    @Test
    fun literalsAndEmptyContainers() {
        assertNull(SimpleJson.parse("null"))
        assertEquals(false, SimpleJson.parse(" false "))
        assertEquals(emptyMap<String, Any?>(), SimpleJson.parse("{}"))
        assertEquals(emptyList<Any?>(), SimpleJson.parse("[ ]"))
    }

    @Test
    fun invalidJson_throws() {
        val invalid = listOf(
            "", "{", "{\"a\":}", "{\"a\" 1}", "[1,]", "01", "1.", "-", "tru", "\"tanpa tutup",
            "{\"a\":1} sisa", "{a:1}", "\"\\x\"", "\"baris\nbaru\"",
        )
        for (text in invalid) {
            try {
                SimpleJson.parse(text)
                throw AssertionError("seharusnya gagal: $text")
            } catch (e: JsonParseException) {
                // benar
            }
        }
    }

    @Test
    fun tooDeep_throws() {
        val deep = "[".repeat(SimpleJson.MAX_DEPTH + 2) + "]".repeat(SimpleJson.MAX_DEPTH + 2)
        try {
            SimpleJson.parse(deep)
            throw AssertionError("seharusnya gagal")
        } catch (e: JsonParseException) {
            // benar
        }
    }
}
