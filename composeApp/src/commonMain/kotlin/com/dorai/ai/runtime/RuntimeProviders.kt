package com.dorai.ai.runtime

/**
 * Result of probing the external prerequisites a cloud provider needs before
 * it may run anything. Probes are injected so platform code (device vault,
 * server-side key check) stays outside commonMain and no credential ever
 * enters this layer. Defaults are fail-closed.
 */
data class CloudRuntimeProbe(
    /** Codespaces: GitHub App/OAuth grant includes Codespaces permission. */
    val permissionGranted: Boolean = false,
    /** Codespaces: an execution transport (SSH/bridge) has been proven end-to-end. */
    val transportProven: Boolean = false,
    /** Server-side execution credential exists (never shipped in the app). */
    val credentialConfigured: Boolean = false,
    /** Included free quota/credits verified from the provider account. */
    val freeQuotaVerified: Boolean = false,
    val quotaExhausted: Boolean = false,
    val capabilities: RuntimeCapabilities = RuntimeCapabilities(
        shell = true,
        fileTransfer = true,
        streaming = true,
        cancellation = true,
        git = true,
    ),
)

fun interface CloudRuntimeProbeSource {
    suspend fun probe(): CloudRuntimeProbe
}

/**
 * GitHub Codespaces provider (primary cloud runtime).
 *
 * Fail-closed by construction: the GitHub token stays in the device vault and
 * is used only against api.github.com from device code; this provider never
 * uploads it anywhere. Until the permission probe and a proven execution
 * transport exist, every operation reports the exact blocker instead of
 * simulating success. See docs/architecture/execution-runtime.md.
 */
class CodespacesRuntimeProvider(
    private val probeSource: CloudRuntimeProbeSource = CloudRuntimeProbeSource { CloudRuntimeProbe() },
) : RuntimeProvider {

    override val providerId: RuntimeProviderId = RuntimeProviderId.CODESPACES

    override suspend fun probe(): RuntimeAvailability {
        val probe = probeSource.probe()
        val block = when {
            !probe.permissionGranted -> RuntimeBlockReason.PERMISSION_MISSING
            !probe.transportProven -> RuntimeBlockReason.TRANSPORT_UNPROVEN
            !probe.freeQuotaVerified -> RuntimeBlockReason.QUOTA_UNVERIFIED
            probe.quotaExhausted -> RuntimeBlockReason.QUOTA_EXHAUSTED
            else -> null
        }
        return RuntimeAvailability(
            providerId = providerId,
            available = block == null,
            blockReason = block,
            capabilities = if (block == null) probe.capabilities else RuntimeCapabilities.NONE,
            freeQuotaVerified = probe.freeQuotaVerified,
            quotaExhausted = probe.quotaExhausted,
        )
    }

    override suspend fun createSession(request: RuntimeSessionRequest): RuntimeSession {
        val availability = probe()
        check(availability.available) {
            "Codespaces unavailable: ${availability.blockReason}"
        }
        // Transport (Phase 3) is not implemented yet; probed availability above
        // requires transportProven, which only a real SSH/bridge proof may set.
        error("Codespaces session creation requires the proven execution transport (not yet wired)")
    }

    override suspend fun terminateSession(sessionId: String) {
        // No session can exist until the transport is wired; nothing to clean up.
    }

    override suspend fun execute(request: RuntimeExecutionRequest): RuntimeExecutionResult {
        val availability = probe()
        val reason = availability.blockReason ?: RuntimeBlockReason.TRANSPORT_UNPROVEN
        return RuntimeExecutionResult.blocked(providerId, reason, request.attemptId)
    }

    override suspend fun uploadFile(sessionId: String, file: RuntimeFile) {
        error("Codespaces file transfer requires the proven execution transport (not yet wired)")
    }

    override suspend fun downloadFile(sessionId: String, relativePath: String): RuntimeFile {
        error("Codespaces file transfer requires the proven execution transport (not yet wired)")
    }
}

/**
 * E2B provider (secondary/fallback cloud runtime).
 *
 * Fail-closed: E2B execution needs a server-side API key and verified free
 * credits. The key must never be embedded in the app; until a server-side
 * credential + credit probe exists, this provider reports the exact blocker
 * and never pretends to run.
 */
