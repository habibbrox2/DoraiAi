package com.dorai.ai.tools

import com.dorai.ai.SandboxSessions
import com.dorai.ai.data.currentConversationIdOrNull
import com.dorai.ai.linux.LinuxDistro
import com.dorai.ai.network.tools.ParameterSchema
import com.dorai.ai.network.tools.Tool
import com.dorai.ai.network.tools.ToolInfo
import com.dorai.ai.network.tools.ToolSchema
import com.dorai.ai.runtime.AndroidLocalShellExecutor
import com.dorai.ai.runtime.LocalRuntimeProvider
import com.dorai.ai.runtime.RuntimeExecutionRequest
import com.dorai.ai.runtime.RuntimeProvider
import com.dorai.ai.sandbox.LinuxSandboxManager
import com.dorai.ai.sandbox.SandboxState
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.tool_execute_shell_command_description
import dorai.composeapp.generated.resources.tool_execute_shell_command_name
import org.koin.java.KoinJavaComponent.inject
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val MAX_TIMEOUT_SECONDS = 60L

/**
 * Built per distro rather than patched afterwards: the package manager and the
 * distro's name appear in several places, and a model that is told "Alpine" and
 * then handed a Debian rootfs wastes turns on `apk` commands that do not exist.
 */
private fun toolDescription(distro: LinuxDistro): String {
    val install = distro.packageManager.installCommand("<package>")
    return """Execute a shell command in a ${distro.displayName} sandbox and return stdout, stderr, exit code, and current working directory. The environment is a full ${distro.displayName} system running via proot. A fresh chat shell starts in /root/projects, the shared DORAI Workspace directory.

Shell session is PERSISTENT across calls within THIS conversation: cwd, exported environment variables, and any in-shell state carry from one call to the next, just like a normal terminal. So "cd /tmp" in one call, then "pwd" in the next, returns "/tmp". You do NOT need to chain "cd dir && command" unless you want directory changes to be one-shot. Other conversations and the in-app Terminal tab each have their own isolated shells; the rootfs and /root are still shared on disk, so files persist across all of them.

Pre-installed: ${distro.basePackages.joinToString(", ")}. Optional bundle (installed from Settings): ${distro.optionalPackages.joinToString(", ")} — that covers remote-server tools ssh, scp, sftp, lftp (FTP/FTPS) and rsync. Use them directly, e.g. "ssh user@host 'remote command'", "sftp user@host", "lftp -c 'open ftp://...; put file'". Authentication state (~/.ssh keys, known_hosts) persists.

For SSH workflows: prefer the ssh_configure_host tool once per remote — it writes ~/.ssh/config so subsequent calls don't have to repeat host/user/port/identity flags. After registering, invoke ssh BY THE ALIAS: `ssh myalias 'cmd'`, `scp file myalias:`, `sftp myalias`. The whole point of the config is to feed the alias; bypassing it with `user@host` discards every setting the tool just wrote.

Note: SSH multiplexing (ControlMaster) is intentionally NOT enabled — Android's kernel-level link() restriction prevents openssh from creating its control socket inside this sandbox. Each ssh call does a full TCP+auth handshake. That is the correct, expected behavior here; do not try to force it back on with -o ControlMaster=auto or by writing your own ControlPath — it will produce a muxserver_listen Permission denied error.

Password-only servers (no key auth): this shell can't answer interactive password prompts directly (no PTY, ssh reads from /dev/tty). Heredoc stdin will NOT deliver a password. Install sshpass once with `${distro.packageManager.installCommand("sshpass")}`, then drive the connection as `sshpass -p '<password>' ssh <alias> '<remote-cmd>'` — or `sshpass -f <password-file> ssh <alias>` to keep the password off the command line. sshpass fakes a PTY internally, which is the only path that actually works.

Workspace rules for Build mode:
- Treat /root/projects as the only workspace root for project source files. Never create or modify project files directly in /root, /tmp, or another location outside /root/projects.
- For a new project, create a dedicated folder such as /root/projects/<project-name> and put every project file inside it. For an existing project, work inside its existing /root/projects/<project-name> folder.
- Use working_dir with the absolute project folder when starting a command for a project; once cd is used in the persistent shell, its working directory remains changed for subsequent calls.
- Keep agent/configuration files in their normal home locations only when they are not part of the user's project.

Limits and behavior:
- Output is capped at 15000 characters per stream; for large output, pipe through head/tail.
- Default timeout: 30s, max: 60s. Long-running interactive commands (e.g. ssh sessions held across messages) work because the shell is persistent — but a SINGLE call still hits the timeout if it doesn't return.
- Fullscreen TUIs (top, htop, vim, less, nano, anything ncurses) WILL NOT WORK — the sandbox has no PTY. Use non-interactive variants: "top -bn1" for a one-shot snapshot, "ps aux" for processes, redirect editor output, etc.
- Set background=true to run a long-lived process detached from the shell (writes to its own session_id). Use manage_process to check on it.
- Set fresh=true to run in a one-shot isolated shell that doesn't share state with the persistent session. Useful when you specifically want isolation; rarely needed.

Install extra packages with: $install

To show a file you produced in /root/projects to the user, call open_file with the path relative to /root (e.g. open_file path="projects/my-app/index.html"). File needs to be self-contained."""
}

/**
 * Provider-backed shell tool (execution-runtime Phase 5/6). The persistent
 * path delegates to the injected [RuntimeProvider] keyed by conversation id;
 * `fresh` one-shot and `background` modes stay on the existing local paths.
 * [com.dorai.ai.data.ToolExecutor] is untouched — this is still just a [Tool]
 * behind the same name/schema.
 */
