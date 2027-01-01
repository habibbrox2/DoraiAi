# Execution Runtime — Codespaces → E2B → Local (automatic, backend-only)

**Status:** Proposed (Phase 0 audit + Phase 1/2 foundation merged in #296,
Phase 5 Android local wiring merged in #296; Codespaces transport PoC proven
from desktop gh CLI 2026-12-20 — Android transport, E2B SDK, and agent
routing to cloud providers still pending)

**Last verified:** 2026-12-20

This document is the execution-runtime design. It is *not*
[`dorai-cloud-runtime.md`](dorai-cloud-runtime.md) — that doc covers the
proposed Firebase/Supabase sync façade and is unrelated to code execution.

## Decision

Execution routing is fully automatic and backend-only. Priority:

1. **GitHub Codespaces** — primary cloud runtime
2. **E2B** — fallback cloud runtime
3. **Local Debian/Proot** — third runtime / offline fallback

There is **no runtime selector, settings screen, or session-management UI**,
and none may be added. Existing workspace surfaces keep showing terminal
output, progress, and task results as they do today.

## Repository audit (verified against source, 2026-12-20)

| Area | Current state |
| --- | --- |
| Agent execution | `ToolExecutor` (commonMain) dispatches `Tool`s per call with timeout + `ConversationIdElement`; cancellation rethrows. The agent shell path is `ShellCommandTool` → `LinuxSandboxManager`/`PersistentSandboxShell` (Android, per-conversation persistent bash) or `ProcessBuilder` (Desktop). `WorkspaceController` has **no** generic command execution. |
| Workspace contract | `WorkspaceController` (commonMain expect) + `SandboxController : FileBrowserSource` (closest existing runtime-like contract: `executeCommand{,Streaming}`, `CommandHandle{cancel,awaitExit,…}`). `NoOp` actuals on iOS/Wasm. |
| GitHub auth | Device Flow GitHub App, documented permissions **Contents: Read-only + Pull requests: Read-only**; tokens only in the encrypted device vault (`GitHubTokenVault`), sent only as `Authorization: Bearer` to `api.github.com` by device code. No client secret. (Note: code also has an OAuth-code flow preferring scope `read:user repo` — to reconcile before any Codespaces grant.) |
| GitHub API client | `WorkspaceApiClient`: `https://api.github.com`, API version `2026-03-10`, token read from vault per request, no refresh/retry. |
| Cloud backend | Cloudflare Worker (`cloud/dorai-cloud-api`): `/v1` convention, Firebase/Supabase JWT verified before routing, user id from token only. Bindings: Workers AI, KV, D1, Vectorize, Queue **producer only**; R2 commented out. KV/blob routes use per-user key prefixes with traversal validation; covered by the Worker Vitest/Miniflare suite (`cloud/dorai-cloud-api/tests`). |
| Persistence | Single SQLDelight schema (v1, no `.sqm` yet); runtime metadata belongs in JSON-blob fields (e.g. `shellTranscriptJson`) unless a structural change ships numbered migrations (`verifyMigrations` enforced). |
| DI | Single Koin module (`AppModule.kt`); controllers are `single<Interface> { createX() }` expect/actuals. |

## Feasibility gates (must pass before cloud execution is enabled)

1. **GitHub permission (manual owner action).** Codespaces lifecycle needs
   Codespaces permissions (`codespace` scope / Codespaces write + lifecycle
   admin) that the registered GitHub App does not currently have. Do not
   silently change the App, create a second App, or widen OAuth scope
   without owner approval. Until granted, the Codespaces provider probes
   `PERMISSION_MISSING` and stays off.
2. **Execution transport (PoC proven from desktop gh CLI, 2026-12-20; Android
   transport still unproven).** After the owner granted the `codespace`
   scope (`gh auth refresh -h github.com -s codespace`), a minimal PoC
   codespace (`dorai-runtime-poc`, `basicLinux32gb`, repo `.devcontainer`)
   was created and verified end-to-end from the Windows desktop via
   `gh codespace ssh`/`cp`: harmless command output (`echo`, `uname -sr`,
   `pwd`), stdout/stderr separation with remote exit codes surfaced as
   `shell closed: exit status <n>` (gh maps them to process exit 1 — an
   exact-exit-code adapter should use `gh codespace ssh --config` + system
   OpenSSH), cancellation (killing the local gh/ssh client terminated the
   remote `sleep 120`), and a file round-trip with matching SHA-256.
   Provisioning took ~16 minutes (devcontainer feature image build:
   Node 22, Java 21, PHP 8.3, GitHub CLI). The codespace was stopped after
   the PoC (storage retained, 72h retention). **Not yet proven:** the same
   transport from the Android Proot client (needs OpenSSH + token handling
   inside the sandbox, with the token still device-vault-only), which is
   why the provider probe remains fail-closed in-app. The Codespaces REST API manages
   lifecycle; it is not an arbitrary-command API. A secure transport must be
   proven end-to-end first: create/reuse → connect (GitHub CLI SSH or an
   authenticated runtime bridge; short-lived per-task credentials, replay
   protection, no public unauthenticated endpoint) → run harmless command →
   capture stdout/stderr/exit code → cancel long-running command →
   upload/download a file → reconnect → stop. `TRANSPORT_UNPROVEN` blocks
   routing until this exists. The device (which holds the vault token) must
   drive the Codespaces API itself; the Worker may only orchestrate
   metadata/policy/events and must never receive the GitHub token.
