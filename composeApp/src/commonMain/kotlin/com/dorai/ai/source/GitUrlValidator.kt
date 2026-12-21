package com.dorai.ai.source

/**
 * Validates that a given string is a well-formed GitHub.com repository URL.
 *
 * Only `github.com` is allowed — GitHub Enterprise URLs are rejected (per P0 read-only audit:
 * no custom domain, no cloud backend, no webhooks).
 *
 * Accepted formats:
 *   - https://github.com/owner/repo
 *   - https://github.com/owner/repo.git  (with .git suffix)
 *
 * Rejected:
 *   - Any host other than github.com (gitlab.com, bitbucket.org, www.github.com, etc.)
 *   - Any scheme other than https (http, git, ssh, and scheme-relative are rejected; a clone
 *     must never go over a plaintext transport)
 *   - URLs with embedded credentials (user:pass@)
 *   - Path segments outside `[A-Za-z0-9._-]` — this is what blocks shell metacharacters
 *     (`|`, `;`, `$()`, backticks, spaces, quotes) from reaching `git clone` on the Android
 *     /bin/sh path
 *   - Malformed URLs (missing host, missing path)
 *   - Empty or null input
 *
 * The validation is intentionally strict: it does not attempt to resolve the URL or
 * reach out to GitHub. It only checks structural safety so that downstream callers
 * (e.g., `GitCommandPolicy.isAllowedClone` or a future UI input field) cannot be
 * tricked into accepting a malicious or unexpected host.
 */
object GitUrlValidator {

    private val githubHostPattern = Regex(
        pattern = """^https://github\.com/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+(\.git)?$""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val credentialInUrlPattern = Regex(
        pattern = """[^:@/]+:[^@/]+@""",
    )

    /** Returns true only when [url] is a valid GitHub.com repository URL. */
    fun isValidGitHubUrl(url: String?): Boolean {
        if (url == null || url.isBlank()) return false
        // Reject URLs with embedded credentials (user:pass@)
        if (credentialInUrlPattern.containsMatchIn(url)) return false
        // Must match the GitHub.com host pattern
        if (!githubHostPattern.matches(url)) return false
        // "." and ".." satisfy the segment charset but are not repositories: the HTTP
        // client normalizes them away, so the clone would silently target another path.
        val segments = url.substringAfter("://").substringAfter("/").split('/')
        return segments.none { it == "." || it == ".." }
    }

    /** Characters Windows forbids in a file name; the desktop build runs there too. */
    private val windowsInvalidChars = Regex("[<>:\"|?*]")

    /** Windows device names that cannot be used as a folder name, with or without extension. */
    private val windowsReservedNames: Set<String> =
        setOf("con", "prn", "aux", "nul") + (1..9).flatMap { listOf("com$it", "lpt$it") }

    /**
     * Returns true only when [name] is a safe project folder name.
     *
     * Must stay a single path segment: no `/` or `\`, no `.`/`..` traversal, no leading dot
     * (hidden folders are not project names), no control characters, and nothing Windows
     * cannot turn into a folder (the desktop build also runs there). The remaining
     * character set stays broad on purpose: the projects directory is a plain listing that
     * can hold folders made by a guest shell, while newly created projects are sanitized to
     * `[A-Za-z0-9._-]` by the workspace manager.
     */
    fun isValidProjectName(name: String?): Boolean {
        if (name == null || name.isBlank()) return false
        if (name.startsWith(".")) return false
        if (name.contains('/') || name.contains('\\')) return false
        if (name.any { it.isISOControl() }) return false
        if (windowsInvalidChars.containsMatchIn(name)) return false
        // Windows silently strips trailing dots/spaces, so distinct names would collide.
        if (name.endsWith(".") || name.endsWith(" ")) return false
        // A device name cannot be a folder on Windows even when it has an extension.
        if (name.substringBefore('.').lowercase() in windowsReservedNames) return false
        return true
    }

    /**
     * Returns true only when [path] is an explicit, non-traversing relative path, safe to hand to
     * `git add -- <path>`: not absolute (no leading `/` or `\`, no drive letter), no `..` or
     * empty segments, and never `-`-prefixed so it cannot be mistaken for a flag.
     */
    fun isSafeRelativePath(path: String?): Boolean {
        if (path == null || path.isBlank()) return false
        if (path.any { it == '\u0000' || it == '\n' || it == '\r' }) return false
        if (path.startsWith("/") || path.startsWith("\\") || path.startsWith("-")) return false
        if (path.length >= 3 && path[0].isLetter() && path[1] == ':' && (path[2] == '/' || path[2] == '\\')) {
            return false // Windows drive-absolute path
        }
        val segments = path.split('/', '\\')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return false
        return true
    }
}
