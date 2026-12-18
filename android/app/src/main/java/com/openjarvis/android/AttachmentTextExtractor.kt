package com.openjarvis.android

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** Bounded, offline text extraction for imported Office Open XML documents. */
object AttachmentTextExtractor {
    private const val MAX_ARCHIVE_BYTES = 5 * 1024 * 1024
    private const val MAX_DOCUMENT_XML_BYTES = 2 * 1024 * 1024
    private const val MAX_OUTPUT_CHARS = 120_000
    private const val WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    fun extractDocx(bytes: ByteArray): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_ARCHIVE_BYTES) { "DOCX must be between 1 byte and 5 MB." }
        var documentXml: ByteArray? = null
        var totalExpanded = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name == "word/document.xml") {
                    val output = ByteArray(MAX_DOCUMENT_XML_BYTES)
                    var length = 0
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        length += count
                        totalExpanded += count
                        require(length <= MAX_DOCUMENT_XML_BYTES && totalExpanded <= MAX_DOCUMENT_XML_BYTES) {
                            "DOCX document XML exceeds the 2 MB extraction limit."
                        }
                        buffer.copyInto(output, length - count, 0, count)
                    }
                    documentXml = output.copyOf(length)
                    break
                }
            }
        }
        val xml = documentXml ?: throw IllegalArgumentException("This DOCX has no Word document content.")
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
}
