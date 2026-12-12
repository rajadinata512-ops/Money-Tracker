package com.example.moneytracker.utils

/** Teks bukan JSON yang valid. */
class JsonParseException(message: String) : IllegalArgumentException(message)

/**
 * Pembaca JSON kecil untuk hasil AI scan struk (Tahap 7).
 *
 * Kenapa tidak memakai library (mis. kotlinx-serialization-json, kandidat di
 * Tahap 1)? Jawaban AI hanya SATU objek kecil (5–6 field). Pembaca ini
 * ±100 baris, murni Kotlin (bisa diuji tanpa Android), dan tidak menambah
 * dependency / risiko bentrok versi dengan library yang dibawa Firebase.
 *
 * Hasil:
 * - objek  -> `Map<String, Any?>` (urutan field dipertahankan)
 * - array  -> `List<Any?>`
 * - string -> `String`
 * - angka  -> `Long` jika bilangan bulat yang muat di Long, selain itu `Double`
 * - true/false -> `Boolean`, null -> `null`
 *
 * Mengikuti RFC 8259 (termasuk escape `\uXXXX`); spasi di luar nilai diabaikan.
 */
object SimpleJson {

    /** Batas kedalaman objek/array bersarang; jawaban scan hanya 2 tingkat. */
    const val MAX_DEPTH = 32

    /** @throws JsonParseException jika teks bukan JSON yang valid. */
    fun parse(text: String): Any? {
        val reader = Reader(text)
        reader.skipSpaces()
        val value = reader.readValue(depth = 0)
        reader.skipSpaces()
        if (!reader.atEnd()) reader.fail("teks tambahan setelah JSON")
        return value
    }

    /**
     * Kebalikan [parse] (Tahap 8: menyimpan transfer tamu tertunda).
     * Menerima Map (kunci String), List, String, Long/Int, Boolean, null.
     * Double sengaja ditolak: semua angka di aplikasi ini bilangan bulat.
     */
    fun stringify(value: Any?): String = StringBuilder().also { write(it, value) }.toString()

    private fun write(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(value)
            is Long, is Int -> out.append(value)
            is String -> writeString(out, value)
            is Map<*, *> -> {
                out.append('{')
                value.entries.forEachIndexed { index, (key, item) ->
                    require(key is String) { "Kunci JSON harus String" }
                    if (index > 0) out.append(',')
                    writeString(out, key)
                    out.append(':')
                    write(out, item)
                }
                out.append('}')
            }
            is List<*> -> {
                out.append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    write(out, item)
                }
                out.append(']')
            }
            else -> throw IllegalArgumentException("Tipe tidak didukung: ${value::class.simpleName}")
        }
    }

    private fun writeString(out: StringBuilder, text: String) {
        out.append('"')
        for (c in text) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c == '\n' -> out.append("\\n")
                c == '\r' -> out.append("\\r")
                c == '\t' -> out.append("\\t")
                c < ' ' -> out.append("\\u").append(String.format("%04x", c.code))
                else -> out.append(c)
            }
        }
        out.append('"')
    }

    private class Reader(private val s: String) {
        private var i = 0

        fun atEnd() = i >= s.length

        fun fail(reason: String): Nothing = throw JsonParseException("JSON tidak valid di posisi $i: $reason")

        fun skipSpaces() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        }

        fun readValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail("terlalu dalam")
            if (atEnd()) fail("nilai tidak ada")
            return when (val c = s[i]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> readWord("true", true)
                'f' -> readWord("false", false)
                'n' -> readWord("null", null)
                else -> if (c == '-' || c in '0'..'9') readNumber() else fail("karakter '$c' tidak terduga")
            }
        }

        private fun readWord(word: String, value: Any?): Any? {
            if (!s.startsWith(word, i)) fail("kata tidak dikenal")
            i += word.length
            return value
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            i++ // {
            val result = LinkedHashMap<String, Any?>()
            skipSpaces()
            if (i < s.length && s[i] == '}') { i++; return result }
            while (true) {
                skipSpaces()
                if (atEnd() || s[i] != '"') fail("nama field harus string")
                val key = readString()
                skipSpaces()
                if (atEnd() || s[i] != ':') fail("tanda ':' tidak ada")
                i++
                skipSpaces()
                result[key] = readValue(depth + 1)
                skipSpaces()
                if (atEnd()) fail("objek tidak ditutup")
                when (s[i]) {
                    ',' -> i++
                    '}' -> { i++; return result }
                    else -> fail("tanda ',' atau '}' tidak ada")
                }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            i++ // [
            val result = ArrayList<Any?>()
            skipSpaces()
            if (i < s.length && s[i] == ']') { i++; return result }
            while (true) {
                skipSpaces()
                result += readValue(depth + 1)
                skipSpaces()
                if (atEnd()) fail("array tidak ditutup")
                when (s[i]) {
                    ',' -> i++
                    ']' -> { i++; return result }
                    else -> fail("tanda ',' atau ']' tidak ada")
                }
            }
        }

        private fun readString(): String {
            i++ // "
            val out = StringBuilder()
            while (true) {
                if (atEnd()) fail("string tidak ditutup")
                val c = s[i++]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' -> {
                        if (atEnd()) fail("escape terpotong")
                        when (val e = s[i++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("escape \\u terpotong")
                                val code = s.substring(i, i + 4).toIntOrNull(16) ?: fail("escape \\u tidak valid")
                                out.append(code.toChar())
                                i += 4
                            }
                            else -> fail("escape '\\$e' tidak dikenal")
                        }
                    }
                    c < ' ' -> fail("karakter kontrol di dalam string")
                    else -> out.append(c)
                }
            }
        }

        private fun readNumber(): Any {
            val start = i
            if (s[i] == '-') i++
            if (atEnd()) fail("angka terpotong")
            if (s[i] == '0') {
                i++
            } else if (s[i] in '1'..'9') {
                while (i < s.length && s[i] in '0'..'9') i++
            } else {
                fail("angka tidak valid")
            }
            var isInteger = true
            if (i < s.length && s[i] == '.') {
                isInteger = false
                i++
                if (atEnd() || s[i] !in '0'..'9') fail("angka desimal tidak valid")
                while (i < s.length && s[i] in '0'..'9') i++
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                isInteger = false
                i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                if (atEnd() || s[i] !in '0'..'9') fail("eksponen tidak valid")
                while (i < s.length && s[i] in '0'..'9') i++
            }
            val literal = s.substring(start, i)
            if (isInteger) literal.toLongOrNull()?.let { return it }
            return literal.toDoubleOrNull() ?: fail("angka tidak valid")
        }
    }
}
