package com.dorai.ai.documents

import com.dorai.ai.getBackgroundDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

data class RetrievedChunk(
    val chunk: DocumentChunk,
    val documentName: String,
    val similarity: Float,
)

data class DocumentCitation(
    val documentId: String,
    val documentName: String,
    val chunkIndex: Int,
    val pageStart: Int? = null,
    val pageEnd: Int? = null,
    val charStart: Int? = null,
    val charEnd: Int? = null,
)

fun RetrievedChunk.toCitation(): DocumentCitation = DocumentCitation(
    documentId = chunk.documentId,
    documentName = documentName,
    chunkIndex = chunk.chunkIndex,
    pageStart = chunk.pageStart,
    pageEnd = chunk.pageEnd,
    charStart = chunk.charStart,
    charEnd = chunk.charEnd,
)

/**
 * Local semantic retrieval over indexed document chunks. Uses the same 384-dim
 * cosine-similarity contract as memory retrieval; chunks without valid embeddings or
 * from non-READY documents are never returned. Successful hits refresh the document's
 * `lastAccessedAt` for the 7-day runtime retention sweep (ADR-003).
 */
class DocumentRetriever(
    private val store: DocumentStore,
    private val embedder: DocumentEmbedder,
    private val minSimilarity: Float = 0.0f,
    private val topK: Int = 4,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val backgroundDispatcher: CoroutineContext = getBackgroundDispatcher(),
) {

    suspend fun retrieve(
        query: String,
        documentIds: Collection<String>? = null,
        topK: Int = this.topK,
        minSimilarity: Float = this.minSimilarity,
    ): Result<List<RetrievedChunk>> = try {
        Result.success(
            withContext(backgroundDispatcher) {
                retrieveInternal(query, documentIds, topK, minSimilarity)
            },
        )
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    private suspend fun retrieveInternal(
        query: String,
        documentIds: Collection<String>?,
        topK: Int,
        minSimilarity: Float,
    ): List<RetrievedChunk> {
        val queryVector = embedder.embed(query).getOrThrow()
        EmbeddingContract.requireValid(queryVector)

        val documents = store.listDocuments()
            .filter { it.status == DocumentStatus.READY }
            .associateBy { it.id }
        val hits = store.getChunksForDocuments(documentIds)
            .mapNotNull { chunk ->
                val document = documents[chunk.documentId] ?: return@mapNotNull null
                val embedding = chunk.embedding?.takeIf { EmbeddingContract.isValid(it) } ?: return@mapNotNull null
                val similarity = EmbeddingContract.cosineSimilarity(queryVector, embedding)
                if (similarity < minSimilarity) return@mapNotNull null
                RetrievedChunk(chunk = chunk, documentName = document.displayName, similarity = similarity)
            }
            .sortedByDescending { it.similarity }
            .take(topK.coerceAtLeast(0))

        if (hits.isNotEmpty()) {
            val now = clock()
            hits.map { it.chunk.documentId }.toSet().forEach { store.updateLastAccessed(it, now) }
        }
        return hits
    }
}
