package com.dorai.ai.documents

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CloudflareDocumentEmbedderTest {

    @Test
    fun `fails with a clear message when credentials are missing`() = runTest {
        val embedder = CloudflareDocumentEmbedder(
            accountIdProvider = { "" },
            apiTokenProvider = { "" },
            embed = { _, _, _ -> error("should not be called") },
        )

        val result = embedder.embed("hello")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("not configured", ignoreCase = true))
    }

    @Test
    fun `trims credentials and validates the 384 dimensional contract`() = runTest {
        var usedAccount = ""
        var usedToken = ""
        val vector = List(384) { 0.01f }
        val embedder = CloudflareDocumentEmbedder(
            accountIdProvider = { "  account  " },
            apiTokenProvider = { "  token  " },
            embed = { text, accountId, apiToken ->
                assertEquals("hello", text)
                usedAccount = accountId
                usedToken = apiToken
                Result.success(vector)
            },
        )

        val result = embedder.embed("hello")

        assertEquals(vector, result.getOrThrow())
        assertEquals("account", usedAccount)
        assertEquals("token", usedToken)
    }

    @Test
    fun `rejects an embedding with the wrong dimension`() = runTest {
        val embedder = CloudflareDocumentEmbedder(
            accountIdProvider = { "account" },
            apiTokenProvider = { "token" },
            embed = { _, _, _ -> Result.success(List(3) { 0.1f }) },
        )

        val result = embedder.embed("hello")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("384"))
    }
}
