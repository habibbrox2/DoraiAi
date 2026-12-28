package com.dorai.ai.documents

import kotlinx.coroutines.CancellationException

/**
 * Extracts text from plain-text-family documents (TXT/MD/CSV/JSON/XML/YAML/code).
 * Decodes strict UTF-8, strips a leading BOM, normalizes line endings to `\n`, and
 * detects a coarse language so later pipeline stages can surface it.
 */
object PlainTextExtractor {

    fun extract(bytes: ByteArray): Result<ExtractedDocument> = try {
        val decoded = bytes.decodeToString(throwOnInvalidSequence = true)
        val withoutBom = decoded.removePrefix("\uFEFF")
        val normalized = withoutBom.replace("\r\n", "\n").replace('\r', '\n')
        Result.success(
            ExtractedDocument(
                text = normalized,
                language = detectLanguage(normalized),
            ),
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    internal fun detectLanguage(text: String): String? {
        if (text.any { it.code in 0x0980..0x09FF }) return "bn"
        if (text.any { it.isLetter() }) return "en"
        return null
    }
}
