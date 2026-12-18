package com.openjarvis.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AttachmentTextExtractorTest {
    @Test fun extractsTextInParagraphOrderFromDocx() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
              <w:p><w:r><w:t>JARVIS</w:t></w:r><w:r><w:t xml:space="preserve"> Android</w:t></w:r></w:p>
              <w:p><w:r><w:t>Second paragraph</w:t></w:r></w:p>
            </w:body></w:document>""".trimIndent()
        assertEquals("JARVIS Android\nSecond paragraph", AttachmentTextExtractor.extractDocx(docx(xml)))
    }

    @Test fun rejectsMissingContentMalformedXmlAndDoesNotExpandExternalXmlEntities() {
        assertThrows(IllegalArgumentException::class.java) { AttachmentTextExtractor.extractDocx(zip("other.xml", "<x/>")) }
        assertThrows(Exception::class.java) { AttachmentTextExtractor.extractDocx(docx("not xml")) }
        val doctype = """<!DOCTYPE x [<!ENTITY leak SYSTEM "file:///etc/passwd">]><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:t>&leak;</w:t></w:p></w:body></w:document>"""
        val parsed = runCatching { AttachmentTextExtractor.extractDocx(docx(doctype)) }.getOrDefault("")
        org.junit.Assert.assertFalse(parsed.contains("root:"))
    }

    @Test fun rejectsOversizedCompressedArchiveBeforeParsing() {
        assertThrows(IllegalArgumentException::class.java) { AttachmentTextExtractor.extractDocx(ByteArray(5 * 1024 * 1024 + 1)) }
    }

    private fun docx(xml: String) = zip("word/document.xml", xml)
    private fun zip(name: String, content: String): ByteArray = ByteArrayOutputStream().use { bytes ->
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        bytes.toByteArray()
    }
}
