package com.dorai.ai.documents

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.dorai.ai.db.DoraIDatabase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SqlDocumentStoreTest {

    private fun createStore(): SqlDocumentStore {
        val database = DoraIDatabase(
            JdbcSqliteDriver(url = JdbcSqliteDriver.IN_MEMORY, schema = DoraIDatabase.Schema),
        )
        return SqlDocumentStore(database)
    }

    private fun record(id: String, lastAccessedAt: Long = 1_000L) = DocumentRecord(
        id = id,
        displayName = "$id.txt",
        mimeType = "text/plain",
        sizeBytes = 5,
        sha256 = "a".repeat(64),
        status = DocumentStatus.READY,
        pageCount = 2,
        language = "bn",
        createdAt = 1_000L,
        updatedAt = 1_000L,
        lastAccessedAt = lastAccessedAt,
        revision = 2,
    )

    private val expectedEmbedding = List(384) { (it % 7) * 0.01f }

    private fun chunk(documentId: String, index: Int) = DocumentChunk(
        id = "$documentId#$index",
        documentId = documentId,
        chunkIndex = index,
        text = "chunk $index",
        pageStart = 1,
        pageEnd = 2,
        charStart = 10,
        charEnd = 20,
        tokenCount = 3,
        embedding = expectedEmbedding,
    )

    @Test
    fun `round-trips documents and chunks including embeddings`() = runTest {
        val store = createStore()

        store.insertDocument(record("a"))
        store.replaceChunks("a", listOf(chunk("a", 1), chunk("a", 0)))

        val loaded = assertNotNull(store.getDocument("a"))
        assertEquals("a.txt", loaded.displayName)
        assertEquals(DocumentStatus.READY, loaded.status)
        assertEquals(2, loaded.pageCount)
        assertEquals("bn", loaded.language)
        assertEquals(2, loaded.revision)

        val chunks = store.getChunks("a")
        assertEquals(listOf("a#0", "a#1"), chunks.map { it.id })
        assertEquals(expectedEmbedding, chunks.first().embedding)
        assertEquals(1, chunks.first().pageStart)
        assertEquals(3, chunks.first().tokenCount)
    }

    @Test
    fun `rejects storing a chunk with an invalid embedding dimension`() = runTest {
        val store = createStore()
        store.insertDocument(record("a"))

        assertFailsWith<IllegalArgumentException> {
            store.replaceChunks("a", listOf(chunk("a", 0).copy(embedding = List(3) { 0.1f })))
        }
    }

    @Test
    fun `update, touch and delete behave correctly`() = runTest {
        val store = createStore()
        store.insertDocument(record("a"))
        store.replaceChunks("a", listOf(chunk("a", 0)))

        store.updateLastAccessed("a", 7_000L)
        assertEquals(7_000L, store.getDocument("a")?.lastAccessedAt)

        store.updateDocument(record("a").copy(status = DocumentStatus.FAILED, error = "boom"))
        assertEquals(DocumentStatus.FAILED, store.getDocument("a")?.status)
        assertEquals("boom", store.getDocument("a")?.error)

        store.deleteDocument("a")
        assertNull(store.getDocument("a"))
        assertTrue(store.getChunks("a").isEmpty())
    }

    @Test
    fun `deleteExpiredBefore removes expired documents and their chunks`() = runTest {
        val store = createStore()
        store.insertDocument(record("old", lastAccessedAt = 100L))
        store.insertDocument(record("fresh", lastAccessedAt = 500L))
        store.replaceChunks("old", listOf(chunk("old", 0)))
        store.replaceChunks("fresh", listOf(chunk("fresh", 0)))

        val deleted = store.deleteExpiredBefore(300L)

        assertEquals(listOf("old"), deleted)
        assertNull(store.getDocument("old"))
        assertTrue(store.getChunks("old").isEmpty())
        assertNotNull(store.getDocument("fresh"))
        assertTrue(store.getChunks("fresh").isNotEmpty())
    }

    @Test
    fun `existing version 1 database migrates to version 2 preserving conversations and adding documents`() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.execute(
            null,
            """
            CREATE TABLE conversationEntity (
                id TEXT NOT NULL PRIMARY KEY,
                title TEXT NOT NULL,
                type TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                shellTranscriptJson TEXT NOT NULL
            )
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            """
            CREATE TABLE messageEntity (
                conversationId TEXT NOT NULL,
                orderIndex INTEGER NOT NULL,
                messageJson TEXT NOT NULL,
                PRIMARY KEY (conversationId, orderIndex)
            )
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            "INSERT INTO conversationEntity VALUES ('c1', 'Legacy chat', 'chat', 1, 2, '[]')",
            0,
        )
        driver.execute(null, "PRAGMA user_version = 1", 0)

        DoraIDatabase.Schema.migrate(driver, 1, DoraIDatabase.Schema.version).value

        val database = DoraIDatabase(driver)
        assertEquals("Legacy chat", database.conversationQueries.selectAllConversations().executeAsOne().title)
        val store = SqlDocumentStore(database)
        store.insertDocument(record("after-migration"))
        assertEquals("after-migration", store.getDocument("after-migration")?.id)
    }
}
