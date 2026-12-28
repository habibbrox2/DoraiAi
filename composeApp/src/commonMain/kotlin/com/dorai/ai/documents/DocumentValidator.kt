package com.dorai.ai.documents

sealed class DocumentValidation {
    data class Valid(
        val format: DocumentFormat,
        val sanitizedFileName: String,
        val mimeType: String,
    ) : DocumentValidation()

    data class Invalid(val reason: String) : DocumentValidation()
}

/**
 * Validates a document before any extraction happens. The first slice accepts the
 * plain-text family only; PDF/Office/image formats are recognized but rejected with a
 * clear message until their extractors are approved.
 *
 * Validation trusts neither the declared MIME type nor the filename extension alone:
 * text documents must be valid UTF-8 with no NUL bytes, and binary MIME declarations
 * are rejected even when the extension looks like text.
 */
object DocumentValidator {

    /** Hard cap for a single document in the first slice (1 MB). */
    const val MAX_DOCUMENT_BYTES = 1_000_000L

    /** Extensions accepted by the first-slice plain-text pipeline. */
    val supportedExtensions: Set<String> get() = textMimeByExtension.keys

    private val textMimeByExtension = mapOf(
        "txt" to "text/plain",
        "text" to "text/plain",
        "log" to "text/plain",
        "md" to "text/markdown",
        "markdown" to "text/markdown",
        "csv" to "text/csv",
        "tsv" to "text/tab-separated-values",
        "json" to "application/json",
        "xml" to "application/xml",
        "yaml" to "text/yaml",
        "yml" to "text/yaml",
        "ini" to "text/plain",
        "cfg" to "text/plain",
        "conf" to "text/plain",
        "properties" to "text/plain",
    )

    private val knownUnsupportedExtensions = mapOf(
        "pdf" to "PDF",
        "docx" to "DOCX",
        "doc" to "DOC",
        "xlsx" to "XLSX",
        "xls" to "XLS",
        "pptx" to "PPTX",
        "ppt" to "PPT",
        "png" to "image",
        "jpg" to "image",
        "jpeg" to "image",
        "gif" to "image",
        "webp" to "image",
        "bmp" to "image",
    )

    fun validate(
        bytes: ByteArray,
        fileName: String?,
        declaredMimeType: String?,
    ): DocumentValidation {
        if (bytes.isEmpty()) return DocumentValidation.Invalid("Document is empty.")
        if (bytes.size.toLong() > MAX_DOCUMENT_BYTES) {
            return DocumentValidation.Invalid("Document is too large (maximum $MAX_DOCUMENT_BYTES bytes).")
        }

        val sanitized = sanitizeFileName(fileName)
        val extension = sanitized.substringAfterLast('.', "").lowercase()
        val declaredMime = declaredMimeType?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

        if (declaredMime != null && isBinaryMime(declaredMime)) {
            return DocumentValidation.Invalid("File type mismatch: binary MIME type '$declaredMime' is not supported for this document.")
        }

        val knownMime = textMimeByExtension[extension]
        if (knownMime == null) {
            val unsupported = knownUnsupportedExtensions[extension]
            return if (unsupported != null) {
                DocumentValidation.Invalid(
                    if (unsupported == "image") {
                        "Image document extraction is not yet supported."
                    } else {
                        "$unsupported extraction is not yet supported."
                    },
                )
            } else {
                DocumentValidation.Invalid("Unsupported document format: .$extension")
            }
        }

        if (bytes.any { it == 0.toByte() }) {
            return DocumentValidation.Invalid("File is not a text document (contains NUL bytes).")
        }

        val decoded = try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: Exception) {
            return DocumentValidation.Invalid("File is not valid UTF-8 text.")
        }
        if (decoded.removePrefix("\uFEFF").isBlank()) {
            return DocumentValidation.Invalid("Document is empty.")
        }

        return DocumentValidation.Valid(
            format = DocumentFormat.TEXT,
            sanitizedFileName = sanitized,
            mimeType = knownMime,
        )
    }

    internal fun sanitizeFileName(raw: String?): String {
        val leaf = (raw ?: "").substringAfterLast('/').substringAfterLast('\\')
        val cleaned = leaf.filter { it.code >= 0x20 && it.code != 0x7F }.trim()
        if (cleaned.isBlank()) return "document.txt"
        val dotIndex = cleaned.lastIndexOf('.')
        val hasExtension = dotIndex > 0 && dotIndex < cleaned.length - 1
        val base = if (hasExtension) cleaned.substring(0, dotIndex) else cleaned
        val extension = if (hasExtension) cleaned.substring(dotIndex).take(20) else ""
        val maxBaseLength = (200 - extension.length).coerceAtLeast(1)
        var truncatedBase = base.take(maxBaseLength)
        if (truncatedBase.isNotEmpty() && truncatedBase.last().isHighSurrogate()) {
            truncatedBase = truncatedBase.dropLast(1)
        }
        return (truncatedBase.ifBlank { "document" } + extension)
    }

    private fun isBinaryMime(mime: String): Boolean {
        if (mime.startsWith("image/") || mime.startsWith("audio/") || mime.startsWith("video/")) return true
        return mime == "application/pdf" ||
            mime == "application/zip" ||
            mime.contains("msword") ||
            mime.contains("officedocument") ||
            mime.contains("ms-excel") ||
            mime.contains("ms-powerpoint")
    }
}
