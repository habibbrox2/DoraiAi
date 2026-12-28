package com.dorai.ai.documents

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DocumentPipelineTest {

    private val fixedEmbedder = DocumentEmbedder { Result.success(List(384) { 0.01f }) }

    @Test
    fun `ingest text document reaches READY with chunks and metadata`() = runTest {
        val store = InMemoryDocumentStore()
        val now = 1_000L
        val pipeline = DocumentPipeline(
            store = store,
            embedder = fixedEmbedder,
            chunkerConfig = ChunkerConfig(maxChars = 40, overlapChars = 5),
            clock = { now },
        )
        val text = "বাংলা ডকুমেন্ট টেক্সট " + "word ".repeat(20)

        val result = pipeline.ingest("doc-1", "../notes.md", "text/markdown", text.encodeToByteArray())

        val doc = result.getOrThrow()
        assertEquals(DocumentStatus.READY, doc.status)
        assertEquals("notes.md", doc.displayName)
        assertEquals("text/markdown", doc.mimeType)
        assertEquals("bn", doc.language)
        assertEquals(text.encodeToByteArray().size.toLong(), doc.sizeBytes)
        assertEquals(64, doc.sha256.length)
        assertNotNull(store.getDocument("doc-1"))
        val chunks = store.getChunks("doc-1")
        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.all { it.embedding?.size == 384 })
    }

    @Test
    fun `invalid document is recorded as FAILED and produces no chunks`() = runTest {
        val store = InMemoryDocumentStore()
        val pipeline = DocumentPipeline(store, fixedEmbedder, clock = { 1_000L })

        val result = pipeline.ingest("bad", "report.docx", null, "hello".encodeToByteArray())

        assertTrue(result.isFailure)
        val doc = store.getDocument("bad")
        assertNotNull(doc)
        assertEquals(DocumentStatus.FAILED, doc.status)
        assertTrue(doc.error!!.contains("support", ignoreCase = true))
        assertTrue(store.getChunks("bad").isEmpty())
    }

    @Test
    fun `blank document is recorded as FAILED`() = runTest {
        val store = InMemoryDocumentStore()
        val pipeline = DocumentPipeline(store, fixedEmbedder, clock = { 1_000L })

        val result = pipeline.ingest("blank", "blank.txt", "text/plain", "   \n\t ".encodeToByteArray())

        assertTrue(result.isFailure)
        assertEquals(DocumentStatus.FAILED, store.getDocument("blank")?.status)
        assertTrue(store.getChunks("blank").isEmpty())
    }

    @Test
    fun `embedding with wrong dimension fails the document and stores no chunks`() = runTest {
        val store = InMemoryDocumentStore()
        val wrongDim = DocumentEmbedder { Result.success(List(3) { 0.1f }) }
        val pipeline = DocumentPipeline(store, wrongDim, clock = { 1_000L })

        val result = pipeline.ingest("bad-dim", "a.txt", "text/plain", "hello world".encodeToByteArray())

        assertTrue(result.isFailure)
        val doc = store.getDocument("bad-dim")
        assertNotNull(doc)
        assertEquals(DocumentStatus.FAILED, doc.status)
        assertTrue(doc.error!!.contains("384"))
        assertTrue(store.getChunks("bad-dim").isEmpty())
    }

    @Test
    fun `embedding failure fails the document`() = runTest {
        val store = InMemoryDocumentStore()
        val failing = DocumentEmbedder { Result.failure(IllegalStateException("network down")) }
        val pipeline = DocumentPipeline(store, failing, clock = { 1_000L })

        val result = pipeline.ingest("offline", "a.txt", "text/plain", "hello world".encodeToByteArray())

        assertTrue(result.isFailure)
        assertEquals(DocumentStatus.FAILED, store.getDocument("offline")?.status)
        assertTrue(store.getChunks("offline").isEmpty())
    }

    @Test
    fun `throwing embedder is caught and fails the document instead of stranding it`() = runTest {
        val store = InMemoryDocumentStore()
        val throwing = DocumentEmbedder { throw IllegalStateException("boom") }
        val pipeline = DocumentPipeline(store, throwing, clock = { 1_000L })

        val result = pipeline.ingest("boom", "a.txt", "text/plain", "hello world".encodeToByteArray())

        assertTrue(result.isFailure)
        val doc = store.getDocument("boom")
        assertNotNull(doc)
        assertEquals(DocumentStatus.FAILED, doc.status)
        assertTrue(doc.error!!.contains("Embedding failed"))
        assertTrue(store.getChunks("boom").isEmpty())
    }

    @Test
    fun `sha256 hex matches the known digest of hello`() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            sha256Hex("hello".encodeToByteArray()),
        )
    }

    @Test
    fun `re-ingesting an id increments revision and replaces chunks`() = runTest {
        val store = InMemoryDocumentStore()
        val pipeline = DocumentPipeline(
            store,
            fixedEmbedder,
            ChunkerConfig(maxChars = 100, overlapChars = 10),
            clock = { 1_000L },
        )

        val first = pipeline.ingest("doc", "a.txt", "text/plain", "first text".encodeToByteArray()).getOrThrow()
        val second = pipeline.ingest("doc", "a.txt", "text/plain", "second much longer text".encodeToByteArray()).getOrThrow()

        assertEquals(1, first.revision)
        assertEquals(2, second.revision)
        assertEquals(1, store.getDocument("doc")?.let { store.getChunks(it.id).size })
        assertEquals("second much longer text", store.getChunks("doc").single().text)
    }

    @Test
    fun `delete removes the document and all derived chunks`() = runTest {
        val store = InMemoryDocumentStore()
        val pipeline = DocumentPipeline(store, fixedEmbedder, clock = { 1_000L })
        pipeline.ingest("doc", "a.txt", "text/plain", "hello world".encodeToByteArray()).getOrThrow()

        pipeline.delete("doc")

        assertNull(store.getDocument("doc"))
        assertTrue(store.getChunks("doc").isEmpty())
    }

    @Test
    fun `touch refreshes last accessed timestamp`() = runTest {
        val store = InMemoryDocumentStore()
        var now = 1_000L
        val pipeline = DocumentPipeline(store, fixedEmbedder, clock = { now })
        pipeline.ingest("doc", "a.txt", "text/plain", "hello world".encodeToByteArray()).getOrThrow()

        now = 5_000L
        pipeline.touch("doc")

        assertEquals(5_000L, store.getDocument("doc")?.lastAccessedAt)
    }
}
