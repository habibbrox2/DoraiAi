package com.dorai.ai.documents

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun unit(index: Int): List<Float> = List(384) { if (it == index) 1f else 0f }

class DocumentRetrieverTest {

    private fun doc(id: String, name: String = "$id.txt") = DocumentRecord(
        id = id,
        displayName = name,
        mimeType = "text/plain",
        sizeBytes = 10,
        sha256 = "a".repeat(64),
        status = DocumentStatus.READY,
        createdAt = 1_000L,
        updatedAt = 1_000L,
        lastAccessedAt = 1_000L,
    )

    private fun chunk(documentId: String, index: Int, text: String, embedding: List<Float>) = DocumentChunk(
        id = "$documentId#$index",
        documentId = documentId,
        chunkIndex = index,
        text = text,
        charStart = 0,
        charEnd = text.length,
        embedding = embedding,
    )

    private suspend fun seededStore() = InMemoryDocumentStore().also { store ->
        store.insertDocument(doc("a", "alpha.txt"))
        store.insertDocument(doc("b", "beta.txt"))
        store.replaceChunks("a", listOf(chunk("a", 0, "alpha content", unit(0))))
        store.replaceChunks("b", listOf(chunk("b", 0, "beta content", unit(1))))
    }

    @Test
    fun `retrieves the most similar chunk with its source citation`() = runTest {
        val store = seededStore()
        val retriever = DocumentRetriever(store, DocumentEmbedder { Result.success(unit(0)) }, minSimilarity = 0.5f)

        val results = retriever.retrieve("find alpha").getOrThrow()

        assertEquals(1, results.size)
        val hit = results.single()
        assertEquals("a#0", hit.chunk.id)
        assertEquals("alpha.txt", hit.documentName)
        assertEquals(1f, hit.similarity, 0.0001f)
        val citation = hit.toCitation()
        assertEquals("alpha.txt", citation.documentName)
        assertEquals("a", citation.documentId)
        assertEquals(0, citation.chunkIndex)
        assertEquals(0, citation.charStart)
    }

    @Test
    fun `filters by document id and respects top k`() = runTest {
        val store = seededStore()
        val retriever = DocumentRetriever(store, DocumentEmbedder { Result.success(unit(0)) }, minSimilarity = 0f)

        val filtered = retriever.retrieve("query", documentIds = listOf("b")).getOrThrow()
        assertEquals(listOf("b#0"), filtered.map { it.chunk.id })

        val limited = retriever.retrieve("query", topK = 1).getOrThrow()
        assertEquals(1, limited.size)
        assertEquals("a#0", limited.single().chunk.id)
    }

    @Test
    fun `rejects an invalid query embedding dimension`() = runTest {
        val store = seededStore()
        val retriever = DocumentRetriever(store, DocumentEmbedder { Result.success(List(3) { 0.1f }) })

        val result = retriever.retrieve("query")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("384"))
    }

    @Test
    fun `skips non-ready documents, null embeddings and corrupt dimension chunks`() = runTest {
        val store = InMemoryDocumentStore()
        store.insertDocument(doc("ready"))
        store.insertDocument(doc("failed").copy(status = DocumentStatus.FAILED))
        store.replaceChunks(
            "ready",
            listOf(
                chunk("ready", 0, "valid", unit(0)),
                chunk("ready", 1, "null embedding", unit(0)).copy(embedding = null),
                chunk("ready", 2, "corrupt", unit(0)).copy(embedding = List(3) { 0.5f }),
            ),
        )
        store.replaceChunks("failed", listOf(chunk("failed", 0, "failed doc", unit(0))))
        val retriever = DocumentRetriever(store, DocumentEmbedder { Result.success(unit(0)) }, minSimilarity = 0f)

        val results = retriever.retrieve("query").getOrThrow()

        assertEquals(listOf("ready#0"), results.map { it.chunk.id })
    }

    @Test
    fun `successful retrieval refreshes last accessed timestamp`() = runTest {
        val store = seededStore()
        val retriever = DocumentRetriever(
            store = store,
            embedder = DocumentEmbedder { Result.success(unit(0)) },
            minSimilarity = 0.5f,
            clock = { 9_000L },
        )

        retriever.retrieve("alpha").getOrThrow()

        assertEquals(9_000L, store.getDocument("a")?.lastAccessedAt)
        assertEquals(1_000L, store.getDocument("b")?.lastAccessedAt)
    }
}
