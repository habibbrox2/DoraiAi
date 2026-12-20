package com.dorai.ai.runtime

/**
 * Backend-only execution-runtime models.
 *
 * Priority is fixed by product decision: GitHub Codespaces (primary cloud),
 * E2B (fallback cloud), existing local Debian/Proot (third / offline).
 * No runtime selection is ever exposed in UI; an automatic controller picks
 * the first provider that is available, capable, and free-quota-verified.
 * See docs/architecture/execution-runtime.md.
 */
enum class RuntimeProviderId {
    CODESPACES,
    E2B,
    LOCAL,
}

/** Why a provider cannot serve an execution. Surfaced in task errors, never in runtime UI. */
enum class RuntimeBlockReason {
    PERMISSION_MISSING,
    TRANSPORT_UNPROVEN,
    CREDENTIALS_UNAVAILABLE,
    QUOTA_UNVERIFIED,
    QUOTA_EXHAUSTED,
    CREDITS_UNVERIFIED,
    NOT_INSTALLED,
    UNAVAILABLE,
    UNSUPPORTED_CAPABILITY,
}

/**
 * Verified capabilities of a runtime. A provider must never advertise a
 * capability that has not been proven end-to-end on that provider.
 */
data class RuntimeCapabilities(
    val shell: Boolean = false,
    val interactivePty: Boolean = false,
    val fileTransfer: Boolean = false,
    val streaming: Boolean = false,
    val cancellation: Boolean = false,
    val git: Boolean = false,
    val persistence: Boolean = false,
    val reconnection: Boolean = false,
) {
    fun satisfies(requirements: RuntimeRequirements): Boolean = (!requirements.shell || shell) &&
        (!requirements.interactivePty || interactivePty) &&
        (!requirements.fileTransfer || fileTransfer) &&
        (!requirements.streaming || streaming) &&
        (!requirements.cancellation || cancellation) &&
        (!requirements.git || git)

    companion object {
        val NONE = RuntimeCapabilities()
    }
}

/** What a task needs from a runtime before routing. */
data class RuntimeRequirements(
    val shell: Boolean = true,
    val interactivePty: Boolean = false,
    val fileTransfer: Boolean = false,
    val streaming: Boolean = false,
    val cancellation: Boolean = true,
    val git: Boolean = false,
)

data class RuntimeSessionRequest(
    val projectId: String,
    val repositoryFullName: String? = null,
    val branch: String? = null,
    val requirements: RuntimeRequirements = RuntimeRequirements(),
)

data class RuntimeSession(
    val providerId: RuntimeProviderId,
    val providerSessionId: String,
    val projectId: String,
)

/**
 * One execution attempt. [idempotencyKey] + [attemptId] let the router refuse
 * to blindly re-run a non-idempotent command after an uncertain failure.
 */
data class RuntimeExecutionRequest(
    val sessionId: String,
    val command: List<String>,
    val workingDir: String = ".",
    val env: Map<String, String> = emptyMap(),
    val timeoutSeconds: Int = 120,
    val idempotencyKey: String,
    val attemptId: String,
)

data class RuntimeExecutionResult(
    val providerId: RuntimeProviderId,
    val success: Boolean,
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int? = null,
    val timedOut: Boolean = false,
    val cancelled: Boolean = false,
    val cwd: String? = null,
    val blockedReason: RuntimeBlockReason? = null,
    val attemptId: String = "",
) {
    companion object {
        fun blocked(
            providerId: RuntimeProviderId,
            reason: RuntimeBlockReason,
            attemptId: String = "",
        ): RuntimeExecutionResult = RuntimeExecutionResult(
            providerId = providerId,
            success = false,
            blockedReason = reason,
            attemptId = attemptId,
        )
    }
}

data class RuntimeFile(
    val relativePath: String,
    val bytes: ByteArray,
)

/** Snapshot of one provider at routing time. `available` is the only success signal. */
data class RuntimeAvailability(
    val providerId: RuntimeProviderId,
    val available: Boolean,
    val blockReason: RuntimeBlockReason? = null,
    val capabilities: RuntimeCapabilities = RuntimeCapabilities.NONE,
    /** Cloud execution is billable-risk unless the included free quota is verified. */
    val freeQuotaVerified: Boolean = false,
    val quotaExhausted: Boolean = false,
)

/**
 * The single internal contract every runtime provider implements.
 * Unsupported operations must return a typed blocked/unsupported result —
 * they must never be faked.
 */
interface RuntimeProvider {
    val providerId: RuntimeProviderId

    suspend fun probe(): RuntimeAvailability

    suspend fun createSession(request: RuntimeSessionRequest): RuntimeSession

    suspend fun terminateSession(sessionId: String)

    suspend fun execute(request: RuntimeExecutionRequest): RuntimeExecutionResult

    suspend fun uploadFile(sessionId: String, file: RuntimeFile)

    suspend fun downloadFile(sessionId: String, relativePath: String): RuntimeFile
}

