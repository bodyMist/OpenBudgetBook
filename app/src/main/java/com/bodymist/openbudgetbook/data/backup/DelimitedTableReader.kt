package com.bodymist.openbudgetbook.data.backup

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

internal object DelimitedTableReader {
    fun read(bytes: ByteArray, onRow: (List<String>) -> Unit): String {
        val text = decode(bytes)
        val delimiter = delimiter(text)
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var closedQuote = false
        var index = 0

        fun finishField() {
            require(row.size < 16_384)
            row += field.toString()
            field.clear()
            closedQuote = false
        }

        fun finishRow() {
            finishField()
            onRow(row)
            row.clear()
        }

        while (index < text.length) {
            val c = text[index++]
            when {
                quoted && c == '"' -> {
                    if (text.getOrNull(index) == '"') {
                        field.append('"')
                        index++
                    } else {
                        quoted = false
                        closedQuote = true
                    }
                }
                quoted -> field.append(c)
                c == delimiter -> finishField()
                c == '\n' || c == '\r' -> {
                    if (c == '\r' && text.getOrNull(index) == '\n') index++
                    finishRow()
                }
                closedQuote -> require(c.isWhitespace())
                c == '"' && field.isEmpty() -> quoted = true
                else -> field.append(c)
            }
            require(field.length <= 65_536)
        }
        require(!quoted)
        if (field.isNotEmpty() || closedQuote || row.isNotEmpty()) finishRow()
        return if (delimiter == '\t') "TSV" else "CSV"
    }

    // Ignore quoted punctuation and leading blank/title lines before the column names.
    private fun delimiter(text: String): Char {
        val counts = linkedMapOf('\t' to 0, ',' to 0, ';' to 0)
        var quoted = false
        for (c in text) {
            when {
                c == '"' -> quoted = !quoted
                quoted -> continue
                c == '\r' || c == '\n' -> {
                    val best = counts.maxBy { it.value }
                    if (best.value >= 3) return best.key
                    counts.keys.forEach { counts[it] = 0 }
                }
                c in counts -> counts[c] = counts.getValue(c) + 1
            }
        }
        return counts.maxBy { it.value }.key
    }

    private fun decode(bytes: ByteArray): String {
        fun strict(charset: Charset, offset: Int = 0) =
            charset.newDecoder().decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()

        return when {
            bytes.startsWithBytes(0xEF, 0xBB, 0xBF) -> strict(Charsets.UTF_8, 3)
            bytes.startsWithBytes(0xFF, 0xFE) -> strict(Charsets.UTF_16LE, 2)
            bytes.startsWithBytes(0xFE, 0xFF) -> strict(Charsets.UTF_16BE, 2)
            else -> try {
                strict(Charsets.UTF_8)
            } catch (e: CharacterCodingException) {
                for (name in listOf("x-windows-949", "MS949", "CP949", "EUC-KR")) {
                    if (!Charset.isSupported(name)) continue
                    try {
                        return strict(Charset.forName(name))
                    } catch (_: CharacterCodingException) {
                        // Some platforms only expose a subset of the Korean code page.
                    }
                }
                throw e
            }
        }
    }
}

internal fun ByteArray.startsWithBytes(vararg prefix: Int) =
    size >= prefix.size && prefix.indices.all { (this[it].toInt() and 0xff) == prefix[it] }
