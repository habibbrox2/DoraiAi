package com.dorai.ai.runtime

import com.dorai.ai.SandboxSessions
import com.dorai.ai.sandbox.LinuxSandboxManager
import com.dorai.ai.sandbox.SandboxState

/**
 * Host executor behind [LocalRuntimeProvider] on Android: delegates to the
 * existing per-conversation persistent Proot shell. This is an adapter only —
 * shell lifecycle, PTY, installs and transcripts stay owned by
 * [LinuxSandboxManager]/`PersistentSandboxShell`, untouched.
 *
 * Session affinity is the caller's conversation id ([RuntimeExecutionRequest.sessionId]),
 * matching how chat shells were always keyed; provider selection therefore
 * stays sticky per conversation even though tool instances are rebuilt per call.
 */
class AndroidLocalShellExecutor(
    private val sandboxManager: LinuxSandboxManager,
) : LocalShellExecutor {

    fun isInstalled(): Boolean = sandboxManager.state.value is SandboxState.Ready

    override suspend fun execute(request: RuntimeExecutionRequest): RuntimeExecutionResult {
        if (!isInstalled()) {
            return RuntimeExecutionResult(
                providerId = RuntimeProviderId.LOCAL,
                success = false,
                stderr = "Linux sandbox is not installed. Set it up in Settings > Tools.",
                blockedReason = RuntimeBlockReason.NOT_INSTALLED,
                attemptId = request.attemptId,
            )
        }
        val rendered = LocalShellCommand.render(request)
        val sessionId = request.sessionId.ifBlank { SandboxSessions.DEFAULT }
        val result = sandboxManager.shellFor(sessionId).run(
            command = rendered.wrapped,
            timeoutSeconds = request.timeoutSeconds.toLong().coerceAtLeast(1),
            displayCommand = rendered.display,
        )
        return RuntimeExecutionResult(
            providerId = RuntimeProviderId.LOCAL,
            success = result["success"] as? Boolean ?: false,
            stdout = result["stdout"] as? String ?: "",
            stderr = result["stderr"] as? String ?: "",
            exitCode = (result["exit_code"] as? Number)?.toInt(),
            timedOut = result["timed_out"] as? Boolean ?: false,
            cwd = result["cwd"] as? String,
            attemptId = request.attemptId,
        )
    }
}
