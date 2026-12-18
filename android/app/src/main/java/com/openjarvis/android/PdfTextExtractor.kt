package com.openjarvis.android

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.IOException
import java.io.Writer

/** Offline PDF text extraction with bounded document input, page count and output. */
object PdfTextExtractor {
    private const val MAX_INPUT_BYTES = 5 * 1024 * 1024
    private const val MAX_PAGES = 200
    private const val MAX_OUTPUT_CHARS = 120_000

    fun extract(context: Context, bytes: ByteArray): String {
        require(bytes.isNotEmpty() && bytes.size <= MAX_INPUT_BYTES) { "PDF must be between 1 byte and 5 MB." }
        PDFBoxResourceLoader.init(context.applicationContext)
        PDDocument.load(bytes, "", null, null, MemoryUsageSetting.setupTempFileOnly()).use { document ->
            require(document.numberOfPages <= MAX_PAGES) { "PDF contains more than 200 pages; split it before analysis." }
            val writer = BoundedWriter(MAX_OUTPUT_CHARS)
            PDFTextStripper().apply {
                startPage = 1
                endPage = document.numberOfPages
            }.writeText(document, writer)
            return writer.toString().trim()
        }
    }

    private class BoundedWriter(private val limit: Int) : Writer() {
        private val content = StringBuilder()
        override fun write(chars: CharArray, offset: Int, length: Int) {
            if (content.length + length > limit) throw IOException("Extracted PDF text exceeds the 120,000 character limit.")
            content.append(chars, offset, length)
        }
        override fun flush() = Unit
        override fun close() = Unit
        override fun toString(): String = content.toString()
    }
}