3. **Free-quota verification (fail-closed).** Codespaces included usage
   applies to personal Free accounts (not organization-owned); E2B Hobby
   credits are finite one-time credits billed per second. `RuntimeQuotaPolicy`
   allows cloud execution only when free quota/credits are *verified* and
   not exhausted. Unknown ⇒ blocked. No auto-upgrade, spending-limit change,
   or payment-method setup, ever.

## Implemented foundation (Phase 1–2)

Package `composeApp/src/commonMain/kotlin/com/dorai/ai/runtime/`:

- `RuntimeModels.kt` — `RuntimeProvider` contract, `RuntimeProviderId`
  (`CODESPACES`/`E2B`/`LOCAL`), `RuntimeCapabilities`/`RuntimeRequirements`,
  `RuntimeAvailability` with typed `RuntimeBlockReason`s, execution
  request/result with idempotency key + attempt id, versioned
  `RuntimeEvent`s with monotonic sequencing, `RuntimeProviderRegistry`.
- `RuntimeAutoSelector` — deterministic priority routing; first available +
  capable + quota-verified provider wins, others are skipped with reasons.
- `RuntimeQuotaPolicy` — zero-paid guard (cloud needs verified, non-exhausted
  free quota; local exempt).
- `RuntimeSync.kt` — `RuntimePathSafety` (rejects traversal/absolute/drive
  paths; excludes `.env*`, credentials, private keys) and
  `RuntimeSyncPlanner` (hash-based upload/download/unchanged plan;
  divergent files are **conflicts**, never silent overwrites).
- `RuntimeProviders.kt` — `CodespacesRuntimeProvider` and
  `E2BRuntimeProvider` are **fail-closed**: injected probes default to
  `PERMISSION_MISSING` / `CREDENTIALS_UNAVAILABLE`, and `execute()` returns
  typed blocked results instead of simulating success. `LocalRuntimeProvider`
  adapts an injected host executor around the existing Proot stack; unwired
  it reports `NOT_INSTALLED`.

Phase 5/6 (Android, 2026-12-20): `AndroidLocalShellExecutor` delegates to the
existing per-conversation `PersistentSandboxShell`; the Android
`ShellCommandTool` is now a provider-backed class behind a
`createShellCommandTool(sandboxManager)` factory (the legacy `object`
delegates to it for compatibility), with `ToolExecutor` untouched. Desktop
keeps its own host `ShellCommandTool` until a desktop factory lands.

## Remaining phases

| Phase | Work | Blocker |
| --- | --- | --- |
| 3 Codespaces | Permission probe via device vault + GitHub API; SSH/bridge proof-of-concept; lifecycle (find/create/start/stop), execution, file transfer | Manual GitHub App permission grant + transport PoC |
| 4 E2B | Official SDK integration behind server-side credential; credit probe | Server-side API key provisioning (never in app) |
| 5 Local | Wire `LocalShellExecutor` to `PersistentSandboxShell`/`ProotExecutor` | **Done for the persistent path** (2026-12-20): `AndroidLocalShellExecutor` + `createShellCommandTool` factory; `fresh` one-shot and `background` modes stay on their existing local paths |
| 6 Agent integration | Provider-backed shell tool factory, sticky per-conversation selection, cancellation → remote kill mapping | **Android persistent path done** (provider-backed tool, session = conversation id); desktop factory and remote transports pending Phases 3–4 |
| 7 Backend/persistence | Only if justified: `/v1/runtime/*` metadata endpoints on the Worker (JWT-scoped, metadata only), D1 tables with ownership + idempotency | Worker must never become a shell executor or hold GitHub tokens |
| 8–10 | Security hardening (concurrent with all phases), contract/integration/E2E tests, docs | Opt-in, budget-protected cloud tests only |

## Security invariants

- GitHub tokens stay in the encrypted device vault; never in prompts, argv,
  env, logs, project files, the Worker, E2B, or a Codespace.
- E2B API keys live server-side only; never shipped in the app.
- Model-generated commands are untrusted: structured argv, validated working
  directories, no path traversal/symlink escape, output caps, timeouts,
  cancellation propagation.
- No permission bypass: routing does not weaken `ToolPermissionManager` or
  maintainer gates; unknown execution outcomes are reconciled before any
  retry — non-idempotent commands are never duplicated.
- No automatic commits/pushes to user repositories; synchronization never
  overwrites conflicting or newer local changes silently.
