package com.dorai.ai.documents

import com.dorai.ai.cloud.sha256
import com.dorai.ai.getBackgroundDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

/** Embedding driver for document chunks/query text; returns a 384-dim vector. */
fun interface DocumentEmbedder {
    suspend fun embed(text: String): Result<List<Float>>
}

/**
 * End-to-end local ingestion for the first slice: validate → extract → chunk →
 * embed (384-dim) → index. Failures are persisted as FAILED documents with no chunks.
 * All document text is later fenced as untrusted when rendered into prompts.
 *
 * Runs on [backgroundDispatcher] because chunking/encoding/cosine work must never block
 * the caller's main thread; callers own cancellation of the surrounding coroutine.
 */
class DocumentPipeline(
    private val store: DocumentStore,
    private val embedder: DocumentEmbedder,
    private val chunkerConfig: ChunkerConfig = ChunkerConfig(),
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val backgroundDispatcher: CoroutineContext = getBackgroundDispatcher(),
    private val maxChunksPerDocument: Int = MAX_CHUNKS_PER_DOCUMENT,
) {

    suspend fun ingest(
        documentId: String,
        fileName: String?,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<DocumentRecord> = withContext(backgroundDispatcher) {
        ingestInternal(documentId, fileName, mimeType, bytes)
    }

    private suspend fun ingestInternal(
        documentId: String,
        fileName: String?,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<DocumentRecord> {
        val now = clock()
        val existing = store.getDocument(documentId)
        val revision = (existing?.revision ?: 0) + 1
        val displayName = DocumentValidator.sanitizeFileName(fileName)
        val sha256Hex = if (bytes.size.toLong() > DocumentValidator.MAX_DOCUMENT_BYTES) "" else sha256Hex(bytes)

        val validation = DocumentValidator.validate(bytes, fileName, mimeType)
        if (validation !is DocumentValidation.Valid) {
            val invalid = validation as DocumentValidation.Invalid
            return fail(
                documentId = documentId,
                displayName = displayName,
                mimeType = mimeType?.trim()?.takeIf { it.isNotEmpty() } ?: "application/octet-stream",
                sizeBytes = bytes.size.toLong(),
                sha256Hex = sha256Hex,
                revision = revision,
                now = now,
                reason = invalid.reason,
                exception = IllegalArgumentException(invalid.reason),
            )
        }

        var record = DocumentRecord(
            id = documentId,
            displayName = validation.sanitizedFileName,
            mimeType = validation.mimeType,
            sizeBytes = bytes.size.toLong(),
            sha256 = sha256Hex,
            status = DocumentStatus.QUEUED,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            lastAccessedAt = now,
            revision = revision,
        )
        persist(record, existing)

        return try {
            record = record.copy(status = DocumentStatus.EXTRACTING, updatedAt = clock())
            store.updateDocument(record)
            val extracted = PlainTextExtractor.extract(bytes).getOrElse { error ->
                return failExisting(record, "Text extraction failed: ${error.message ?: "invalid text"}", error)
            }
            if (extracted.text.isBlank()) {
                return failExisting(record, "Document is empty.", IllegalStateException("Document is empty."))
            }

            record = record.copy(status = DocumentStatus.CHUNKING, updatedAt = clock())
            store.updateDocument(record)
            val chunks = DocumentChunker.chunk(extracted.text, documentId, chunkerConfig)
            if (chunks.isEmpty()) {
                return failExisting(record, "Document produced no usable text chunks.", IllegalStateException("No chunks"))
            }
            if (chunks.size > maxChunksPerDocument) {
                return failExisting(
                    record,
                    "Document is too large to index (${chunks.size} chunks; maximum $maxChunksPerDocument).",
                    IllegalStateException("Too many chunks"),
                )
            }

            record = record.copy(status = DocumentStatus.EMBEDDING, updatedAt = clock())
            store.updateDocument(record)
            val embeddedChunks = mutableListOf<DocumentChunk>()
            for (chunk in chunks) {
                val vector = try {
                    embedder.embed(chunk.text).getOrElse { error ->
                        return failExisting(record, "Embedding failed: ${error.message ?: "unknown error"}", error)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    return failExisting(record, "Embedding failed: ${error.message ?: "unknown error"}", error)
                }
                try {
                    EmbeddingContract.requireValid(vector)
                } catch (error: IllegalArgumentException) {
                    return failExisting(record, "Embedding failed: ${error.message}", error)
                }
                embeddedChunks += chunk.copy(embedding = vector)
            }

            record = record.copy(status = DocumentStatus.INDEXING, updatedAt = clock())
            store.updateDocument(record)
            store.replaceChunks(documentId, embeddedChunks)

            val ready = record.copy(
                status = DocumentStatus.READY,
                pageCount = extracted.pageCount,
                language = extracted.language,
                updatedAt = clock(),
                lastAccessedAt = clock(),
                error = null,
            )
            store.updateDocument(ready)
            Result.success(ready)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            failExisting(record, "Processing failed: ${error.message ?: "unknown error"}", error)
        }
    }

    suspend fun delete(documentId: String) = withContext(backgroundDispatcher) {
        store.deleteDocument(documentId)
    }

    suspend fun touch(documentId: String) = withContext(backgroundDispatcher) {
        store.updateLastAccessed(documentId, clock())
    }

    private suspend fun persist(record: DocumentRecord, existing: DocumentRecord?) {
        if (existing == null) store.insertDocument(record) else store.updateDocument(record)
    }

    private suspend fun fail(
        documentId: String,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        sha256Hex: String,
        revision: Int,
        now: Long,
        reason: String,
        exception: Throwable,
    ): Result<DocumentRecord> {
        val existing = store.getDocument(documentId)
        val record = DocumentRecord(
            id = documentId,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            sha256 = sha256Hex,
            status = DocumentStatus.FAILED,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            lastAccessedAt = now,
            error = reason,
            revision = revision,
        )
        store.replaceChunks(documentId, emptyList())
        if (existing == null) store.insertDocument(record) else store.updateDocument(record)
        return Result.failure(exception)
    }

    private suspend fun failExisting(record: DocumentRecord, reason: String, cause: Throwable): Result<DocumentRecord> {
        val failed = record.copy(
            status = DocumentStatus.FAILED,
            updatedAt = clock(),
            lastAccessedAt = clock(),
            error = reason,
        )
        store.replaceChunks(record.id, emptyList())
        store.updateDocument(failed)
        return Result.failure(cause)
    }

    companion object {
        /** Keeps a single document inside the Worker embedding quota (2,000/day). */
        const val MAX_CHUNKS_PER_DOCUMENT = 1_500
    }
}

internal fun sha256Hex(bytes: ByteArray): String {
    val digest = sha256(bytes)
    return buildString(digest.size * 2) {
        digest.forEach { byte ->
            val value = byte.toInt() and 0xFF
            append(HEX[value shr 4])
            append(HEX[value and 0x0F])
        }
    }
}

private const val HEX = "0123456789abcdef"
