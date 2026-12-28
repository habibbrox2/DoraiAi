package com.dorai.ai.documents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmbeddingContractTest {

    @Test
    fun `accepts a finite 384 dimensional vector`() {
        val vector = List(EmbeddingContract.DIMENSIONS) { 0.01f }

        assertTrue(EmbeddingContract.isValid(vector))
    }

    @Test
    fun `rejects wrong dimensions and non-finite values`() {
        assertFalse(EmbeddingContract.isValid(List(383) { 0.01f }))
        assertFalse(EmbeddingContract.isValid(List(385) { 0.01f }))
        assertFalse(EmbeddingContract.isValid(List(384) { if (it == 0) Float.NaN else 0.01f }))
        assertFalse(EmbeddingContract.isValid(List(384) { if (it == 0) Float.POSITIVE_INFINITY else 0.01f }))
    }

    @Test
    fun `requireValid throws a message mentioning the expected dimension`() {
        val error = assertFailsWith<IllegalArgumentException> {
            EmbeddingContract.requireValid(List(3) { 0.1f })
        }

        assertTrue(error.message!!.contains("384"))
        assertTrue(error.message!!.contains("3"))
    }

    @Test
    fun `cosine similarity is one for identical vectors and zero for orthogonal vectors`() {
        val a = List(384) { if (it == 0) 1f else 0f }
        val b = List(384) { if (it == 1) 1f else 0f }

        assertEquals(1f, EmbeddingContract.cosineSimilarity(a, a), 0.0001f)
        assertEquals(0f, EmbeddingContract.cosineSimilarity(a, b), 0.0001f)
    }

    @Test
    fun `cosine similarity handles zero magnitude safely`() {
        val zero = List(384) { 0f }

        assertEquals(0f, EmbeddingContract.cosineSimilarity(zero, zero), 0.0001f)
    }
}
