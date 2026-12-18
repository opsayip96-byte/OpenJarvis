package com.openjarvis.android.intelligence

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ModelVaultTest {
    @Test fun onlyRecognizedGgufHeaderIsAcceptedAsSanityCheck() {
        val validHeader = File.createTempFile("jarvis-valid-", ".gguf")
        val wrongHeader = File.createTempFile("jarvis-invalid-", ".gguf")
        val shortHeader = File.createTempFile("jarvis-short-", ".gguf")
        try {
            validHeader.writeBytes(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(), 3, 0, 0, 0))
            wrongHeader.writeBytes(byteArrayOf('N'.code.toByte(), 'O'.code.toByte(), 'P'.code.toByte(), 'E'.code.toByte(), 3, 0, 0, 0))
            shortHeader.writeBytes(byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte()))

            assertTrue(hasGgufHeader(validHeader))
            assertFalse(hasGgufHeader(wrongHeader))
            assertFalse(hasGgufHeader(shortHeader))
            assertFalse(hasGgufHeader(File(validHeader.parentFile, "does-not-exist.gguf")))
        } finally {
            validHeader.delete()
            wrongHeader.delete()
            shortHeader.delete()
        }
    }
}