class ProviderShellCommandTool(
    private val provider: RuntimeProvider,
    private val sandboxManager: LinuxSandboxManager,
) : Tool {

    // The executor's default 30s would cut off the advertised 60s max; the shell enforces the
    // per-call timeout itself and needs a few seconds more to interrupt or reset a hung command.
    override val timeout: Duration = (MAX_TIMEOUT_SECONDS + 10).seconds

    // A getter, not a stored value: the schema is read when tools are advertised,
    // by which point the installed distro is known (and can have changed since).
    override val schema: ToolSchema get() = ToolSchema(
        name = "execute_shell_command",
        description = toolDescription(sandboxManager.distro),
        parameters = mapOf(
            "command" to ParameterSchema("string", "The shell command to execute", true),
            "timeout" to ParameterSchema("integer", "Timeout in seconds (default 30, max 60)", false),
            "working_dir" to ParameterSchema("string", "If set, run the command starting in this directory (cd <dir> && <command>). The cd persists for subsequent calls — same as if the user had run cd themselves.", false),
            "env" to ParameterSchema("object", "Per-command environment variable overrides. Scoped to this call only; does not persist (use 'export' inside the command if you want persistence).", false),
            "background" to ParameterSchema("boolean", "Run detached as a background job. Returns a session_id; use manage_process to check status. Does not share the persistent shell.", false),
            "fresh" to ParameterSchema("boolean", "If true, run in a one-shot isolated shell that does not share state with the persistent session. Default false.", false),
        ),
    )

    @Suppress("UNCHECKED_CAST")
    override suspend fun execute(args: Map<String, Any>): Any {
        val command = args["command"] as? String
            ?: return mapOf("success" to false, "error" to "Command is required")

        if (sandboxManager.state.value !is SandboxState.Ready) {
            return mapOf("success" to false, "error" to "Linux sandbox is not installed. Set it up in Settings > Tools.")
        }

        val timeoutSeconds = ((args["timeout"] as? Number)?.toLong() ?: 30L)
            .coerceIn(1, MAX_TIMEOUT_SECONDS)
        val workingDir = args["working_dir"] as? String

        val envMap = (args["env"] as? Map<String, Any>)
            ?.mapValues { it.value.toString() }
            ?: emptyMap()

        val background = args["background"] as? Boolean ?: false
        if (background) {
            return ProcessManagerTool.processManager.startBackground(
                command,
                timeoutSeconds,
                workingDir ?: "/root/projects",
                envMap,
            )
        }

        val fresh = args["fresh"] as? Boolean ?: false
        if (fresh) {
            val executor = sandboxManager.createProotExecutor()
            return executor.execute(command, timeoutSeconds, workingDir ?: "/root/projects", envMap)
        }

        // Persistent shell path. Each conversation gets its own bash session so
        // state from one chat (cwd, exports, ssh-agent, &-jobs) doesn't leak into
        // another. Tools invoked outside a conversation context fall through to
        // a shared default session.
        val sessionId = currentConversationIdOrNull() ?: SandboxSessions.DEFAULT
        // Env stays a per-command prefix and cd intentionally persists (the
        // executor renders both); the Terminal UI shows the unwrapped command
        // via the provider's display form. Session affinity = conversation id,
        // so per-call tool instances still share one persistent shell.
        val attemptId = UUID.randomUUID().toString()
        val result = provider.execute(
            RuntimeExecutionRequest(
                sessionId = sessionId,
                command = listOf(command),
                workingDir = workingDir ?: ".",
                env = envMap,
                timeoutSeconds = timeoutSeconds.toInt(),
                idempotencyKey = attemptId,
                attemptId = attemptId,
            ),
        )
        val map = mutableMapOf<String, Any>(
            "success" to result.success,
            "stdout" to result.stdout,
            "stderr" to result.stderr,
            "exit_code" to (result.exitCode ?: -1),
            "timed_out" to result.timedOut,
            "cwd" to (result.cwd ?: ""),
        )
        if (result.blockedReason != null) {
            map["error"] = result.stderr.ifBlank { result.blockedReason.name }
        }
        return map
    }
}

/** Per-toolset factory: binds the local runtime provider to the sandbox manager. */
fun createShellCommandTool(sandboxManager: LinuxSandboxManager): ProviderShellCommandTool = ProviderShellCommandTool(
    provider = LocalRuntimeProvider(
        executor = AndroidLocalShellExecutor(sandboxManager),
        installed = { sandboxManager.state.value is SandboxState.Ready },
    ),
    sandboxManager = sandboxManager,
)

object ShellCommandTool : Tool {
    private val sandboxManager: LinuxSandboxManager by inject(LinuxSandboxManager::class.java)

    override val timeout: Duration get() = createShellCommandTool(sandboxManager).timeout

    override val schema: ToolSchema get() = createShellCommandTool(sandboxManager).schema

    override suspend fun execute(args: Map<String, Any>): Any = createShellCommandTool(sandboxManager).execute(args)

    val toolInfo = ToolInfo(
        id = "execute_shell_command",
        name = "Execute Shell Command",
        description = "Execute a shell command in the Linux sandbox",
        nameRes = Res.string.tool_execute_shell_command_name,
        descriptionRes = Res.string.tool_execute_shell_command_description,
        isEnabled = false,
        // Availability follows Settings → Agent → Linux sandbox plus the sandbox being
        // Ready, so a per-tool switch here would read back a setting nothing consults.
        userToggleable = false,
    )
}
