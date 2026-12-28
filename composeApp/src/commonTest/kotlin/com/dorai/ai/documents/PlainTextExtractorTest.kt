package com.dorai.ai.documents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlainTextExtractorTest {

    @Test
    fun `extracts utf8 text strips a leading bom and normalizes newlines`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val bytes = bom + "hello\r\nworld\rnext".encodeToByteArray()

        val result = PlainTextExtractor.extract(bytes).getOrThrow()

        assertEquals("hello\nworld\nnext", result.text)
    }

    @Test
    fun `detects bengali document language`() {
        val result = PlainTextExtractor.extract("এটি একটি বাংলা নথি।".encodeToByteArray()).getOrThrow()

        assertEquals("bn", result.language)
    }

    @Test
    fun `detects english document language`() {
        val result = PlainTextExtractor.extract("This is an English document.".encodeToByteArray()).getOrThrow()

        assertEquals("en", result.language)
    }

    @Test
    fun `fails cleanly on invalid utf8 bytes`() {
        val result = PlainTextExtractor.extract(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() != null)
        assertFalse(result.isSuccess)
    }
}
