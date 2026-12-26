package com.dorai.ai.updater

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class AndroidUpdateManifest(
    val schemaVersion: Int,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val assetName: String,
    val downloadUrl: String,
    val sha256: String,
    val signerCertificateSha256: String,
) {
    fun isUpgradeFrom(installedVersionCode: Long): Boolean = versionCode > installedVersionCode

    fun encode(): String = json.encodeToString(this)

    fun validateForRelease(tagName: String): ManifestValidation {
        if (schemaVersion != 1) return ManifestValidation.Invalid("Unsupported manifest schema")
        if (packageName != EXPECTED_PACKAGE_NAME) return ManifestValidation.Invalid("Unexpected package name")
        if (!VERSION_NAME.matches(versionName)) return ManifestValidation.Invalid("Invalid version name")
        if (tagName != "v$versionName") return ManifestValidation.Invalid("Manifest version does not match release tag")
        if (versionCode <= 0L) return ManifestValidation.Invalid("Invalid version code")
        val expectedAsset = "DORAI-AI-v$versionName-Android.apk"
        if (assetName != expectedAsset) return ManifestValidation.Invalid("Unexpected APK asset name")
        // Accept both the GitHub direct URL and the Cloudflare-proxied URL
        if (downloadUrl !in acceptedDownloadUrls(tagName, assetName)) {
            return ManifestValidation.Invalid("Unexpected APK download URL")
        }
        if (!SHA256.matches(sha256)) return ManifestValidation.Invalid("Invalid APK SHA-256")
        if (!SHA256.matches(signerCertificateSha256)) return ManifestValidation.Invalid("Invalid signer SHA-256")
        return ManifestValidation.Valid
    }

    companion object {
        const val EXPECTED_PACKAGE_NAME = "com.dorai.ai"
        const val GITHUB_DOWNLOAD_PREFIX = "https://github.com/habibbrox2/DoraiAi/releases/download/"
        const val CLOUDFLARE_DOWNLOAD_BASE = "https://download-apk.hrhabib.workers.dev/api/download/"
        private val VERSION_NAME = Regex("^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$")
        private val SHA256 = Regex("^[a-f0-9]{64}$")
        private val json = Json {
            ignoreUnknownKeys = false
            isLenient = false
            coerceInputValues = false
        }
        fun parse(rawJson: String): AndroidUpdateManifest = json.decodeFromString(rawJson)

        /**
         * All download URLs accepted for the given release tag and asset name:
         * the GitHub direct asset URL and the Cloudflare-proxied URL.
         */
        fun acceptedDownloadUrls(tagName: String, assetName: String): Set<String> = setOf(
            "$GITHUB_DOWNLOAD_PREFIX$tagName/$assetName",
            "$CLOUDFLARE_DOWNLOAD_BASE$tagName/$assetName",
        )
    }
}

sealed interface ManifestValidation {
    data object Valid : ManifestValidation
    data class Invalid(val reason: String) : ManifestValidation
}