class E2BRuntimeProvider(
    private val probeSource: CloudRuntimeProbeSource = CloudRuntimeProbeSource { CloudRuntimeProbe() },
) : RuntimeProvider {

    override val providerId: RuntimeProviderId = RuntimeProviderId.E2B

    override suspend fun probe(): RuntimeAvailability {
        val probe = probeSource.probe()
        val block = when {
            !probe.credentialConfigured -> RuntimeBlockReason.CREDENTIALS_UNAVAILABLE
            !probe.freeQuotaVerified -> RuntimeBlockReason.CREDITS_UNVERIFIED
            probe.quotaExhausted -> RuntimeBlockReason.QUOTA_EXHAUSTED
            else -> null
        }
        return RuntimeAvailability(
            providerId = providerId,
            available = block == null,
            blockReason = block,
            capabilities = if (block == null) probe.capabilities else RuntimeCapabilities.NONE,
            freeQuotaVerified = probe.freeQuotaVerified,
            quotaExhausted = probe.quotaExhausted,
        )
    }

    override suspend fun createSession(request: RuntimeSessionRequest): RuntimeSession {
        val availability = probe()
        check(availability.available) {
            "E2B unavailable: ${availability.blockReason}"
        }
        error("E2B session creation is not wired yet (requires the official SDK integration)")
    }

    override suspend fun terminateSession(sessionId: String) {
        // No session can exist until the SDK integration lands; nothing to clean up.
    }

    override suspend fun execute(request: RuntimeExecutionRequest): RuntimeExecutionResult {
        val availability = probe()
        val reason = availability.blockReason ?: RuntimeBlockReason.CREDENTIALS_UNAVAILABLE
        return RuntimeExecutionResult.blocked(providerId, reason, request.attemptId)
    }

    override suspend fun uploadFile(sessionId: String, file: RuntimeFile) {
        error("E2B file transfer is not wired yet (requires the official SDK integration)")
    }

    override suspend fun downloadFile(sessionId: String, relativePath: String): RuntimeFile {
        error("E2B file transfer is not wired yet (requires the official SDK integration)")
    }
}

/**
 * Host-side local execution seam. Android wires this to the existing
 * Debian/Proot stack (`PersistentSandboxShell`/`ProotExecutor` via
 * `LinuxSandboxManager`) in a follow-up; it must not replace that code.
 */
fun interface LocalShellExecutor {
    suspend fun execute(request: RuntimeExecutionRequest): RuntimeExecutionResult
}

/**
 * Renders a provider execution request into the persistent-shell command line:
 * display form (what the user asked for) plus the wrapped form (cd/env prefix).
 * A single-argv-element command is already a shell string and passes through
 * verbatim; multi-element argv is single-quoted per element.
 */
object LocalShellCommand {

    data class Rendered(val wrapped: String, val display: String)

    private val envKeyPattern = Regex("^[a-zA-Z_][a-zA-Z0-9_]*$")

    fun render(request: RuntimeExecutionRequest): Rendered {
        val display = if (request.command.size == 1) {
            request.command.first()
        } else {
            request.command.joinToString(" ") { shellSingleQuote(it) }
        }
        val prefix = buildString {
            if (request.workingDir.isNotBlank() && request.workingDir != ".") {
                append("cd ").append(shellSingleQuote(request.workingDir)).append(" && ")
            }
            request.env.forEach { (key, value) ->
                if (envKeyPattern.matches(key)) {
                    append(key).append('=').append(shellSingleQuote(value)).append(' ')
                }
            }
        }
        val wrapped = if (prefix.isEmpty()) display else "$prefix$display"
        return Rendered(wrapped = wrapped, display = display)
    }

    internal fun shellSingleQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}

/**
 * Local Debian/Proot provider (third runtime / offline fallback).
 *
 * Adapter around the existing local stack: unavailable until a host executor
 * is wired and reports the runtime installed. Execution failures from the
 * host executor pass through untouched; unwired execution is typed-blocked.
 */
class LocalRuntimeProvider(
    private val executor: LocalShellExecutor? = null,
    private val installed: () -> Boolean = { false },
    private val capabilities: RuntimeCapabilities = RuntimeCapabilities(
        shell = true,
        interactivePty = true,
        fileTransfer = true,
        streaming = true,
        cancellation = true,
        git = true,
        persistence = true,
    ),
) : RuntimeProvider {

    override val providerId: RuntimeProviderId = RuntimeProviderId.LOCAL

    override suspend fun probe(): RuntimeAvailability {
        val available = executor != null && installed()
        return RuntimeAvailability(
            providerId = providerId,
            available = available,
            blockReason = if (available) null else RuntimeBlockReason.NOT_INSTALLED,
            capabilities = if (available) capabilities else RuntimeCapabilities.NONE,
            freeQuotaVerified = true,
        )
    }

    override suspend fun createSession(request: RuntimeSessionRequest): RuntimeSession {
        check(executor != null && installed()) { "Local runtime not installed or not wired" }
        return RuntimeSession(
            providerId = providerId,
            providerSessionId = "local:${request.projectId}",
            projectId = request.projectId,
        )
    }

    override suspend fun terminateSession(sessionId: String) {
        // Existing persistent shells are owned by LinuxSandboxManager and
        // reaped by its idle/leave-project lifecycle; nothing here owns them.
    }

    override suspend fun execute(request: RuntimeExecutionRequest): RuntimeExecutionResult {
        val host = executor
        if (host == null || !installed()) {
            return RuntimeExecutionResult.blocked(
                providerId,
                RuntimeBlockReason.NOT_INSTALLED,
                request.attemptId,
            )
        }
        return host.execute(request)
    }

    override suspend fun uploadFile(sessionId: String, file: RuntimeFile) {
        error("Local file transfer goes through the existing workspace file browser (not yet adapted)")
    }

    override suspend fun downloadFile(sessionId: String, relativePath: String): RuntimeFile {
        error("Local file transfer goes through the existing workspace file browser (not yet adapted)")
    }
}
