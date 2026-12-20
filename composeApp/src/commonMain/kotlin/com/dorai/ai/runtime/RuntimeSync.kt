package com.dorai.ai.runtime

/**
 * Project-synchronization safety: path validation, secret exclusion, and a
 * hash-based transfer plan that never silently overwrites conflicting files.
 */
object RuntimePathSafety {

    private val secretFileNames = setOf(
        ".env",
        ".env.local",
        ".env.production",
        "credentials",
        "credentials.json",
        ".git-credentials",
        "id_rsa",
        "id_ed25519",
        "id_ecdsa",
        "id_dsa",
    )

    private val secretSuffixes = listOf(".pem", ".key", ".p12", ".keystore")

    /**
     * Returns the normalized relative path, or null when the path is unsafe
     * to transfer: blank, absolute (POSIX or Windows-drive), containing a
     * `..` segment, or containing NUL/backslash separators.
     */
    fun safeRelativePath(rawPath: String): String? {
        val path = rawPath.trim()
        if (path.isEmpty() || path.contains('\u0000') || path.contains('\\')) return null
        if (path.startsWith("/") || path.endsWith("/")) return null
        // Windows drive / UNC-style absolute paths.
        if (path.length >= 2 && path[1] == ':') return null
        val segments = path.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty()) return null
        if (segments.any { it == ".." }) return null
        return segments.joinToString("/")
    }

    /** Credentials and private-key material must never leave the device. */
    fun isSecretPath(path: String): Boolean {
        val name = path.substringAfterLast('/').lowercase()
        if (name in secretFileNames) return true
        if (name.startsWith(".env.")) return true
        if (name.startsWith("id_rsa") || name.startsWith("id_ed25519")) return true
        if (secretSuffixes.any { name.endsWith(it) }) return true
        return ".vault" in name || name.contains("secret")
    }

    fun isSyncable(rawPath: String): Boolean {
        val safe = safeRelativePath(rawPath) ?: return false
        return !isSecretPath(safe)
    }
}

/** Hashes are SHA-256 hex strings computed by the caller per platform. */
data class RuntimeSyncPlan(
    val uploads: List<String> = emptyList(),
    val downloads: List<String> = emptyList(),
    /** Present on both sides with different hashes — never auto-overwritten. */
    val conflicts: List<String> = emptyList(),
    val unchanged: List<String> = emptyList(),
    /** Unsafe paths and secret files excluded from transfer. */
    val skipped: List<String> = emptyList(),
)

object RuntimeSyncPlanner {

    /**
     * Incremental plan from content hashes. Identical hashes are unchanged,
     * one-sided files transfer toward the other side, and divergent files
     * are conflicts the caller must surface instead of clobbering.
     */
    fun plan(
        localHashes: Map<String, String>,
        remoteHashes: Map<String, String>,
    ): RuntimeSyncPlan {
        val uploads = mutableListOf<String>()
        val downloads = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val unchanged = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        val allPaths = (localHashes.keys + remoteHashes.keys).toSortedSet()
        for (path in allPaths) {
            if (!RuntimePathSafety.isSyncable(path)) {
                skipped += path
                continue
            }
            val local = localHashes[path]
            val remote = remoteHashes[path]
            when {
                local != null && remote == null -> uploads += path
                local == null && remote != null -> downloads += path
                local == remote -> unchanged += path
                else -> conflicts += path
            }
        }
        return RuntimeSyncPlan(
            uploads = uploads.sorted(),
            downloads = downloads.sorted(),
            conflicts = conflicts.sorted(),
            unchanged = unchanged.sorted(),
            skipped = skipped.sorted(),
        )
    }
}
