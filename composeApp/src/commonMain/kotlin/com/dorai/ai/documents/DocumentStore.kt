package com.dorai.ai.documents

import com.dorai.ai.db.DoraIDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Local document index contract. Runtime document data is isolated from AI memory:
 * clearing documents never touches the memory store.
 */
interface DocumentStore {
    suspend fun insertDocument(document: DocumentRecord)
    suspend fun updateDocument(document: DocumentRecord)
    suspend fun getDocument(id: String): DocumentRecord?
    suspend fun listDocuments(): List<DocumentRecord>
    suspend fun deleteDocument(id: String)
    suspend fun replaceChunks(documentId: String, chunks: List<DocumentChunk>)
    suspend fun getChunks(documentId: String): List<DocumentChunk>
    suspend fun getChunksForDocuments(documentIds: Collection<String>? = null): List<DocumentChunk>
    suspend fun updateLastAccessed(id: String, timestamp: Long)
    suspend fun deleteExpiredBefore(cutoffEpochMs: Long): List<String>
}

/**
 * SQL-backend store on platforms with the bundled SQLite driver (Android, iOS, Desktop).
 * On platforms without SQL the in-memory fallback keeps the pipeline usable for the
 * lifetime of the process (Wasm — not a release target).
 */
fun createDocumentStore(database: DoraIDatabase?): DocumentStore = if (database != null) {
    SqlDocumentStore(database)
} else {
    InMemoryDocumentStore()
}

class InMemoryDocumentStore : DocumentStore {
    private val mutex = Mutex()
    private val documents = linkedMapOf<String, DocumentRecord>()
    private val chunks = linkedMapOf<String, List<DocumentChunk>>()

    override suspend fun insertDocument(document: DocumentRecord) {
        mutex.withLock { documents[document.id] = document }
    }

    override suspend fun updateDocument(document: DocumentRecord) {
        mutex.withLock {
            val existing = documents[document.id] ?: return@withLock
            documents[document.id] = document.copy(createdAt = existing.createdAt)
        }
    }

    override suspend fun getDocument(id: String): DocumentRecord? = mutex.withLock { documents[id] }

    override suspend fun listDocuments(): List<DocumentRecord> = mutex.withLock {
        documents.values.sortedWith(compareBy<DocumentRecord> { it.createdAt }.thenBy { it.id })
    }

    override suspend fun deleteDocument(id: String) {
        mutex.withLock {
            documents.remove(id)
            chunks.remove(id)
        }
    }

    override suspend fun replaceChunks(documentId: String, chunks: List<DocumentChunk>) {
        mutex.withLock { this.chunks[documentId] = chunks.sortedBy { it.chunkIndex } }
    }

    override suspend fun getChunks(documentId: String): List<DocumentChunk> = mutex.withLock {
        chunks[documentId].orEmpty().sortedBy { it.chunkIndex }
    }

    override suspend fun getChunksForDocuments(documentIds: Collection<String>?): List<DocumentChunk> = mutex.withLock {
        val entries = if (documentIds == null) {
            chunks.values.flatten()
        } else {
            val allowed = documentIds.toSet()
            chunks.filterKeys { it in allowed }.values.flatten()
        }
        entries.sortedWith(compareBy<DocumentChunk> { it.documentId }.thenBy { it.chunkIndex })
    }

    override suspend fun updateLastAccessed(id: String, timestamp: Long) {
        mutex.withLock {
            documents[id]?.let { documents[id] = it.copy(lastAccessedAt = timestamp) }
        }
    }

    override suspend fun deleteExpiredBefore(cutoffEpochMs: Long): List<String> {
        val deleted = mutex.withLock {
            val expired = documents.values.filter { it.lastAccessedAt <= cutoffEpochMs }.map { it.id }
            expired.forEach {
                documents.remove(it)
                chunks.remove(it)
            }
            expired
        }
        return deleted
    }
}
