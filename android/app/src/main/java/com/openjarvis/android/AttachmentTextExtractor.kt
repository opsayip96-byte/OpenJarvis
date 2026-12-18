package com.openjarvis.android

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.TreeMap
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** Bounded, offline text extraction for imported Office Open XML documents. */
object AttachmentTextExtractor {
    private const val MAX_ARCHIVE_BYTES = 5 * 1024 * 1024
    private const val MAX_DOCUMENT_XML_BYTES = 2 * 1024 * 1024
    private const val MAX_OUTPUT_CHARS = 120_000
    private const val WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val SHEET_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"

    fun extractDocx(bytes: ByteArray): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_ARCHIVE_BYTES) { "DOCX must be between 1 byte and 5 MB." }
        val entries = readSelectedZipEntries(bytes, setOf("word/document.xml"), "DOCX")
        val xml = entries["word/document.xml"] ?: throw IllegalArgumentException("This DOCX has no Word document content.")
        val parserFactory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = parserFactory.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(ByteArrayInputStream(xml), "UTF-8")
        }
        val result = StringBuilder()
        var inParagraph = false
        var paragraphCount = 0
        while (true) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    if (parser.namespace == WORD_NS && parser.name == "p") {
                        if (paragraphCount++ > 0) result.append('\n')
                        inParagraph = true
                    } else if (inParagraph && parser.namespace == WORD_NS) {
                        when (parser.name) {
                            "t" -> result.append(parser.nextText())
                            "tab" -> result.append('\t')
                            "br" -> result.append('\n')
                        }
                    }
                    require(result.length <= MAX_OUTPUT_CHARS) { "Extracted text exceeds the 120,000 character limit." }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.namespace == WORD_NS && parser.name == "p") inParagraph = false
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return result.toString().trim()
    }

    /** Extracts cached cell values from the first conventional XLSX worksheet; formulas are not recalculated. */
    fun extractXlsx(bytes: ByteArray): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_ARCHIVE_BYTES) { "XLSX must be between 1 byte and 5 MB." }
        val files = readSelectedZipEntries(bytes, setOf("xl/sharedStrings.xml", "xl/worksheets/sheet1.xml"), "XLSX")
        val sheet = files["xl/worksheets/sheet1.xml"] ?: throw IllegalArgumentException("This XLSX has no first worksheet.")
        val sharedStrings = files["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()
        return parseWorksheet(sheet, sharedStrings)
    }

    private fun readSelectedZipEntries(bytes: ByteArray, selected: Set<String>, format: String): Map<String, ByteArray> {
        val found = mutableMapOf<String, ByteArray>()
        var expanded = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val capture = !entry.isDirectory && entry.name in selected
                val output = if (capture) ByteArrayOutputStream() else null
                val buffer = ByteArray(8192)
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    expanded += count
                    require(expanded <= MAX_DOCUMENT_XML_BYTES) { "$format expanded content exceeds the 2 MB extraction limit." }
                    output?.write(buffer, 0, count)
                }
                if (output != null) found[entry.name] = output.toByteArray()
            }
        }
        return found
    }

    private fun newParser(xml: ByteArray): XmlPullParser = XmlPullParserFactory.newInstance()
        .apply { isNamespaceAware = true }.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(ByteArrayInputStream(xml), "UTF-8")
        }

    private fun parseSharedStrings(xml: ByteArray): List<String> {
        val values = mutableListOf<String>()
        val parser = newParser(xml)
        var inString = false
        var current = StringBuilder()
        while (true) when (parser.next()) {
            XmlPullParser.START_TAG -> if (parser.namespace == SHEET_NS && parser.name == "si") {
                inString = true; current = StringBuilder()
            } else if (inString && parser.namespace == SHEET_NS && parser.name == "t") current.append(parser.nextText())
            XmlPullParser.END_TAG -> if (parser.namespace == SHEET_NS && parser.name == "si") {
                values += current.toString(); inString = false
            }
            XmlPullParser.END_DOCUMENT -> break
        }
        return values
    }

    private fun parseWorksheet(xml: ByteArray, shared: List<String>): String {
        val parser = newParser(xml)
        val result = StringBuilder()
        val row = TreeMap<Int, String>()
        var cellColumn = -1
        var cellType = ""
        var cellValue = StringBuilder()
        var rowCount = 0
        while (true) when (parser.next()) {
            XmlPullParser.START_TAG -> when {
                parser.namespace == SHEET_NS && parser.name == "c" -> {
                    cellColumn = columnIndex(parser.getAttributeValue(null, "r"))
                    cellType = parser.getAttributeValue(null, "t").orEmpty()
                    cellValue = StringBuilder()
                }
                cellColumn >= 0 && parser.namespace == SHEET_NS && (parser.name == "v" || (cellType == "inlineStr" && parser.name == "t")) ->
                    cellValue.append(parser.nextText())
            }
            XmlPullParser.END_TAG -> when {
                parser.namespace == SHEET_NS && parser.name == "c" && cellColumn >= 0 -> {
                    val raw = cellValue.toString()
                    val value = when (cellType) {
                        "s" -> shared.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
                        "b" -> if (raw == "1") "TRUE" else "FALSE"
                        else -> raw
                    }
                    row[cellColumn] = value
                    cellColumn = -1
                }
                parser.namespace == SHEET_NS && parser.name == "row" -> {
                    if (rowCount++ > 0) result.append('\n')
                    val last = row.lastKeyOrNull() ?: -1
                    for (column in 0..last) {
                        if (column > 0) result.append('\t')
                        result.append(row[column].orEmpty())
                    }
                    row.clear()
                    require(result.length <= MAX_OUTPUT_CHARS) { "Extracted text exceeds the 120,000 character limit." }
                }
            }
            XmlPullParser.END_DOCUMENT -> break
        }
        return result.toString().trimEnd('\n')
    }

    private fun columnIndex(reference: String?): Int {
        val letters = reference.orEmpty().takeWhile(Char::isLetter).uppercase()
        if (letters.isEmpty()) return -1
        return letters.fold(0) { acc, char -> acc * 26 + (char - 'A' + 1) } - 1
    }

    private fun <K, V> TreeMap<K, V>.lastKeyOrNull(): K? = if (isEmpty()) null else lastKey()
}
