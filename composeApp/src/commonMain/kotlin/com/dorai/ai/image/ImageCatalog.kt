package com.dorai.ai.image

/**
 * Pinned image model catalog.
 *
 * Every entry pins an immutable HuggingFace commit (never `main`), the exact byte size
 * of each file, and the file's SHA-256 — they are verified after download and before
 * the model is handed to anything.
 *
 * `licenseVerified` reflects the plan's license sign-off. Keep the pin, the digests and
 * the sign-off in sync — a bump changes all three.
 */
val IMAGE_MODEL_CATALOG: List<ImageModel> = emptyList()

fun findImageModelById(id: String): ImageModel? = IMAGE_MODEL_CATALOG.find { it.id == id }
