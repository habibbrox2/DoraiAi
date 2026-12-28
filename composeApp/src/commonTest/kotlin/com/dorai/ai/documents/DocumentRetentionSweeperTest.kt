package com.dorai.ai.documents

import com.dorai.ai.data.AppSettings
import com.dorai.ai.data.MemoryStore
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DocumentRetentionSweeperTest {

    private fun record(id: String, lastAccessedAt: Long) = DocumentRecord(
        id = id,
        displayName = "$id.txt",
        mimeType = "text/plain",
        sizeBytes = 5,
        sha256 = "a".repeat(64),
        status = DocumentStatus.READY,
        createdAt = lastAccessedAt,
        updatedAt = lastAccessedAt,
        lastAccessedAt = lastAccessedAt,
    )

    private fun chunk(documentId: String) = DocumentChunk(
        id = "$documentId#0",
        documentId = documentId,
        chunkIndex = 0,
        text = "chunk",
        charStart = 0,
        charEnd = 5,
        embedding = List(384) { 0.01f },
    )

    @Test
    fun `sweeps documents older than seven days and leaves fresh documents and AI memory intact`() = runTest {
        val store = InMemoryDocumentStore()
        val now = 100L * 24 * 60 * 60 * 1000
        val oldTime = now - DocumentRetentionPolicy.TTL_MS - 1L
        val freshTime = now - DocumentRetentionPolicy.TTL_MS / 2
        store.insertDocument(record("old", oldTime))
        store.insertDocument(record("fresh", freshTime))
        store.replaceChunks("old", listOf(chunk("old")))
        store.replaceChunks("fresh", listOf(chunk("fresh")))

        val memoryStore = MemoryStore(AppSettings(MapSettings()))
        memoryStore.store("user_name", "Test User")

        val sweeper = DocumentRetentionSweeper(store, clock = { now })
        val swept = sweeper.sweep()

        assertEquals(listOf("old"), swept)
        assertNull(store.getDocument("old"))
        assertTrue(store.getChunks("old").isEmpty())
        assertNotNull(store.getDocument("fresh"))
        assertTrue(store.getChunks("fresh").isNotEmpty())
        assertEquals("Test User", memoryStore.getAllMemories().single().content)
    }

    @Test
    fun `seven day ttl boundary is inclusive of expired timestamps`() {
        val now = 1_000_000_000L

        assertTrue(DocumentRetentionPolicy.isExpired(now - DocumentRetentionPolicy.TTL_MS, now))
        assertTrue(DocumentRetentionPolicy.isExpired(now - DocumentRetentionPolicy.TTL_MS - 1L, now))
        assertTrue(!DocumentRetentionPolicy.isExpired(now - DocumentRetentionPolicy.TTL_MS + 1L, now))
    }

    @Test
    fun `sweep deletes a document exactly at the ttl boundary`() = runTest {
        val store = InMemoryDocumentStore()
        val now = 100L * 24 * 60 * 60 * 1000
        store.insertDocument(record("exact", now - DocumentRetentionPolicy.TTL_MS))
        store.replaceChunks("exact", listOf(chunk("exact")))

        val swept = DocumentRetentionSweeper(store, clock = { now }).sweep()

        assertEquals(listOf("exact"), swept)
        assertNull(store.getDocument("exact"))
        assertTrue(store.getChunks("exact").isEmpty())
    }
}
