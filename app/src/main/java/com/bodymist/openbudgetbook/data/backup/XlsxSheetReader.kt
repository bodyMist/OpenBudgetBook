package com.bodymist.openbudgetbook.data.backup

import android.util.Xml
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipFile
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParser.END_DOCUMENT
import org.xmlpull.v1.XmlPullParser.END_TAG
import org.xmlpull.v1.XmlPullParser.START_TAG
import org.xmlpull.v1.XmlPullParserException

internal object XlsxSheetReader {
    private const val MAX_BYTES = 64L * 1024 * 1024

    fun read(bytes: ByteArray, onRow: (List<String>) -> Unit) {
        // 작은 파일에도 64비트 크기 필드를 쓰는 내보내기가 있다. 스트림에서 크기를
        // 추측하지 않고 중앙 디렉터리를 참조하며 앱 임시 파일은 열자마자 삭제한다.
        val file = File.createTempFile("import-", ".xlsx")
        try {
            file.writeBytes(bytes)
            ZipFile(file, ZipFile.OPEN_READ or ZipFile.OPEN_DELETE).use { zip ->
                readWorkbook(zip, onRow)
            }
        } finally {
            file.delete()
        }
    }

    private fun readWorkbook(zip: ZipFile, onRow: (List<String>) -> Unit) {
        if (zip.size() > 4096) throw ImportSizeException()
        var budget = MAX_BYTES
        for (entry in zip.entries()) {
            if (entry.size !in 0..budget) throw ImportSizeException()
            budget -= entry.size
        }

        fun readXml(path: String, required: Boolean = false, onStart: XmlPullParser.() -> Unit) {
            val entry = zip.getEntry(path)
            if (entry == null) {
                require(!required)
                return
            }
            CheckedInputStream(zip.getInputStream(entry), CRC32()).use { stream ->
                val input = LimitedInput(stream, entry.size)
                parse(input, onStart)
                require(input.read() == -1 && input.remaining == 0L && stream.checksum.value == entry.crc)
            }
        }

        var firstId: String? = null
        readXml("xl/workbook.xml") {
            if (name == "sheet" && firstId == null) firstId = attribute("id")
        }
        var target: String? = null
        readXml("xl/_rels/workbook.xml.rels") {
            if (name == "Relationship" && firstId != null && attribute("Id") == firstId &&
                attribute("TargetMode") != "External") {
                target = attribute("Target")
            }
        }
        val strings = mutableListOf<String>()
        readXml("xl/sharedStrings.xml") {
            if (name == "si") {
                if (strings.size >= 500_000) throw ImportSizeException()
                strings += readString()
            }
        }
        val path = target?.let { if (it.startsWith('/')) it.drop(1) else "xl/" + it.removePrefix("./") }
            ?: "xl/worksheets/sheet1.xml"
        readXml(path, required = true) {
            if (name == "row") onRow(readRow(strings))
        }
    }

    internal class LimitedInput(input: InputStream, size: Long) : FilterInputStream(input) {
        var remaining = size
            private set

        // 스트림의 소유자는 XML 파서가 아니라 각 엔트리의 use 블록이다.
        override fun close() = Unit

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
        try {
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        } catch (e: XmlPullParserException) {
            if (parser.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL)) throw e
        }
        parser.setInput(input, null)
        while (parser.nextToken() != END_DOCUMENT) {
            require(parser.eventType != XmlPullParser.DOCDECL)
            if (parser.eventType == START_TAG) parser.onStart()
        }
    }

    private fun XmlPullParser.attribute(key: String): String? =
        (0 until attributeCount).firstOrNull { getAttributeName(it).substringAfter(':') == key }?.let { getAttributeValue(it) }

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

    // 인라인 문자열과 공유 문자열 모두 여러 서식 조각을 포함할 수 있다.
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
