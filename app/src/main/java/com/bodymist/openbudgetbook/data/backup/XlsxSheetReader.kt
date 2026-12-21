package com.bodymist.openbudgetbook.data.backup

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParser.END_DOCUMENT
import org.xmlpull.v1.XmlPullParser.END_TAG
import org.xmlpull.v1.XmlPullParser.START_TAG
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Resolve the workbook first, since ZIP order need not match sheet or shared-string order. */
internal object XlsxSheetReader {
    fun read(bytes: ByteArray, onRow: (List<String>) -> Unit) {
        val strings = mutableListOf<String>()
        var firstId: String? = null
        val targets = mutableMapOf<String, String>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            val input = LimitedInput(zip)
            val buffer = ByteArray(8192)
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++count > 4096) throw ImportSizeException()
                when (entry.name) {
                    "xl/sharedStrings.xml" -> parse(input) {
                        if (name == "si") {
                            if (strings.size >= 500_000) throw ImportSizeException()
                            strings += readString()
                        }
                    }
                    "xl/workbook.xml" -> parse(input) {
                        if (name == "sheet" && firstId == null) firstId = attribute("id")
                    }
                    "xl/_rels/workbook.xml.rels" -> parse(input) {
                        if (name == "Relationship" && attribute("TargetMode") != "External") {
                            val id = attribute("Id")
                            val target = attribute("Target")
                            if (id != null && target != null) {
                                targets[id] = if (target.startsWith('/')) target.drop(1)
                                    else "xl/" + target.removePrefix("./")
                            }
                        }
                    }
                }
                // Include even ignored entries in the decompression limit.
                while (input.read(buffer) != -1) { /* drain */ }
            }
        }

        val path = firstId?.let { targets[it] } ?: "xl/worksheets/sheet1.xml"
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: throw IllegalArgumentException("Missing worksheet")
                if (entry.name == path) {
                    parse(zip) { if (name == "row") onRow(readRow(strings)) }
                    return
                }
            }
        }
    }

    private class LimitedInput(input: InputStream) : FilterInputStream(input) {
        private var remaining = 64 * 1024 * 1024

        override fun read(): Int = super.read().also { if (it >= 0 && --remaining < 0) throw ImportSizeException() }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            super.read(buffer, offset, length).also {
                if (it > 0) {
                    remaining -= it
                    if (remaining < 0) throw ImportSizeException()
                }
            }
    }

    private fun parse(input: InputStream, onStart: XmlPullParser.() -> Unit) {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(input, null)
        while (parser.next() != END_DOCUMENT) {
            if (parser.eventType == START_TAG) parser.onStart()
        }
    }

    private fun XmlPullParser.attribute(key: String): String? =
        (0 until attributeCount).firstOrNull { getAttributeName(it) == key }?.let { getAttributeValue(it) }

    private fun XmlPullParser.readRow(strings: List<String>): List<String> {
        val row = mutableListOf<String>()
        val rowDepth = depth
        while (next() != END_DOCUMENT && !(eventType == END_TAG && depth == rowDepth)) {
            if (eventType != START_TAG || name != "c") continue
            val column = attribute("r")?.let { ref ->
                var value = 0
                for (c in ref) {
                    if (c !in 'A'..'Z') break
                    value = value * 26 + (c - 'A') + 1
                    require(value <= 16_384)
                }
                value - 1
            } ?: row.size
            require(column in row.size until 16_384)
            while (row.size < column) row += ""
            val type = attribute("t")
            val cellDepth = depth
            var value = ""
            while (next() != END_DOCUMENT && !(eventType == END_TAG && depth == cellDepth)) {
                if (eventType != START_TAG) continue
                when (name) {
                    "is" -> value = readString()
                    "v" -> value = nextText()
                }
            }
            row += when (type) {
                "s" -> if (value.isBlank()) "" else strings[value.trim().toInt()]
                "e", "b" -> ""
                else -> value
            }
        }
        return row
    }

    // Both inline and shared strings can contain several formatted text runs.
    private fun XmlPullParser.readString(): String {
        val start = depth
        val result = StringBuilder()
        var phonetic = false
        while (next() != END_DOCUMENT && !(eventType == END_TAG && depth == start)) {
            if (name == "rPh") phonetic = eventType == START_TAG
            if (!phonetic && eventType == START_TAG && name == "t") {
                result.append(nextText())
                require(result.length <= 65_536)
            }
        }
        return result.toString()
    }
}
