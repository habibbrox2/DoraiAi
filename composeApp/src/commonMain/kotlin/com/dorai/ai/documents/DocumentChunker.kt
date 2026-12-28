package com.dorai.ai.documents

data class ChunkerConfig(
    val maxChars: Int = 1_000,
    val overlapChars: Int = 150,
) {
    init {
        require(maxChars > 0) { "maxChars must be positive" }
        require(overlapChars >= 0 && overlapChars < maxChars) { "overlapChars must be in [0, maxChars)" }
    }
}

/**
 * Deterministic character-budget chunker. Chunk boundaries are kept grapheme-safe
 * for surrogate pairs, combining marks (including Bengali vowel signs), and joiners.
 * Offsets refer to the normalized extracted text passed in.
 */
object DocumentChunker {

    fun chunk(
        text: String,
        documentId: String,
        config: ChunkerConfig = ChunkerConfig(),
    ): List<DocumentChunk> {
        if (text.isBlank()) return emptyList()

        val length = text.length
        val chunks = mutableListOf<DocumentChunk>()
        var start = 0
        var chunkIndex = 0

        while (start < length) {
            var end = minOf(start + config.maxChars, length)
            if (end < length) {
                end = adjustEnd(text, start, end)
            }
            val chunkText = text.substring(start, end)
            if (chunkText.isNotBlank()) {
                chunks += DocumentChunk(
                    id = "$documentId#$chunkIndex",
                    documentId = documentId,
                    chunkIndex = chunkIndex,
                    text = chunkText,
                    charStart = start,
                    charEnd = end,
                    tokenCount = ((chunkText.length + 3) / 4).coerceAtLeast(1),
                )
                chunkIndex++
            }
            if (end >= length) break

            var nextStart = maxOf(end - config.overlapChars, start + 1)
            if (nextStart >= length) break
            nextStart = adjustStartForward(text, nextStart, end)
            if (nextStart <= start) nextStart = start + 1
            start = nextStart
        }
        return chunks
    }

    private fun adjustEnd(text: String, start: Int, proposedEnd: Int): Int {
        var end = proposedEnd
        while (end > start + 1 && !isBoundarySafe(text, end)) end--
        if (end > start && isBoundarySafe(text, end)) return end
        // The proposed range is shorter than a single grapheme cluster: extend forward
        // so the chunk still ends on a safe boundary (maxChars is a soft cap for clusters).
        var extended = proposedEnd
        while (extended < text.length && !isBoundarySafe(text, extended)) extended++
        return extended
    }

    private fun adjustStartForward(text: String, start: Int, limit: Int): Int {
        var index = start
        while (index < limit && !isBoundarySafe(text, index)) index++
        return index
    }

    private fun isBoundarySafe(text: String, index: Int): Boolean {
        if (index <= 0 || index >= text.length) return true
        val next = text[index]
        val prev = text[index - 1]

        if (next.isLowSurrogate() || prev.isHighSurrogate()) return false
        if (next.isCombiningOrJoiner()) return false
        // ZWJ joins the previous and next elements (emoji sequences, complex scripts).
        if (prev.code == 0x200D) return false
        // A virama joins the consonant that follows (Indic conjuncts, e.g. ক্ত).
        if (prev.isVirama()) return false
        // Emoji skin-tone modifiers attach to the preceding emoji.
        if (isSkinToneModifierAt(text, index)) return false
        // Regional-indicator flags come in pairs; a boundary inside a pair is unsafe.
        if (isRegionalIndicatorAt(text, index) &&
            isRegionalIndicatorAt(text, index - 2) &&
            countRegionalIndicatorsBefore(text, index) % 2 == 1
        ) {
            return false
        }
        return true
    }

    private fun isSkinToneModifierAt(text: String, index: Int): Boolean {
        if (index < 0 || index + 1 >= text.length) return false
        return text[index].code == 0xD83C && text[index + 1].code in 0xDFFB..0xDFFF
    }

    private fun isRegionalIndicatorAt(text: String, index: Int): Boolean {
        if (index < 0 || index + 1 >= text.length) return false
        return text[index].code == 0xD83C && text[index + 1].code in 0xDDE6..0xDDFF
    }

    private fun countRegionalIndicatorsBefore(text: String, boundary: Int): Int {
        var count = 0
        var index = boundary - 2
        while (isRegionalIndicatorAt(text, index)) {
            count++
            index -= 2
        }
        return count
    }

    private fun Char.isVirama(): Boolean = code in setOf(
        0x094D, 0x09CD, 0x0A4D, 0x0ACD, 0x0B4D, 0x0BCD, 0x0C4D,
        0x0CCD, 0x0D4D, 0x0DCA, 0x1039, 0x17D2,
    )

    private fun Char.isCombiningOrJoiner(): Boolean {
        val c = code
        return c == 0x200C || c == 0x200D || c == 0x20E3 ||
            c in 0x0300..0x036F || c in 0x0483..0x0489 || c in 0x0591..0x05BD ||
            c in 0x064B..0x065F || c == 0x0670 ||
            c in 0x0900..0x0903 || c in 0x093A..0x094F || c in 0x0951..0x0957 || c in 0x0962..0x0963 ||
            c in 0x0980..0x0983 || c in 0x09BC..0x09CD || c == 0x09D7 || c in 0x09E2..0x09E3 || c == 0x09FE ||
            c in 0xFE00..0xFE0F
    }
}
