package com.dorai.ai.documents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DocumentValidatorTest {

    @Test
    fun `accepts utf8 text document and sanitizes the filename`() {
        val result = DocumentValidator.validate(
            bytes = "héllo বাংলা".encodeToByteArray(),
            fileName = "..\\dir/notes.md",
            declaredMimeType = "text/markdown",
        )

        val valid = assertIs<DocumentValidation.Valid>(result)
        assertEquals(DocumentFormat.TEXT, valid.format)
        assertEquals("notes.md", valid.sanitizedFileName)
        assertEquals("text/markdown", valid.mimeType)
    }

    @Test
    fun `rejects an empty document`() {
        val result = DocumentValidator.validate(ByteArray(0), "empty.txt", "text/plain")

        val invalid = assertIs<DocumentValidation.Invalid>(result)
        assertTrue(invalid.reason.contains("empty", ignoreCase = true))
    }

    @Test
    fun `rejects unsupported binary formats with a clear reason`() {
        val pdf = "%PDF-1.7\n".encodeToByteArray()
        val result = DocumentValidator.validate(pdf, "report.pdf", "application/pdf")

        val invalid = assertIs<DocumentValidation.Invalid>(result)
        assertTrue(invalid.reason.contains("PDF", ignoreCase = true))
    }

    @Test
    fun `rejects text files containing NUL bytes`() {
        val bytes = byteArrayOf('a'.code.toByte(), 0, 'b'.code.toByte())
        val result = DocumentValidator.validate(bytes, "spoof.txt", "text/plain")

        assertIs<DocumentValidation.Invalid>(result)
    }

    @Test
    fun `rejects documents larger than the configured limit`() {
        val bytes = ByteArray((DocumentValidator.MAX_DOCUMENT_BYTES + 1).toInt()) { 'a'.code.toByte() }
        val result = DocumentValidator.validate(bytes, "huge.txt", "text/plain")

        val invalid = assertIs<DocumentValidation.Invalid>(result)
        assertTrue(invalid.reason.contains("large", ignoreCase = true))
    }

    @Test
    fun `rejects a binary declared mime for a text extension`() {
        val result = DocumentValidator.validate("hello".encodeToByteArray(), "notes.txt", "application/pdf")

        assertIs<DocumentValidation.Invalid>(result)
    }

    @Test
    fun `rejects unknown extensions`() {
        val result = DocumentValidator.validate("hello".encodeToByteArray(), "report.xyz", null)

        val invalid = assertIs<DocumentValidation.Invalid>(result)
        assertTrue(invalid.reason.contains("support", ignoreCase = true))
    }

    @Test
    fun `rejects known unsupported office extensions`() {
        val result = DocumentValidator.validate("hello".encodeToByteArray(), "report.docx", null)

        val invalid = assertIs<DocumentValidation.Invalid>(result)
        assertTrue(invalid.reason.contains("DOCX", ignoreCase = true))
    }

    @Test
    fun `stores the extension-derived mime instead of an arbitrary declared text mime`() {
        val result = DocumentValidator.validate("hello".encodeToByteArray(), "notes.txt", "text/html")

        val valid = assertIs<DocumentValidation.Valid>(result)
        assertEquals("text/plain", valid.mimeType)
    }

    @Test
    fun `long filenames keep their extension when truncated`() {
        val longName = "a".repeat(300) + ".txt"

        val result = DocumentValidator.validate("hello".encodeToByteArray(), longName, "text/plain")

        val valid = assertIs<DocumentValidation.Valid>(result)
        assertTrue(valid.sanitizedFileName.endsWith(".txt"))
        assertTrue(valid.sanitizedFileName.length <= 200)
    }

    @Test
    fun `handles a 1 MB document limit`() {
        val bytes = ByteArray((DocumentValidator.MAX_DOCUMENT_BYTES).toInt()) { 'a'.code.toByte() }
        val result = DocumentValidator.validate(bytes, "max.txt", "text/plain")

        assertIs<DocumentValidation.Valid>(result)
    }

    @Test
    fun `sanitizes control characters and falls back for blank filenames`() {
        val result = DocumentValidator.validate("hello".encodeToByteArray(), "bad\u0001name.txt", null)

        val valid = assertIs<DocumentValidation.Valid>(result)
        assertEquals("badname.txt", valid.sanitizedFileName)
    }

    @Test
    fun `rejects invalid utf8 text`() {
        val result = DocumentValidator.validate(byteArrayOf(0xFF.toByte(), 0xFE.toByte()), "bad.txt", "text/plain")

        val invalid = assertIs<DocumentValidation.Invalid>(result)
        assertTrue(invalid.reason.contains("UTF-8", ignoreCase = true))
    }
}
