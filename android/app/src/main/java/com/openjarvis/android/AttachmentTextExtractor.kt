package com.openjarvis.android

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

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
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isXIncludeAware = false
            setExpandEntityReferences(false)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        val paragraphs = document.getElementsByTagNameNS(WORD_NS, "p")
        val result = StringBuilder()
        for (index in 0 until paragraphs.length) {
            val paragraph = paragraphs.item(index) as? Element ?: continue
            val textNodes = paragraph.getElementsByTagNameNS(WORD_NS, "t")
            for (textIndex in 0 until textNodes.length) {
                result.append(textNodes.item(textIndex).textContent)
                require(result.length <= MAX_OUTPUT_CHARS) { "Extracted text exceeds the 120,000 character limit." }
            }
            if (paragraph.nextSibling != null) result.append('\n')
        }
        return result.toString().trim()
    }
}
