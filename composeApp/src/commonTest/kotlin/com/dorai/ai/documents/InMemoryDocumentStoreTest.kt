package com.dorai.ai.documents

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InMemoryDocumentStoreTest {

    private fun record(id: String, lastAccessedAt: Long = 1_000L) = DocumentRecord(
        id = id,
        displayName = "$id.txt",
        mimeType = "text/plain",
        sizeBytes = 5,
        sha256 = "a".repeat(64),
        status = DocumentStatus.READY,
        createdAt = 1_000L,
        updatedAt = 1_000L,
        lastAccessedAt = lastAccessedAt,
    )

    private fun chunk(documentId: String, index: Int) = DocumentChunk(
        id = "$documentId#$index",
        documentId = documentId,
        chunkIndex = index,
        text = "chunk $index",
        charStart = 0,
        charEnd = 7,
        embedding = List(384) { 0.01f },
    )

    @Test
    fun `inserts lists updates and replaces chunks`() = runTest {
        val store = InMemoryDocumentStore()
        store.insertDocument(record("b"))
        store.insertDocument(record("a"))
        store.replaceChunks("a", listOf(chunk("a", 0), chunk("a", 1)))

        assertEquals(listOf("a", "b"), store.listDocuments().map { it.id })
        assertEquals(listOf("a#0", "a#1"), store.getChunks("a").map { it.id })

        store.replaceChunks("a", listOf(chunk("a", 2)))
        assertEquals(listOf("a#2"), store.getChunks("a").map { it.id })

        store.updateLastAccessed("a", 9_999L)
        assertEquals(9_999L, store.getDocument("a")?.lastAccessedAt)

        store.updateDocument(record("a").copy(status = DocumentStatus.FAILED, error = "boom"))
        assertEquals(DocumentStatus.FAILED, store.getDocument("a")?.status)
        assertEquals("boom", store.getDocument("a")?.error)
    }

    @Test
    fun `delete removes the document and its chunks`() = runTest {
        val store = InMemoryDocumentStore()
        store.insertDocument(record("a"))
        store.replaceChunks("a", listOf(chunk("a", 0)))

        store.deleteDocument("a")

        assertNull(store.getDocument("a"))
        assertTrue(store.getChunks("a").isEmpty())
    }

    @Test
    fun `deleteExpiredBefore removes only expired documents`() = runTest {
        val store = InMemoryDocumentStore()
        store.insertDocument(record("old", lastAccessedAt = 100L))
        store.insertDocument(record("fresh", lastAccessedAt = 500L))
        store.replaceChunks("old", listOf(chunk("old", 0)))
        store.replaceChunks("fresh", listOf(chunk("fresh", 0)))

        val deleted = store.deleteExpiredBefore(300L)

        assertEquals(listOf("old"), deleted)
        assertNull(store.getDocument("old"))
        assertTrue(store.getChunks("old").isEmpty())
        assertEquals("fresh", store.getDocument("fresh")?.id)
        assertTrue(store.getChunks("fresh").isNotEmpty())
    }

    @Test
    fun `getChunksForDocuments can filter by document ids`() = runTest {
        val store = InMemoryDocumentStore()
        store.replaceChunks("a", listOf(chunk("a", 0)))
        store.replaceChunks("b", listOf(chunk("b", 0)))

        assertEquals(listOf("a#0"), store.getChunksForDocuments(listOf("a")).map { it.id })
        assertEquals(listOf("a#0", "b#0"), store.getChunksForDocuments(null).map { it.id })
    }
}
