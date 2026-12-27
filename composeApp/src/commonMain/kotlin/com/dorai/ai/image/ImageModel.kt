package com.dorai.ai.image

/** Where an image model is in its lifecycle. */
enum class ImageModelState {
    /** Nothing downloaded yet. */
    ABSENT,

    /** The worker is streaming bytes. */
    DOWNLOADING,

    /** A foreground download was paused; the partial files remain for resume. */
    PAUSED,

    /** Every file passed verification and was promoted to its final name. */
    READY,

    /** Verification or network failed. Re-download starts from zero. */
    FAILED,
}

/** Types of downloadable image models. */
enum class ImageModelType {
    /** Text-to-image generation model. */
    T2I,

    /** Image-to-image transformation model. */
    I2I,
}

/** One file belonging to a catalog entry. Every file pins its own immutable commit URL, size and digest. */
data class ImageModelFile(
    val name: String,
    val sizeBytes: Long,
    val sha256: String,
)

/** A downloadable image model, pinned to an immutable HuggingFace commit or stable diffusion checkpoint. */
data class ImageModel(
    val id: String,
    val type: ImageModelType,
    val displayName: String,
    val description: String,
    val downloadUrlPrefix: String,
    val files: List<ImageModelFile>,
    val licenseId: String,
    val licenseVerified: Boolean,
) {
    val totalSizeBytes: Long
        get() = files.sumOf { it.sizeBytes }
}

/** True when the entry can be offered for download. */
fun ImageModel.isDownloadable(): Boolean = licenseVerified && files.isNotEmpty() && files.all { it.sizeBytes > 0 }

/**
 * Name of the sibling marker file that records the verified digest of `modelId`.
 * Written next to the model directory after every file passes verification.
 */
fun imageModelMarkerFileName(modelId: String): String = "$modelId.sha256"

/**
 * True when the pinned URL resolves to an immutable commit rather than a moving ref.
 * Unit tests fail on `main`/branch URLs; a pin bump must move commit + digest together.
 */
fun isImmutableImageModelUrl(url: String): Boolean {
    val commit = Regex("/resolve/([0-9a-f]{40})(/|$)").find(url)?.groupValues?.get(1)
    return commit != null && url.startsWith("https://")
}

/**
 * Returns the URL for a [file] within this model's [downloadUrlPrefix].
 * Used by the download worker to construct the download URL.
 */
fun ImageModel.fileUrl(file: ImageModelFile): String = downloadUrlPrefix.trimEnd('/') + "/" + file.name.trimStart('/')
