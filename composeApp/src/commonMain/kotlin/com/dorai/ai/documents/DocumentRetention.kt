package com.dorai.ai.documents

import kotlin.time.Clock

/**
 * ADR-003: runtime document data (source copy, extracted/OCR text, chunks, embeddings,
 * derived cache/temp files) expires 7 days after last access. AI memory is explicitly
 * outside this policy and is never touched by the document sweeper.
 */
object DocumentRetentionPolicy {
    const val TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L

    fun isExpired(
        lastAccessedAt: Long,
        nowEpochMs: Long,
        ttlMs: Long = TTL_MS,
    ): Boolean = nowEpochMs - lastAccessedAt >= ttlMs
}

class DocumentRetentionSweeper(
    private val store: DocumentStore,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val ttlMs: Long = DocumentRetentionPolicy.TTL_MS,
) {
    /** Deletes expired documents and returns their ids. */
    suspend fun sweep(): List<String> = store.deleteExpiredBefore(clock() - ttlMs)
}
