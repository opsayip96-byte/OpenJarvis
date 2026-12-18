package com.openjarvis.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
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

    @Test fun extractsSharedAndInlineXlsxCellValuesAsRows() {
        val shared = """<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>Name</t></si><si><t>JARVIS</t></si></sst>"""
        val sheet = """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="inlineStr"><is><t>Count</t></is></c></row>
            <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>2</v></c></row>
        </sheetData></worksheet>"""
        val xlsx = zipFiles(mapOf("xl/sharedStrings.xml" to shared, "xl/worksheets/sheet1.xml" to sheet))
        assertEquals("Name\tCount\nJARVIS\t2", AttachmentTextExtractor.extractXlsx(xlsx))
    }

    @Test fun rejectsZipExpansionAboveLimit() {
        val bomb = zip("word/document.xml", "x".repeat(2 * 1024 * 1024 + 1))
        assertThrows(IllegalArgumentException::class.java) { AttachmentTextExtractor.extractDocx(bomb) }
    }

    @Test fun extractsPdfTextOfflineAndRejectsInvalidFiles() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        PDFBoxResourceLoader.init(context)
        val pdf = ByteArrayOutputStream().use { output ->
            PDDocument().use { document ->
                val page = PDPage()
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.newLineAtOffset(40f, 700f)
                    stream.showText("JARVIS PDF extraction")
                    stream.endText()
                }
                document.save(output)
            }
            output.toByteArray()
        }
        assertEquals("JARVIS PDF extraction", PdfTextExtractor.extract(context, pdf).trim())
        assertThrows(Exception::class.java) { PdfTextExtractor.extract(context, "not a PDF".toByteArray()) }
    }

    @Test fun enforcesPdfPageAndExtractedTextLimits() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        PDFBoxResourceLoader.init(context)
        val manyPages = ByteArrayOutputStream().use { output ->
            PDDocument().use { document -> repeat(201) { document.addPage(PDPage()) }; document.save(output) }
            output.toByteArray()
        }
        assertThrows(IllegalArgumentException::class.java) { PdfTextExtractor.extract(context, manyPages) }

        val largeTextPdf = ByteArrayOutputStream().use { output ->
            PDDocument().use { document ->
                val page = PDPage(); document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.beginText(); stream.setFont(PDType1Font.HELVETICA, 8f); stream.newLineAtOffset(10f, 10f)
                    stream.showText("A".repeat(120_001)); stream.endText()
                }
                document.save(output)
            }
            output.toByteArray()
        }
        assertThrows(Exception::class.java) { PdfTextExtractor.extract(context, largeTextPdf) }
    }

    private fun docx(xml: String) = zip("word/document.xml", xml)
    private fun zipFiles(files: Map<String, String>): ByteArray = ByteArrayOutputStream().use { bytes ->
        ZipOutputStream(bytes).use { zip -> files.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
        } }
        bytes.toByteArray()
    }
    private fun zip(name: String, content: String): ByteArray = ByteArrayOutputStream().use { bytes ->
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        bytes.toByteArray()
    }
}
