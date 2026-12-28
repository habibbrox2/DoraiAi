package com.dorai.ai.documents

/** Document formats known to the pipeline. Only [TEXT] is implemented in the first slice. */
enum class DocumentFormat {
    TEXT,
    PDF,
    DOCX,
    XLSX,
    PPTX,
    IMAGE,
}

enum class DocumentStatus {
    QUEUED,
    VALIDATING,
    EXTRACTING,
    OCR,
    CHUNKING,
    EMBEDDING,
    INDEXING,
    READY,
    FAILED,
    DELETED,
}

data class DocumentRecord(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String,
    val status: DocumentStatus,
    val pageCount: Int? = null,
    val language: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val lastAccessedAt: Long,
    val error: String? = null,
    val revision: Int = 1,
)

data class DocumentChunk(
    val id: String,
    val documentId: String,
    val chunkIndex: Int,
    val text: String,
    val pageStart: Int? = null,
    val pageEnd: Int? = null,
    val charStart: Int? = null,
    val charEnd: Int? = null,
    val tokenCount: Int? = null,
    val embedding: List<Float>? = null,
)

data class ExtractedDocument(
    val text: String,
    val pageCount: Int? = null,
    val language: String? = null,
)