/** Deterministic routing outcome. */
sealed interface RuntimeSelection {
    data class Selected(val providerId: RuntimeProviderId) : RuntimeSelection

    /** Every provider was skipped; reasons are per-provider for the task error surface. */
    data class Blocked(val reasons: Map<RuntimeProviderId, RuntimeBlockReason>) : RuntimeSelection
}

/**
 * Zero-paid billing guard. Cloud runtimes may only run when the included
 * free quota has been verified and is not exhausted; unknown quota state
 * fails closed. Local execution is not billable and is exempt.
 */
object RuntimeQuotaPolicy {
    fun blockReason(availability: RuntimeAvailability): RuntimeBlockReason? {
        if (!availability.available) return availability.blockReason ?: RuntimeBlockReason.UNAVAILABLE
        if (availability.providerId == RuntimeProviderId.LOCAL) return null
        return when {
            availability.quotaExhausted -> RuntimeBlockReason.QUOTA_EXHAUSTED
            !availability.freeQuotaVerified -> RuntimeBlockReason.QUOTA_UNVERIFIED
            else -> null
        }
    }

    fun allowsCloud(availability: RuntimeAvailability): Boolean = availability.providerId == RuntimeProviderId.LOCAL || blockReason(availability) == null
}

/**
 * Deterministic automatic routing: Codespaces, then E2B, then Local.
 * The first provider that is available, satisfies the requirements, and
 * passes the zero-paid quota policy wins; everything else is skipped with a reason.
 */
object RuntimeAutoSelector {
    val priorityOrder: List<RuntimeProviderId> = listOf(
        RuntimeProviderId.CODESPACES,
        RuntimeProviderId.E2B,
        RuntimeProviderId.LOCAL,
    )

    fun select(
        availabilities: List<RuntimeAvailability>,
        requirements: RuntimeRequirements = RuntimeRequirements(),
    ): RuntimeSelection {
        val byId = availabilities.associateBy { it.providerId }
        val reasons = linkedMapOf<RuntimeProviderId, RuntimeBlockReason>()
        for (id in priorityOrder) {
            val availability = byId[id]
            if (availability == null) {
                reasons[id] = RuntimeBlockReason.UNAVAILABLE
                continue
            }
            val quotaBlock = RuntimeQuotaPolicy.blockReason(availability)
            if (quotaBlock != null) {
                reasons[id] = quotaBlock
                continue
            }
            if (!availability.capabilities.satisfies(requirements)) {
                reasons[id] = RuntimeBlockReason.UNSUPPORTED_CAPABILITY
                continue
            }
            return RuntimeSelection.Selected(id)
        }
        return RuntimeSelection.Blocked(reasons)
    }
}

class RuntimeProviderRegistry(
    providers: List<RuntimeProvider>,
) {
    private val byId: Map<RuntimeProviderId, RuntimeProvider> = providers.associateBy { it.providerId }

    fun provider(id: RuntimeProviderId): RuntimeProvider? = byId[id]

    fun providersInPriorityOrder(): List<RuntimeProvider> = RuntimeAutoSelector.priorityOrder.mapNotNull { byId[it] }

    suspend fun probeAll(): List<RuntimeAvailability> = providersInPriorityOrder().map { it.probe() }

    suspend fun select(requirements: RuntimeRequirements = RuntimeRequirements()): RuntimeSelection = RuntimeAutoSelector.select(probeAll(), requirements)
}

/** Typed runtime event types carried to the existing task/terminal surfaces. */
enum class RuntimeEventType {
    SESSION_CREATED,
    SESSION_READY,
    SESSION_FAILED,
    TASK_STARTED,
    TASK_PROGRESS,
    AGENT_OUTPUT,
    FILE_CHANGED,
    SYNC_STARTED,
    SYNC_COMPLETED,
    APPROVAL_REQUIRED,
    TASK_COMPLETED,
    TASK_FAILED,
    TASK_CANCELLED,
    SESSION_STOPPING,
    SESSION_STOPPED,
    SESSION_TERMINATED,
}

data class RuntimeEvent(
    val id: String,
    val sessionId: String,
    val taskId: String?,
    val sequence: Long,
    val version: Int = 1,
    val timestampMs: Long,
    val providerId: RuntimeProviderId,
    val type: RuntimeEventType,
    /** Sanitized payload only — never credentials or raw terminal dumps. */
    val payload: String = "",
)

/** Assigns monotonic per-session sequence numbers and unique event ids. */
class RuntimeEventSequencer(
    private val clockMs: () -> Long,
) {
    private var sequence: Long = 0

    @Synchronized
    fun next(
        providerId: RuntimeProviderId,
        sessionId: String,
        taskId: String?,
        type: RuntimeEventType,
        payload: String = "",
    ): RuntimeEvent {
        sequence += 1
        return RuntimeEvent(
            id = "evt-$sequence",
            sessionId = sessionId,
            taskId = taskId,
            sequence = sequence,
            timestampMs = clockMs(),
            providerId = providerId,
            type = type,
            payload = payload,
        )
    }
}
