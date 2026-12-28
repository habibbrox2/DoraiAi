package com.dorai.ai.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CloudflareEmbeddingDimensionsTest {

    @Test
    fun `accepts 384 dimensional embeddings`() {
        val vectors = listOf(List(384) { 0.01f })

        assertEquals(vectors, validateEmbeddingDimensions(vectors))
    }

    @Test
    fun `rejects an embedding whose dimension is not 384`() {
        val error = assertFailsWith<IllegalArgumentException> {
            validateEmbeddingDimensions(listOf(List(3) { 0.1f }))
        }

        assertTrue(error.message!!.contains("384"))
    }

    @Test
    fun `rejects non-finite embedding values`() {
        val vectors = listOf(List(384) { if (it == 5) Float.NaN else 0.1f })

        assertFailsWith<IllegalArgumentException> { validateEmbeddingDimensions(vectors) }
    }
}
