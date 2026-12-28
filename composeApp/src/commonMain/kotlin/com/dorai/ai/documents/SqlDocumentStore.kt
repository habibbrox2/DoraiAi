package com.dorai.ai.documents

import com.dorai.ai.db.DocumentChunkEntity
import com.dorai.ai.db.DocumentEntity
import com.dorai.ai.db.DoraIDatabase
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * SQLDelight-backed local document index (schema v2, introduced by 1.sqm).
 * Embeddings are stored as JSON arrays of floats; the dimension contract is validated
 * by [EmbeddingContract] before rows reach this store.
 */
class SqlDocumentStore(
    private val database: DoraIDatabase,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : DocumentStore {

    private val queries get() = database.documentsQueries

    override suspend fun insertDocument(document: DocumentRecord) {
        queries.insertDocument(
            id = document.id,
            displayName = document.displayName,
            mimeType = document.mimeType,
            sizeBytes = document.sizeBytes,
            sha256 = document.sha256,
            status = document.status.name,
            pageCount = document.pageCount?.toLong(),
            language = document.language,
            createdAt = document.createdAt,
            updatedAt = document.updatedAt,
            lastAccessedAt = document.lastAccessedAt,
            error = document.error,
            revision = document.revision.toLong(),
        )
    }

    override suspend fun updateDocument(document: DocumentRecord) {
        queries.updateDocument(
            displayName = document.displayName,
            mimeType = document.mimeType,
            sizeBytes = document.sizeBytes,
            sha256 = document.sha256,
            status = document.status.name,
            pageCount = document.pageCount?.toLong(),
            language = document.language,
            updatedAt = document.updatedAt,
            lastAccessedAt = document.lastAccessedAt,
            error = document.error,
            revision = document.revision.toLong(),
            id = document.id,
        )
    }

    override suspend fun getDocument(id: String): DocumentRecord? = queries.selectDocumentById(id).executeAsOneOrNull()?.toRecord()

    override suspend fun listDocuments(): List<DocumentRecord> = queries.selectAllDocuments().executeAsList().map { it.toRecord() }

    override suspend fun deleteDocument(id: String) {
        database.transaction {
            queries.deleteChunksForDocument(id)
            queries.deleteDocument(id)
        }
    }

    override suspend fun replaceChunks(documentId: String, chunks: List<DocumentChunk>) {
        database.transaction {
            queries.deleteChunksForDocument(documentId)
            chunks.forEach { chunk ->
                queries.insertChunk(
                    id = chunk.id,
                    documentId = chunk.documentId,
                    chunkIndex = chunk.chunkIndex.toLong(),
                    chunkText = chunk.text,
                    pageStart = chunk.pageStart?.toLong(),
                    pageEnd = chunk.pageEnd?.toLong(),
                    charStart = chunk.charStart?.toLong(),
                    charEnd = chunk.charEnd?.toLong(),
                    tokenCount = chunk.tokenCount?.toLong(),
                    embedding = chunk.embedding?.let { encodeEmbedding(it) },
                )
            }
        }
    }

    override suspend fun getChunks(documentId: String): List<DocumentChunk> = queries.selectChunksByDocument(documentId).executeAsList().map { it.toChunk() }

    override suspend fun getChunksForDocuments(documentIds: Collection<String>?): List<DocumentChunk> {
        if (documentIds == null) return queries.selectAllChunks().executeAsList().map { it.toChunk() }
        return documentIds.distinct().flatMap { id ->
            queries.selectChunksByDocument(id).executeAsList().map { it.toChunk() }
        }
    }

    override suspend fun updateLastAccessed(id: String, timestamp: Long) {
        queries.updateLastAccessed(lastAccessedAt = timestamp, id = id)
    }

    override suspend fun deleteExpiredBefore(cutoffEpochMs: Long): List<String> {
        val expired = queries.selectAllDocuments().executeAsList()
            .filter { it.lastAccessedAt <= cutoffEpochMs }
            .map { it.id }
        if (expired.isEmpty()) return emptyList()
        database.transaction {
            expired.forEach { id ->
                queries.deleteChunksForDocument(id)
                queries.deleteDocument(id)
            }
        }
        return expired
    }

    private fun encodeEmbedding(embedding: List<Float>): String {
        EmbeddingContract.requireValid(embedding)
        return json.encodeToString(ListSerializer(Float.serializer()), embedding)
    }

    private fun decodeEmbedding(raw: String?): List<Float>? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString(ListSerializer(Float.serializer()), raw) }
            .getOrNull()
            ?.takeIf { EmbeddingContract.isValid(it) }
    }

    private fun DocumentEntity.toRecord() = DocumentRecord(
        id = id,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        sha256 = sha256,
        status = DocumentStatus.entries.firstOrNull { it.name == status } ?: DocumentStatus.FAILED,
        pageCount = pageCount?.toInt(),
        language = language,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lastAccessedAt = lastAccessedAt,
        error = error,
        revision = revision.toInt(),
    )

    private fun DocumentChunkEntity.toChunk() = DocumentChunk(
        id = id,
        documentId = documentId,
        chunkIndex = chunkIndex.toInt(),
        text = chunkText,
        pageStart = pageStart?.toInt(),
        pageEnd = pageEnd?.toInt(),
        charStart = charStart?.toInt(),
        charEnd = charEnd?.toInt(),
        tokenCount = tokenCount?.toInt(),
        embedding = decodeEmbedding(embedding),
    )
}
