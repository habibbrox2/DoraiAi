package com.dorai.ai.documents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DocumentChunkerTest {

    @Test
    fun `short text produces a single chunk covering the whole document`() {
        val text = "Hello document intelligence."

        val chunks = DocumentChunker.chunk(text, documentId = "doc-1", config = ChunkerConfig(maxChars = 200, overlapChars = 20))

        assertEquals(1, chunks.size)
        val chunk = chunks.single()
        assertEquals("doc-1", chunk.documentId)
        assertEquals(0, chunk.chunkIndex)
        assertEquals(0, chunk.charStart)
        assertEquals(text.length, chunk.charEnd)
        assertEquals(text, chunk.text)
        assertEquals(null, chunk.embedding)
    }

    @Test
    fun `long text produces bounded overlapping chunks covering the document`() {
        val text = (1..400).joinToString(" ") { "word$it" }

        val chunks = DocumentChunker.chunk(text, documentId = "doc-2", config = ChunkerConfig(maxChars = 200, overlapChars = 30))

        assertTrue(chunks.size > 1)
        chunks.forEach { chunk ->
            assertTrue(chunk.text.length <= 200, "chunk too long: ${chunk.text.length}")
            assertEquals("doc-2", chunk.documentId)
            assertTrue(chunk.chunkIndex >= 0)
            assertEquals(chunk.charStart, chunk.charEnd!! - chunk.text.length)
        }
        assertEquals((0 until chunks.size).toList(), chunks.map { it.chunkIndex })
        assertEquals(0, chunks.first().charStart)
        assertEquals(text.length, chunks.last().charEnd)
        for (index in 1 until chunks.size) {
            val previous = chunks[index - 1]
            val current = chunks[index]
            assertTrue(current.charStart!! <= previous.charEnd!!, "chunks must overlap or touch")
            assertTrue(current.charStart!! > previous.charStart!!, "chunk starts must advance")
        }
    }

    @Test
    fun `chunk boundaries never split surrogate pairs`() {
        val text = "\uD83D\uDE00".repeat(120)

        val chunks = DocumentChunker.chunk(text, documentId = "emoji", config = ChunkerConfig(maxChars = 11, overlapChars = 2))

        assertTrue(chunks.size > 1)
        chunks.forEach { chunk ->
            assertTrue(chunk.text.isNotEmpty())
            assertTrue(!chunk.text.last().isHighSurrogate(), "chunk must not end with a high surrogate")
            assertTrue(!chunk.text.first().isLowSurrogate(), "chunk must not start with a low surrogate")
        }
    }

    @Test
    fun `chunk boundaries never split bengali combining marks`() {
        val text = "কি".repeat(200)

        val chunks = DocumentChunker.chunk(text, documentId = "bn", config = ChunkerConfig(maxChars = 13, overlapChars = 2))

        assertTrue(chunks.size > 1)
        chunks.forEach { chunk ->
            assertTrue(chunk.text.isNotEmpty())
            assertTrue(!chunk.text.startsWith("\u09BF"), "chunk must not start with a Bengali vowel sign")
        }
    }

    @Test
    fun `blank text produces no chunks`() {
        assertTrue(DocumentChunker.chunk("   \n\t ", documentId = "blank").isEmpty())
    }

    @Test
    fun `chunk boundaries respect complex grapheme clusters`() {
        val clusters = listOf(
            "\uD83C\uDDE7\uD83C\uDDE9", // 🇧🇩 flag (regional indicators)
            "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", // 👨‍👩‍👧 ZWJ family
            "\uD83D\uDC4D\uD83C\uDFFD", // 👍🏽 skin tone modifier
            "1\uFE0F\u20E3", // 1️⃣ keycap
            "\u0995\u09CD\u09A4", // ক্ত Bengali conjunct with virama
        )
        clusters.forEach { cluster ->
            val text = cluster.repeat(40)
            val chunks = DocumentChunker.chunk(
                text = text,
                documentId = "cluster",
                config = ChunkerConfig(maxChars = (cluster.length - 1).coerceAtLeast(1), overlapChars = 0),
            )
            assertTrue(chunks.isNotEmpty())
            chunks.forEach { chunk ->
                assertEquals(0, chunk.text.length % cluster.length, "split inside cluster: ${chunk.text}")
                assertEquals(cluster.repeat(chunk.text.length / cluster.length), chunk.text)
            }
        }
    }

    @Test
    fun `maxChars smaller than one grapheme cluster still makes progress`() {
        val text = "\uD83D\uDC4D\uD83D\uDC4D\uD83D\uDC4D"

        val chunks = DocumentChunker.chunk(text, documentId = "small", config = ChunkerConfig(maxChars = 1, overlapChars = 0))

        assertEquals(3, chunks.size)
        assertTrue(chunks.all { it.text == "\uD83D\uDC4D" })
    }
}
