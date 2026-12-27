# Workspace Integration

**Last verified:** 2026-12-27 (multi-installation repo listing: repositories are merged across all installations and PR permission checks use the selected repo's owning installation; zero-installation refresh no longer loops; expired tokens retry refresh once, then reset to NotConnected with a reconnect prompt)

DORAI AI can connect to source repositories through a GitHub App using the **Device Flow** and browse the repositories an installation can see — read-only. The Workspace integration is local-first: authentication, token custody, repository browsing, cloning and git operations all happen on the device. The OAuth authorization-code (web) flow is not used: the app ships no client secret and has no callback that delivers the authorization code, so `connect()` always starts the Device Flow.

> **Status: read-only P0 integration.** Clone/sync/status are functional on both Android (guest/proot git) and Desktop (host Git CLI via `DesktopWorkspaceController`). Write operations (`git add` / `commit` / `push`, pull-request creation) are implemented behind a default-off maintainer opt-in (`writeOperationsEnabled`), are not reachable from any UI yet. Note: the original "every write requires explicit user approval" design was retired 2026-11-13 — approval is now MCP-only, so the gate is the maintainer opt-in plus the hard tool constraints; the `confirmToolExecution` flow no longer fires for these tools.

## GitHub App pre-flight (required, manual)

No client secret exists for this integration — the GitHub App is registered with **Device Flow only**:

- App name: `DORAI AI GitHub`, owner `habibbrox2`, no webhook, no callback URL, webhooks disabled.
- Installation scope: any GitHub account or organization; repository permissions **`Contents: Read-only`** (plus `Pull requests: Read-only`), `Metadata` implicit. The owner can restrict access to selected repositories by installing with "Only select repositories" for least privilege.
- `client_id` is supplied at build time and is never committed. The Gradle build resolves it from `-Pdorai.github.clientId=...` or the `DORAI_GITHUB_CLIENT_ID` environment variable (CI fills the variable from the `DORAI_GITHUB_CLIENT_ID` repository secret) and generates the commonMain constant `GitHubBuildConfig.clientId`; `GitHubAppConfig.clientId` reads that constant. **When the build supplies no value the generated constant is `null`**, so the source tree carries no client ID and the integration fails closed (see "Fail-closed guarantees" below). Maintainers should supply the value through the build (a local `~/.gradle/gradle.properties` entry or the CI secret), never by editing `GitHubAppConfig.kt` or the generated file.

Phase 0 registration is a manual owner step and is **not** part of the codebase. Phase 4 (write operations) additionally requires `Pull requests: Write` on the App registration.

## Settings

**Settings → Workspace** (dedicated category, icon: code) — visible on all platforms, but the integration itself is supported on **Android and desktop only**. iOS and Web render a "Workspace integration is available on Android and desktop only" notice.

The screen opens with a **hero card**: the GitHub mark, a headline that states the current state
(not a second "GitHub" title — the category chip already names it), a status badge
(Not connected / Waiting for authorization / Connected / Connection failed), the description, and the
one action that changes the state (**Connect to Workspace** or **Disconnect**). Below it sit the error
card, the waiting-for-authorization card, the installations and the repository list.

The screen has two states:

### Not connected

- "Connect to Workspace" button starts the Device Flow: `POST https://github.com/login/device/code` → while waiting, the screen shows the user code with a copy button, the verification URI with an "Open GitHub" button that launches the browser, and a Cancel button (`cancelDeviceFlow()`). Errors render as a localized card with a Retry button (`retry()`); the build-time `MissingClientId` configuration error carries no Retry, because retrying repeats the same configuration error without any network attempt.
- The app polls `POST /login/oauth/access_token` with `grant_type=device_code` and the OAuth `device_code` (never the user-facing `user_code`), honoring `authorization_pending` (keep polling), `slow_down` (interval + 5s), `expired_token` (stop and surface error), `access_denied`, `device_flow_disabled`, and `bad_refresh_token`.
- On success the tokens are stored in the platform vault and `vault.isConnected()` is verified; a persist mismatch surfaces `Error("token could not be saved")`, never a fake Connected state.
- The consent happens in a browser, so the app is in the background when it completes: a notification ("Workspace connected — return to DORAI AI to browse your repositories") tells the user it worked. Tapping it opens the app on the Workspace settings through the `dorai://workspace/done` deep link (`DeepLinks.WORKSPACE_RETURN_URI`).

### Connected

- Shows the connection status; the connect button is replaced by a **Disconnect** button that clears the vault after a confirmation dialog.
- The account's installations (`GET /user/installations`) are listed and rendered (account name + type), followed by their repositories (`GET /user/installations/{installation_id}/repositories`) — read-only list from the **first installation** in v1; a Refresh button re-fetches (falls back to installations when none is loaded).
- The repository list's empty copy follows the connection state: connected-but-empty points at the missing GitHub App installation, not-connected invites the user to connect, and a failed connection points at Retry — an error state never reads as "no repositories found".
- **Refresh failures never destroy a valid session.** A missing/expired token (401) triggers one refresh-token retry; if that fails, the vault is cleared and the connection resets to NotConnected with a localized expired-session message and a dedicated **Reconnect to Workspace** CTA so the user can reconnect. Rate limits and transient network failures keep `Connected` and surface a dismissible banner instead of flipping to `Error`.
- The authenticated user's `login` (`GET /user`) is fetched best-effort on connect and shown as "Signed in as …".
- **Disconnect** clears the vault after a confirmation dialog.
- Clone/sync failures render localized messages (git enum names → localized strings), never raw `error.toString()` leakage.
- **Clone** is visible only after a repository is selected. Confirming the dialog clones into `projects/<projectName>` with `--depth=1` and stamps `lastSync` (local date-time formatting); `projectName` is validated by `GitUrlValidator.isValidProjectName` (no traversal, no slashes, no leading dot) before any guest call. On failure `cloneState` becomes `Failure` and the repository selection is rolled back.
- **Refresh status**, **Sync**, commit and push run against the folder actually cloned (`projectName`), not the repository name: the clone dialog lets the user rename the folder, and using the repository name afterwards silently targeted a different (usually missing) directory.
- **Refresh status** and **Sync** buttons run `git status` and `git fetch --prune` + `git pull --ff-only --quiet` for the selected project; failures are recorded as a human-readable `lastError`.

## Fail-closed guarantees (2026-11-14)

- No client ID is checked in (`GitHubAppConfig.clientId` reads the generated `WorkspaceBuildConfig.clientId`, which is `null` unless the build supplies one). Until a build-time client ID is supplied, `connect()` returns `MissingClientId` before any network I/O and a `Connected` state cannot be entered.
- Device-token polling submits the OAuth `device_code` (never the user-facing `user_code`), so GitHub cannot answer `incorrect_device_code` forever; the `user_code` is display-only.
- Vault writes are verified after `store()` — a throwing or silently no-op vault surfaces `Error("token could not be saved")`, never a fake `Connected`.
- `GitUrlValidator.isValidGitHubUrl` is https-only with `[A-Za-z0-9._-]` path segments (this is what keeps shell metacharacters off the Android `/bin/sh` clone path, which also quotes the URL).
- The desktop credential broker emits credentials only when git requests host `github.com`; any other host (repo `insteadOf` redirects, proxies) gets silence.
- A token that exists in the vault is the source of truth for "refresh can run" — recoverable refresh failures (rate limit, transient network) keep `Connected` with a dismissible banner; a 401 retries once with the stored refresh token, and if refresh fails the vault is cleared and the connection returns to `NotConnected` with a reconnect prompt.

## Platform support

| Platform | Token vault | Git CLI | Clone/sync | Notes |
|---|---|---|---|---|
| Android | EncryptedSharedPreferences (`dorai_workspace_vault_v1`, dedicated file) | Guest/proot Debian one-shot executors via `WorkspaceEnvironmentManager` | **Working** | Clone/status/log/fetch/pull executed inside the guest for `/root/projects/<project>` |
| Desktop (Windows/macOS/Linux) | Dedicated AES-256-GCM file under `~/.dorai` (`workspace-vault.aes` + owner-only `workspace-vault.key`) | `DesktopGitCommandRunner` + `GitExecutableLocator` + credential broker | **Working** | Clone/status/log/fetch/pull executed on host Git CLI via `DesktopWorkspaceController` |
| iOS | Keychain (`com.dorai.ai.github.vault`, `KeychainSettings`) | none | Not supported | Section shows the "not supported" notice |
| Web (WasmJs) | no-op vault | none | Not supported | Section shows the "not supported" notice |

## Security model

- **Tokens never leave the device and never reach tools, logs, crash reports, tool arguments or the agent timeline.** All GitHub API calls send `Authorization: Bearer <token>` only; the global Ktor request logger (`HttpLogSanitizer`) redacts the `Authorization` header before any log output, and the redaction tests pin GitHub token literals (`ghp_`, `ghu_`, `ghs_`, `github_pat_`).
- **Vaults are dedicated files**: Android `dorai_workspace_vault_v1` (never shares keys with provider prefs), desktop `workspace-vault.aes`/`workspace-vault.key` with owner-only permissions.
- **Git credential broker**: network git operations use an ephemeral helper (owner-only temp dir, deleted after each command) which answers the username/password challenge from a sidecar token file — the token never appears in argv, env or shell echo. The helper parses git's stdin and emits credentials only when the requested host is exactly `github.com`; for any other host it exits silently, so repo `insteadOf`/proxy redirects cannot siphon the token. Both the desktop and Android helper scripts enforce the host check, and each `release()` deletes only the files created by its own call (concurrent git commands have separate helper/token pairs). Desktop git runs through `GitCommandRunner`/`GitCredentialBroker` for clone/fetch/pull/push. The Android guest has no guest-visible helper today (host `cacheDir` is not mounted into proot), so anonymous reads work for public repositories but **authenticated git operations on Android are not wired** (e.g. push, private-repo clone) — Phase 0 + guest credential plumbing must land first.
- **Fail-closed policy**: `GitCommandPolicy` allows only read-only subcommands and rejects dangerous flags (`--force`, `--hard`, `--delete`, `--prune`, `--mirror`, `--no-ff`, plus destructive/linkable aliases) everywhere, with exact `-C`-prefix handling and abbreviated-long-option rejection. `WorkspaceEnvironmentManager` additionally validates project names and relative paths on every git call.
- **Write operations are gated twice**: `WorkspaceIntegrationState.writeOperationsEnabled` defaults to `false` and is flipped only by an explicit maintainer opt-in; the tool constraints remain (`git push` accepts only `git push origin HEAD` with no force/mirror/set-upstream, `git commit` requires exactly `-m <msg>` with a 1..200-char single-line message, and `git add` requires explicit relative paths (never `.` or `:/`)). The historical "OTHER/ASK-ALWAYS, scoped to the repository fullName" approval classification was retired 2026-11-13 when approvals became MCP-only — if that changes again, expect GitHub write tools to prompt like any MCP tool. No UI exposes the write actions yet.
- `HttpLogSanitizer` does not change behavior for non-GitHub traffic.

## Known limitations

- The device-flow screen waits indefinitely while the token is pending — there is no countdown/UX for expiry beyond the terminal `expired_token` error state.
- iOS and Web platforms have no Git CLI runner implementations (the Workspace integration is disabled on these targets).
- `Pull requests: Read-only` keeps PR creation disabled until `writeOperationsEnabled` and the App is re-registered with `Pull requests: Write`.
- Repositories are merged across all connected installations in v1; there is no installation-picker UI yet (repository selection is by full name).
- Foreground refresh only; no background polling in v1 — the device-flow wait is cancelled when the tab leaves composition.

## Key Files

| File | Purpose |
|---|---|
| `composeApp/build.gradle.kts` | Generates `GitHubBuildConfig.kt` with the build-time client id (Gradle property `dorai.github.clientId` or `DORAI_GITHUB_CLIENT_ID` env; `null` when absent) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/DeepLinks.kt` | The `dorai://` scheme constants (OAuth and source-repo hand-off links) — the source of truth for the manifest filters |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/GitHubAppConfig.kt` | Client id (from the generated constant), API version, app-name constants; no secrets |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/GitHubDeviceFlow.kt` | RFC 8628 Device Flow state machine (request code, poll, refresh) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/WorkspaceApiClient.kt` | REST wrapper: installations, repositories, user (read-only) + `createPullRequest` (write-gated) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/WorkspaceApiResult.kt` | Sealed outcome types (Success / Unauthorized / NotFound / Forbidden / RateLimited / Failed) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/GitHubTokenVault.kt` | `expect` vault interface + `createGitHubTokenVault()` |
| `composeApp/src/androidMain/kotlin/com/dorai/ai/source/GitHubTokenVault.android.kt` | EncryptedSharedPreferences vault (`dorai_workspace_vault_v1`) |
| `composeApp/src/desktopMain/kotlin/com/dorai/ai/source/GitHubTokenVault.desktop.kt` | AES-256-GCM file vault (`~/.dorai/workspace-vault.aes`) |
| `composeApp/src/iosMain/kotlin/com/dorai/ai/source/GitHubTokenVault.ios.kt` | Keychain vault |
| `composeApp/src/wasmJsMain/kotlin/com/dorai/ai/source/GitHubTokenVault.wasmJs.kt` | No-op vault |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/WorkspaceIntegrationViewModel.kt` | Connect/cancel/disconnect Device Flow (userCode + verificationUri in VM state), installation + automatic repository loading, select-and-clone, sync, write-gated commit/push/PR |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/WorkspaceIntegrationState.kt` | UI/domain state incl. `CloneState`, `writeOperationsEnabled`, `userCode`/`verificationUri` (waiting-state display only) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/WorkspaceSection.kt` | Settings → Workspace screen (Android/desktop gate, clone/sync UI, confirmation dialog) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/GitCommandPolicy.kt` | Read-only allowlist + flag deny-list + exact write shapes (gated by `writeEnabled`) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/GitUrlValidator.kt` | `github.com` URL validation (https-only, shell-safe segment charset), project-name rules, safe relative paths |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/source/GitCredentialBroker.kt` | Ephemeral owner-only credential helper; token never in argv/logs |
| `composeApp/src/desktopMain/kotlin/com/dorai/ai/source/GitCommandRunner.desktop.kt` | Desktop git runner (ProcessBuilder, policy-checked, broker for network commands) |
| `composeApp/src/desktopMain/kotlin/com/dorai/ai/workspace/DesktopWorkspaceController.kt` | Desktop `WorkspaceController` implementation bridging host Git CLI runner to UI |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/workspace/WorkspaceController.kt` | Interface: clone/status/log/fetch/pull-ff-only + write methods; `NoOpWorkspaceController` default |
| `composeApp/src/androidMain/kotlin/com/dorai/ai/workspace/runtime/WorkspaceEnvironmentManager.kt` | Guest one-shot proot git executors, path validation |
| `composeApp/src/commonTest/kotlin/com/dorai/ai/source/WorkspaceIntegrationViewModelTest.kt` | Connect/clone/sync/write-gate tests with fakes |
| `composeApp/src/commonTest/kotlin/com/dorai/ai/source/GitCommandPolicyTest.kt` | Read-only + gated write policy pins |
| `composeApp/src/commonTest/kotlin/com/dorai/ai/tools/GitHubToolPermissionsTest.kt` | Tool classification / scope / approval-flow tests |

## Tests

Run: `./gradlew :composeApp:desktopTest` (all `com.dorai.ai.source.*` suites). Screenshot goldens cover the settings shells; see `:screenshotTests:verifyPaparazziDebug`. Android guest git paths are exercised through the `WorkspaceController` interface with fakes — no SDK-bound integration test runs them against a live guest in CI yet.
