package com.dorai.ai.documents

import kotlin.math.sqrt

/**
 * The existing embedding contract is 384-dimensional dense vectors
 * (`@cf/baai/bge-small-en-v1.5`). Document chunks reuse the same contract so memory
 * and document vectors stay compatible — see ADR-005.
 */
object EmbeddingContract {
    const val DIMENSIONS = 384

    fun isValid(vector: List<Float>): Boolean = vector.size == DIMENSIONS && vector.all { it.isFinite() }

    fun requireValid(vector: List<Float>) {
        require(vector.size == DIMENSIONS) {
            "Embedding must be $DIMENSIONS-dimensional (got ${vector.size})."
        }
        require(vector.all { it.isFinite() }) {
            "Embedding contains non-finite values."
        }
    }

    fun cosineSimilarity(a: List<Float>, b: List<Float>): Float {
        require(a.size == b.size) { "Vectors must have the same dimension (${a.size} vs ${b.size})." }
        if (a.isEmpty()) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (index in a.indices) {
            val x = a[index].toDouble()
            val y = b[index].toDouble()
            dot += x * y
            normA += x * x
            normB += y * y
        }
        if (normA == 0.0 || normB == 0.0) return 0f
        val denominator = sqrt(normA) * sqrt(normB)
        if (!denominator.isFinite() || denominator == 0.0) return 0f
        val similarity = dot / denominator
        return if (similarity.isFinite()) similarity.toFloat() else 0f
    }
}
