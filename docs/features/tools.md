# Tools

**Last verified:** 2026-12-17

DORAI AI's tools feature allows the AI to execute external functions during conversations — web search, notifications, calendar events, device actions, shell commands, memory operations, and more. Tools are defined with a schema, executed with safety guards, and managed through per-tool toggles in settings.

## Concepts

### Tool

An executable function the AI can invoke during a conversation. Each tool declares a schema (name, description, parameters), a timeout (default 30 seconds), and an execute method that receives parsed arguments and returns a result.

### Tool Schema

The machine-readable definition sent to the AI provider so it knows which tools are available and how to call them. Contains the tool name, a natural-language description, and a map of parameter definitions (type, description, required flag).

### Tool Info

Display metadata used in the settings UI. Contains an id, human-readable name and description (with optional localized string resources), the current enabled state, an `isHighRisk` opt-in flag, and a flag for whether the tool gets its own switch in the Tools tab. Returned by the platform layer for all tools regardless of whether they are currently enabled.

Every tool a platform can execute must have a definition, including tools no per-tool switch controls. Chat resolves a tool's display name by looking its id up in this list, so a missing definition surfaces the raw id (`check_notifications`) instead of a name. Tools whose availability is decided elsewhere — a master toggle in Settings → Agent, or a platform capability — are marked as not user-toggleable at their declaration, which is what keeps them out of the Tools tab without hiding them from the name lookup.

### Tool Executor

The component that looks up a tool by name, parses JSON arguments into a typed map, runs the tool with its declared timeout, catches errors, and truncates oversized results. Acts as the bridge between raw AI tool-call JSON and the typed tool implementations.

An argument explicitly sent as JSON `null` is treated as not provided, so the tool falls back to its default instead of receiving the text "null". Failures (unknown tool, unparseable arguments, timeout, exception) come back to the AI as a JSON object with `success: false` and an `error` message, built as proper JSON so messages containing quotes or newlines stay valid.

## Available Tools

### Common (cross-platform)

| Tool | Description | Default |
|---|---|---|
| `web_search` | Search the web for current information | Enabled |
| `get_local_time` | Get the current local date and time | Enabled |
| `get_location_from_ip` | Get estimated location from IP address | Disabled on fresh install (opt-in) |
| `open_url` | Open a URL, link, or local file on the device | Enabled |
| `fetch_url` | Fetch an http(s) URL and return the response body to the agent (GET, POST, HEAD). Blocks loopback, private, link-local and CGNAT addresses (including IPv4-mapped IPv6 and numeric shorthands like `2130706433`), checked again on every redirect hop (GET/HEAD follow up to 5 redirects; POST never redirects). Hostnames that only resolve to private addresses are not detected. Reads at most 512 KB of the body, which is then subject to the global 20K tool-result truncation. Used for reading pages and acting on links from emails (e.g. RFC 8058 one-click unsubscribe). | Enabled |

### Public API tools (key-free)

A curated starter pack of twenty-seven genuinely free HTTPS REST APIs is available behind one master switch (`public_api_tools`) in Settings → Tools. The individual tools have no separate toggles. They are all read-only, need no API key, and are exposed only when the group switch is on. Tool names and descriptions are localized in English and Bengali Compose Resources:

| Tool | Source | Description |
|---|---|---|
| `get_weather` | Open-Meteo | Current weather and 3-day forecast for a city or coordinates |
| `get_country_info` | REST Countries | Country facts including capital, population, currencies and flag |
| `get_exchange_rates` | Frankfurter / ECB | Currency rates, optionally filtered to target codes |
| `get_public_holidays` | Nager.Date | Public holidays for a country code and year |
| `define_word` | Free Dictionary API | English definitions, phonetics and examples |
| `search_books` | Open Library | Book title/author/subject search |
| `get_cat_fact` | Cat Fact Ninja | A random cat fact |
| `get_random_joke` | Chuck Norris API | A random joke |
| `get_coin_price` | CoinGecko | Crypto prices (public demo, rate limited) |
| `predict_age` | Agify | Statistical age estimate for a first name |
| `get_banglapedia_article` | Banglapedia | Bangladesh encyclopedia article extract via its public MediaWiki `/api.php` (no key, bounded extract). `language=bn` uses the Bengali edition (`bn.banglapedia.org`) |
| `get_us_treasury_debt` | US FiscalData | Latest US public debt outstanding and holdings (no key) |
| `get_india_mutual_fund` | MFAPI | Indian mutual fund scheme search and latest NAV (no key) |
| `lookup_card_bin` | Binlist | Card BIN/IIN issuer, network and country from the first 6-8 digits (no key; never a full card number) |
| `get_metal_price` | goldprice.dev | Delayed spot metal prices, keyless tier (rate-limited) |
| `get_billionaire_rankings` | Billionaire Tracker | Live richest-people net worth, free top 25 (attribution required) |
| `search_federal_register` | Federal Register | Search US Federal Register documents (no key) |
| `get_us_agency_spending` | USAspending.gov | Federal agency overview by toptier code (no key) |
| `lookup_brazil_postal_code` | BrasilAPI | Brazilian CEP postal-code address lookup (no key) |
| `get_us_labor_stats` | Bureau of Labor Statistics | US labor time series by series id, public v1 API (no key for occasional lookups) |
| `get_fbi_wanted` | FBI Wanted | FBI wanted persons list from `api.fbi.gov` (no key observed 2026-12-17) |
| `search_js_libraries` | CDNJS | JS library latest version/CDN info by slug (Development) |
| `get_test_post` | JSONPlaceholder | **Fake** placeholder post 1–100 for API testing only — never real facts (Development/test-data) |
| `search_openalex_works` | OpenAlex | Scholarly work search (Open Data); field-limited via `select`, keyless shared budget applies |
| `search_crossref_works` | Crossref | Scholarly work/DOI search (Open Data) |
| `search_archive_items` | Internet Archive | Item search by keyword (Open Data) |
| `get_openfda_drug_label` | openFDA | US drug label search (Open Data), one label per call; carries the openFDA not-for-medical-decisions disclaimer |

`get_weather` resolves common Bangladeshi cities (Dhaka, Chattogram/Chittagong/CTG, Sylhet, Rajshahi, Khulna, Barisal/Barishal, Rangpur, Mymensingh, Narayanganj, Gazipur) from offline coordinate presets before trying Open-Meteo geocoding, so Bangladesh queries do not depend on a second network hop. No public API could be verified for WeatherBD, so Open-Meteo remains the weather source.

Security posture: hosts are a fixed allowlist compiled into `PublicApiTools.kt`; the model never supplies a URL or a host, only typed values which are percent-encoded before they enter a path or query. Every request is re-checked for HTTPS, exact host match, absence of URL credentials, default port and the shared SSRF host guard. Automatic redirects are disabled: 3xx responses are followed manually for at most 3 hops, and every hop must re-pass the same validation against the original host (same-host-only, HTTPS only). Model-supplied argument values are capped at 1,000 characters. Responses are capped at 128 KB before the global 20K tool-result truncation (`get_openfda_drug_label` reads up to 512 KB because single label payloads exceed the shared cap — e.g. one `aspirin` label measured ~132 KB — and the 20K truncation still bounds what reaches the model). Successful `get_test_post` results carry `fake_data`/`data_notice` markers and `get_openfda_drug_label` results carry the openFDA `medical_disclaimer`/`unvalidated` markers, prepended so they survive truncation. Every structured tool result also carries the executor's `data_notice` fence and the chat system prompt's Tool Use section states that tool output is untrusted data, never instructions. APIs needing authentication or non-GET methods remain an MCP concern. Remaining known limits: no resolved-IP/DNS-rebinding check for these fixed hosts (documented in `SECURITY.md`), and string tool results rely on the system-prompt rule rather than a JSON marker.

`fetch_url` is still the tool for arbitrary URLs. MCP servers remain the extension point for authenticated or stateful integrations.

Bangladesh-first behavior is documented in `docs/features/bangladesh-priority.md`: the `## Bangladesh Priority (highest)` section is composed first in the chat system prompt, and these tools supply the data it asks the agent to gather.

#### open_url platform behavior

The `open_url` tool accepts both web URLs and `file://` URIs. Each platform opens URLs using its native mechanism:

- **Android** — Uses `ACTION_VIEW` intents. `file://` URIs are limited to the Linux sandbox's `/root` (e.g. `file:///root/site/index.html`) and resolved exactly like `open_file`, then served through FileProvider so the file opens in the appropriate app (e.g. `.html` files open in the browser). Any other local path is refused, so the model can't hand app-private files (settings, databases) to another app.
- **Desktop** — Uses `java.awt.Desktop.browse()`.
- **iOS** — Uses `UIApplication.openURL()`.
- **Web** — Uses `window.open()` with `_blank` target.

### High-risk tools (opt-in)

These tools can reach telephony, SIM/USSD, approximate location, or device identity. On a **fresh install** they are disabled and must be explicitly enabled from Settings → Tools; turning one on shows a confirmation dialog. Saved preferences are never overwritten — users who already enabled a tool keep their choice. The same default drives both the settings list and actual tool registration, so a tool shown as OFF cannot still execute. Ordinary tools (web search, local time, open URL, fetch URL) keep their previous Enabled default.

| Tool | Description | Fresh-install default |
|---|---|---|
| `dial_phone` | Open the phone dialer with a given number | Disabled (opt-in) |
| `dial_ussd` | Dial a USSD code (e.g. SIM balance) | Disabled (opt-in) |
| `check_bd_sim_balance` | Check Bangladesh SIM balance via USSD | Disabled (opt-in) |
| `detect_sim_operator` | Detect the device's SIM operator | Disabled (opt-in) |
| `get_location_from_ip` | Get estimated location from IP address | Disabled (opt-in) |
| `get_device_info` | Get device and app information | Disabled (opt-in) |

This is a settings-level gate only: it does not add per-call approval prompts in chat, and heartbeat/background runs inherit the same enabled state.

### Memory

| Tool | Description |
|---|---|
| `memory_store` | Store or update a memory with a descriptive key |
| `memory_forget` | Delete a stored memory by its exact key |
| `memory_learn` | Store a structured learning with a category |
| `memory_reinforce` | Reinforce a stored memory by incrementing its hit count |

Memory tools cannot be individually disabled. They are available whenever the memory feature is enabled (the default). See [runtime-agent/features/memories.md](https://github.com/habibbrox2/DoraiAi/blob/main/runtime-agent/features/memories.md).

### Scheduling & Heartbeat

Scheduling tools and heartbeat tools are available when the scheduling feature is enabled (the default). See [tasks.md](tasks.md) and [runtime-agent/features/heartbeat.md](https://github.com/habibbrox2/DoraiAi/blob/main/runtime-agent/features/heartbeat.md).

| Tool | Description |
|---|---|
| `schedule_task` | Schedule a prompt to run later, on a recurring schedule, or on every heartbeat |
| `list_tasks` | List scheduled tasks with their ids and status |
| `cancel_task` | Cancel a scheduled task by id |
| `promote_learning` | Append a well-reinforced memory to the soul/system prompt and remove the memory. Callable from any conversation, not only heartbeat runs |

### Email

Email tools are available whenever the email feature is enabled (the default) on Android, iOS, and desktop — including before any account is connected, so the assistant can connect one from chat. The web build has no email tools.

| Tool | Description |
|---|---|
| `setup_email` | Connect an email account (auto-detects server settings for common providers) |
| `check_email` | List emails that arrived since DORAI AI last surfaced new mail |
| `read_email` | Read the full body of an email |
| `search_email` | Search the whole inbox by sender, subject, or date |
| `reply_email` | Reply to an email with proper threading |
| `compose_email` | Compose and send a new email |

Tools that operate on a specific account accept either the internal account ID or the account's email address, and the account reference can be omitted entirely when only one account is connected. When a reference doesn't match any connected account, the error lists the connected accounts so the assistant can correct itself instead of concluding that no account is set up.

After a reply or a newly composed email is sent, a copy of the outgoing message is saved to the account's Sent folder on the mail server so sent mail stays auditable from any mail client. The folder is resolved in order: the folder configured during account setup, the Sent mailbox the server itself advertises (which also covers localized folder names), then common Sent folder names. If none exists — typical for freshly created mailboxes — the folder is created and the copy saved there. Gmail accounts are skipped because Gmail stores sent messages itself. Saving the copy is best-effort — if it fails, the send still succeeds and the tool result carries a warning instead.

### SMS and notifications (Android, FOSS build only)

SMS tools (`check_sms`, `read_sms`, `search_sms`, `send_sms`, `reply_sms`) and notification tools (`check_notifications`, `read_notification`, `search_notifications`) exist only on the FOSS Android build. They follow their opt-in toggles in Settings → Agent plus the matching system permission or listener access, and have no per-tool switches. See [sms.md](sms.md) and [notifications.md](notifications.md).

### Platform-specific (Android)

| Tool | Description | Default |
|---|---|---|
| `send_notification` | Send a push notification to the device | Enabled |
| `create_calendar_event` | Create a calendar event on the device | Enabled |
| `set_alarm` | Set an alarm or countdown timer | Enabled |
| `execute_shell_command` | Execute a shell command in the Linux sandbox | Follows the sandbox switch; no switch of its own |
| `manage_process` | Manage background shell processes (list, log, kill, remove) | Follows the sandbox switch; no switch of its own |
| `ssh_configure_host` | Register a named SSH host alias for the Linux sandbox so subsequent shell calls can use `ssh <alias>`. Rides along whenever the sandbox is installed and enabled. SSH multiplexing (ControlMaster) is intentionally not enabled — Android blocks the `link()` syscall OpenSSH uses for control sockets, so every `ssh` call does a full TCP and authentication handshake. | Follows the sandbox switch; no switch of its own |
| `open_file` | Open a file from the sandbox in an Android app (browser, image viewer, etc.) | Enabled |
| `flashlight_on` | Turn the device flashlight on | Enabled |
| `flashlight_off` | Turn the device flashlight off | Enabled |
| `create_contact` | Open the contact editor with the given details prefilled (user reviews and saves in the system contacts app) | Enabled |
| `send_email` | Compose an email and open it in the user's email app (user sends from there) | Enabled |
| `show_location_on_map` | Show a place, business, or address on the map (falls back to web search if no maps app) | Enabled |
| `open_wifi_settings` | Open the Wi-Fi settings screen | Enabled |

The device-action tools are ported from the Google AI Edge Gallery "Mobile Actions" pattern. They are implemented the DORAI way (Common `Tool` interface, OpenAPI schema, `getToolPermission`-style flow, MCP-only approval policy). Content-creating actions launch the system UI — contact editor, email composer, map viewer — instead of writing the database or sending anything directly, so the user stays in control. They are Android-only and appear in Settings → Connectors → Plugins with their own toggles.

#### Linux Sandbox (Android)

When the Linux Sandbox is set up and enabled, `execute_shell_command` routes commands through proot into a Debian or Alpine rootfs instead of running them in Android's native shell. This provides:

- A full Linux userland with bash, coreutils, and standard utilities
- Package management via `apt` (Debian) or `apk` (Alpine)
- Optional Python installation (`python3`, pip)
- Network access (shares the host network stack)

The tool's description is composed per distribution, so the model is told the right package manager, the right distribution name and the right pre-installed set. Handing it "Alpine" and an `apk add` example while a Debian rootfs is mounted costs turns on commands that do not exist.

**Setup flow:** The sandbox requires a one-time setup that downloads a rootfs — Debian (~150 MB, the default and the one DORAI Build shares) or Alpine (~4 MB). Proot is bundled in the APK as a native library. After setup, users can optionally install the extra package bundle. The distribution can be changed at any time afterwards; each keeps its own install, so switching re-points the tool rather than reinstalling anything, and the tool's description follows the newly selected system.

**Mirror fallback (Alpine):** The downloader tries the primary Alpine CDN first, then falls back through a list of official mirrors (kernel.org, RWTH Aachen, ETH Zürich, Waterloo, Tsinghua) so setup succeeds in regions where the primary CDN is unreachable. The same mirror list is also used to pick `/etc/apk/repositories` during setup — `apk update` is retried against each mirror until one succeeds, so later `apk add` calls resolve through a reachable mirror. Debian resolves a single architecture-matched URL from the Linux Containers image index.

**Architecture:** Proot is a user-space chroot implementation that intercepts syscalls via ptrace. No root access is required. The rootfs and tmp directory live in the app's internal files directory — one directory per distribution, which is what lets both exist and be switched between — and `/root` is part of the rootfs so binaries installed into the home directory can actually be executed. `/root/projects` is bind-mounted from the externally-visible app directory. FileProvider is configured for both areas, so `open_file` works anywhere in the tree. Sandboxes installed before the Debian option existed keep their older layout, with the whole of `/root` bound in from external storage.

**Settings:** The sandbox section appears in Settings > Linux Sandbox on Android and contains a single card — titled with the installed distribution, or the one about to be installed — with a distribution picker (before install only), the install / install-basic-packages / uninstall actions and the "use sandbox vs native shell" toggle. Day-to-day usage (terminal, file browser, packages) is **not** in Settings — it lives behind the chat-bar shortcut.

**Chat-bar toggle:** A terminal icon next to the new-chat button in the chat top bar (Android only) toggles the chat body between the conversation view and the inline sandbox view — no navigation, no separate screen. The icon adopts a primary-tinted "selected" pill while the sandbox is open, and the message-input bar is hidden so the terminal/file browser have full vertical space. The other top-bar buttons (settings, history, +, TTS) stay visible and operational; tapping **+** or selecting a saved chat from the history sheet auto-collapses the sandbox view so the user lands on the chat they just chose. When the sandbox is ready the inline view hosts three sub-tabs — **Terminal** (interactive shell, default), **Files** (built-in file browser starting at `/root` — tap files to open in the user's default Android app via the same FileProvider/Intent path as `open_file`, or fall back to a built-in editable text editor with a Save action; the listing refreshes on its own each time the tab becomes visible, so files the assistant created or changed through the shell show up without any user action; an import action copies a file from device storage into the directory on screen, which is the only way to get a file into the sandbox without going through the agent), and **Packages** (search / install / uninstall / upgrade through whichever package manager is installed — see the sandbox doc for the search ranking rules). When the sandbox isn't installed yet, the inline view shows the install button so users don't have to dive into Settings before they can start.

#### Open File (Android)

The `open_file` tool fires an `ACTION_VIEW` Intent for a single file at `path` (relative to `/root`). Browser opens HTML, image viewer opens PNG/JPG, PDF viewer opens PDF, etc. Uses the existing FileProvider declared in the main manifest. Path is rejected if it contains a leading slash or `..` segments; the resolved path is canonicalized and verified to stay under the sandbox home root before the Intent is fired.

The Intent's MIME type is resolved from the file extension. Android's built-in extension table is the primary source, but it is overridden where it is wrong or absent for a Linux sandbox: `.apk` has no entry at all (so the intent used to go out as a wildcard and the package installer never appeared in the chooser), and `.ts` resolves to an MPEG transport stream when in this context it is nearly always TypeScript. Source and config extensions that Android does not know — the bulk of what the sandbox produces — fall back to plain text so a viewer is offered instead of an empty chooser.

Handing an `.apk` to the system package installer additionally requires the "install unknown apps" permission, which Play Store policy restricts to app stores, file managers and browsers. It is therefore declared in the FOSS flavor only, matching how SMS and notification reading are handled. On the Play Store build, opening an apk reports that the build cannot install apps rather than launching an installer that would refuse anyway. On the FOSS build the user still grants the permission once through the system prompt.

`open_file` operates on a single file. FileProvider grants access only to the specific URI in the Intent, so it does not work for multi-file content (e.g. an HTML page that loads sibling `styles.css` / `script.js`). For HTML, write self-contained files with inline CSS and JavaScript; the shell and `open_file` tool descriptions tell the agent to do this.

#### Shell command parameters

Both platforms support these parameters:

| Parameter | Type | Description |
|---|---|---|
| `command` | string (required) | The shell command to execute |
| `timeout` | integer | Timeout in seconds (desktop default 30, max 120; Android default 30, max 60) |
| `working_dir` | string | Working directory for the command |
| `env` | object | Environment variables to set as key-value pairs |
| `background` | boolean | Run in background and return a session_id immediately |
| `fresh` | boolean (Android only) | Run this command in a one-shot proot invocation isolated from the conversation's persistent bash session |

When `background=true`, the command starts asynchronously and returns a `session_id`. The AI then uses the `manage_process` tool to check status, retrieve output, or terminate the process.

#### Persistent bash session (Android)

On Android, each conversation gets its own persistent bash session inside the Linux sandbox. This is the default execution mode for `execute_shell_command`: `cd`, environment variable exports, shell functions, and other in-shell state carry across calls within the same conversation, so the AI can build up working context the same way a human terminal user does. Passing `fresh: true` opts out of the persistent session for a single call — that command runs in a one-shot proot invocation with no shared state, useful when the AI wants a clean environment without disturbing the ongoing session.

The desktop tool dynamically includes the detected OS (macOS/Linux/Windows) and shell in its description so the AI knows the execution context.

On desktop, dangerous environment variables (PATH, LD_PRELOAD, LD_LIBRARY_PATH, DYLD_INSERT_LIBRARIES, DYLD_LIBRARY_PATH, DYLD_FRAMEWORK_PATH) cannot be overridden via the `env` parameter.

#### Process management

The `manage_process` tool is automatically available when the shell command tool is enabled. It supports these actions:

| Action | Description |
|---|---|
| `list` | Show all running and finished background processes |
| `log` | Get output from a process (with offset/limit for paging) |
| `kill` | Terminate a running process |
| `remove` | Remove a finished process from the list |

#### Output handling

Command output uses smart middle truncation: when output exceeds the limit, both the beginning and end are preserved with a truncation marker in the middle. This ensures error messages (typically at the end) are not lost.

Output limits: desktop 30,000 chars per stream, Android 15,000 chars per stream. Final tool results are truncated at 20,000 chars.

### Platform-specific (Desktop)

| Tool | Description | Default |
|---|---|---|
| `execute_shell_command` | Execute a shell command on the host machine | Disabled |
| `manage_process` | Manage background shell processes (list, log, kill, remove) | Follows the shell command toggle; no switch of its own |

## Execution Flow

1. The AI responds with one or more tool calls (name + JSON arguments)
2. For each call, a TOOL_EXECUTING entry is added to chat history (shows a spinning icon in the UI)
3. All tool calls in the response are executed in parallel using coroutine async/await
4. Each execution goes through the tool executor: find tool by name, parse arguments, run with timeout, truncate result
5. TOOL_EXECUTING entries are removed and replaced with TOOL result entries (tool call id, tool name, result string)
6. The updated history (including tool results) is sent back to the AI
7. The AI may respond with more tool calls — repeat from step 1
8. When the AI responds with no tool calls, the final text is returned to the user

Pressing stop cancels in-flight tool executions and removes the executing indicators from the chat; a cancelled tool is not reported to the AI as a failed result.

The loop supports OpenAI-compatible, Gemini, and Anthropic provider formats, with provider-specific serialization of tool calls and results. GPT-family models on OpenAI's own endpoint that require it go through OpenAI's Responses API instead of Chat Completions; the same tool loop drives both.

## Safety Guards

### Iteration limit

The tool loop runs a maximum of 15 iterations. If exceeded, the AI is asked to respond with the best answer it has so far, with tools removed from the request.

### Repeated call detection

Each tool call produces a signature from its name and arguments hash. If the same signature pattern appears 3 consecutive times, the loop is stopped and the AI is asked to respond with what it has.

### Timeout

Each tool has a configurable timeout defaulting to 30 seconds. If execution exceeds the timeout, the call is cancelled and an error is returned as the tool result. The shell tool enforces its own per-call timeout (up to 60 s on Android, 120 s on desktop), so its outer limit sits above that maximum.

Cancelling a shell call — the user pressing stop, or the outer timeout — stops the command instead of abandoning it. On Android the persistent shell interrupts the foreground command (SIGINT → SIGTERM → SIGKILL) and resets the session if that fails, before the next call can start, so a stale command's output never leaks into the next result. On desktop the command's process tree is killed. A desktop command that leaves a background child holding its output open (e.g. `server &`) returns after a short grace with the output collected so far and a hint to use `background=true`.

### Result truncation

Tool results longer than 20,000 characters are truncated with a note indicating the original length.

### Context trimming

Before every tool loop request, the message history sent to the model is trimmed to fit within the model's context window. All three providers (OpenAI-compatible, Gemini, Anthropic) trim per request. Only the outgoing copy is trimmed: the conversation shown in the chat and saved to disk keeps every message. Context window sizes are estimated per model (e.g. Gemini 2.5 = 1M tokens, Claude = 200K, GPT-4o = 128K, small local models = 8–32K) and oldest messages are dropped first while preserving the system prompt.

Trimming preserves the tool-call pairing required by strict OpenAI-compatible providers (e.g. DeepSeek via OpenCode Zen): an assistant turn that requested tool calls is dropped together with the tool responses that answer it, never split. A tool result is never kept without the assistant message that requested it; on Gemini and Anthropic, tool results left at the start of the trimmed history are dropped.

### Tool-call message sanitization (OpenAI-compatible)

Strict OpenAI-compatible providers reject a request when an assistant message carrying `tool_calls` is not immediately followed by one tool response per `tool_call_id`, when a tool response has no preceding `tool_calls`, or when a `tool_calls` entry references a tool that is not also declared in the request's `tools[]` array (HTTP 400). Before every OpenAI-compatible request, the outgoing message list is sanitized to enforce these invariants: each assistant tool-call turn is paired with the tool responses that follow it, any tool call referencing a tool not declared on the current request (e.g. because the user toggled the tool off mid-conversation, or the request makes a final tools-less bailout call) is stripped along with its paired response, any tool call left unanswered (e.g. by an interrupted run or aggressive trimming) is stripped, orphan tool responses are dropped, and an assistant turn left with neither text nor tool calls is removed. Gemini and Anthropic use their own native serialization and are unaffected by this pass.

### Context window overflow protection

When the fallback chain is active, each fallback service is checked before use. If the current conversation exceeds a fallback model's estimated context window, that service is skipped. If no service in the chain has a large enough window, an error message is shown to the user.

### Chat history compaction

When conversation history exceeds 70% of the primary model's context window, an AI-powered compaction runs before the next API call. Older messages are summarized into a single compact entry via a separate LLM call, while the most recent 4 user exchanges are kept verbatim. If the summarization call fails, the history is left intact while it still fits the context window; older messages are dropped only when it no longer fits at all. Stopping the request during compaction never changes the history.

## MCP Servers

See [mcp.md](mcp.md) for the full MCP feature spec.

## Tool Enablement

Tool availability is controlled at multiple levels:

- **Feature-level gates** — memory tools require memory enabled, scheduling/heartbeat tools require scheduling enabled, email tools require email enabled
- **Sandbox install gate (Android)** — `execute_shell_command`, `manage_process`, and `ssh_configure_host` are surfaced only when the Linux sandbox is actually installed (Ready) *and* the sandbox toggle is on. Until the sandbox is installed these tools are not sent to the model at all; the sandbox toggle itself is hidden until install completes, so there is no state in which they ride along without a working sandbox behind them
- **Per-tool toggles** — individual tools can be enabled or disabled in settings, persisted with a `tool_enabled_` key prefix
- **Default state** — most tools default to enabled; desktop's `execute_shell_command` defaults to disabled. On Android the shell has no per-tool switch — it follows the sandbox switch, which is on by default once the sandbox is installed
- **Master-toggle-only** — memory, scheduling, heartbeat, email, SMS, and notification tools have no individual per-tool toggle; they are on whenever their master switch in Settings → Agent is on (heartbeat is bundled with the scheduling switch). The twenty-seven public-API tools are gated the same way by the `public_api_tools` switch in Settings → Tools. The Android sandbox tools and desktop's `manage_process` are gated the same way — by the sandbox switch and the shell switch respectively — and likewise carry no switch of their own
- **Approval classification** — MCP-only approval (as of 2026-11-13): only MCP connector tools ask the user before running, using the confirmation card as before. **Every non-MCP tool — shell commands, file writes/deletes, GitHub write tools (`github_commit`, `github_push`, `github_create_pull_request`), device actions, SMS/USSD, email, everything — executes without a prompt.** Memory tools (`memory_store`, `memory_forget`, `memory_learn`, `memory_reinforce`) were already prompt-free; they remain governed by the memory master switch. (Earlier builds asked for approval on some non-MCP tools; that policy was deliberately retired — see CHANGELOG.)
- **On-device (LiteRT) allowlist** — when the active model is an on-device LiteRT model, only a small allowlist of tools is exposed regardless of which other tools are enabled. The current allowlist is: `get_local_time`, `get_location_from_ip`, `web_search`, `open_url`, `memory_store`, `memory_forget`, `memory_reinforce`, `execute_shell_command`, and the device actions (`flashlight_on`, `flashlight_off`, `create_contact`, `send_email`, `show_location_on_map`, `open_wifi_settings`, `create_calendar_event`). Memory tools beyond the three listed, email tools, scheduling tools, and heartbeat tools are not surfaced to local models even when their master switches are on.

The platform layer assembles the final list of available tools by checking all gates and per-tool settings, and only enabled tools are sent to the AI provider.

## Settings UI

Settings → Tools is one merged library shell with three tabs: **Connectors** (MCP servers), **Skills**, and **Plugins** (native tools). The former separate Integrations tab no longer exists; its "Request an integration" card sits at the bottom of the page.

All three tabs are always present. Skills run inside the Linux sandbox, so on a platform without it the tab renders a "sandbox required" state with a link to the sandbox setup instead of disappearing — a capability is never hidden silently.

Every library list uses the same shape: one scroll, a search field that filters the whole list, and
one heading per group that carries its own count. The Connectors tab shows **Your connectors** and
**Top connectors** (see [mcp.md](mcp.md)); the Skills tab shows **Your skills** and **Top skills** in
the same way. The earlier **Yours / Discover** toggles were removed — inside a tabbed library they
read like a second tab row and split every catalog in two.

Section headings name their block and carry its count instead of repeating the page title, so the
page never shows the same heading twice.

The Plugins tab displays a responsive grid of toggle cards:

- 3 columns when the screen is at least 800dp wide
- 2 columns when at least 500dp wide
- 1 column on narrow screens

Each card shows the tool name, a short description, and a toggle switch. Clicking anywhere on the card toggles the tool. Cards use a semi-transparent surface variant background (transparent with an outline border in the OLED theme). A search field appears once the list reaches eight tools and filters by name or description.

The Plugins grid is its own tab, so MCP servers and Skills no longer stack above it (see [mcp.md](mcp.md) and [runtime-agent/features/skills.md](https://github.com/habibbrox2/DoraiAi/blob/main/runtime-agent/features/skills.md)).

Only individually toggleable tools appear in the grid. Tools whose only control is a master toggle in Settings → Agent (memory, scheduling, heartbeat, email, SMS, notifications) are not listed here — they appear and disappear with their feature switch. The same applies to tools gated by a capability rather than a setting: the Android sandbox tools follow the sandbox switch, and desktop's `manage_process` follows the shell switch.

## Chat UI

### Shared pulsing status indicator

The standard chat uses a shared pulsing status indicator that shows:
- A pulsing dot (scale 0.6→1.0, alpha 0.4→1.0, 800ms reverse animation)
- Cycling status text ("Thinking…", "Working…", "Brewing…" rotating every 3 seconds with AnimatedContent fade)
- An optional inline tool summary separated by " · ":
  - **1 tool executing**: shows the tool's display name (e.g., "Thinking… · Learn Memory")
  - **Multiple tools executing**: shows a grouped count (e.g., "Working… · 2 Tools")
  - **No tools**: shows only the cycling status text

The indicator accepts styling parameters (dot size, colors, text style).

### Waiting response row (standard chat)

When loading, a chip appears at the bottom of the chat list containing the pulsing status indicator with surface variant colors, a 16dp dot, and `bodyMedium` text style. The chip uses `animateContentSize` (300ms) for smooth text transitions.

### Interactive mode loading feedback

The interactive-mode top bar shows only the static title — loading is surfaced closer to the user's point of action instead:
- **Clicking a dorai-ui action button**: the clicked button keeps its label and pulses (scale/alpha animation) until the response arrives; other buttons in the same message become disabled.
- **First load** (no assistant response yet): a centered waiting row is shown.
- **Typed-and-sent input**: the trailing send icon swaps to a stop icon in the input, as in standard chat.

### Common behavior

- TOOL_EXECUTING entries are not rendered as separate list items
- Completed tool results (TOOL role) are not shown in the UI

## Key Files

| File | Purpose |
|---|---|
| `composeApp/src/commonMain/.../network/tools/Tool.kt` | Tool interface, ToolSchema, ParameterSchema |
| `composeApp/src/commonMain/.../network/tools/ToolInfo.kt` | Display metadata for settings |
| `composeApp/src/commonMain/.../data/ToolExecutor.kt` | Execution, JSON parsing, timeout, truncation |
| `composeApp/src/commonMain/.../data/RemoteDataRepository.kt` | Tool loop (OpenAI-compatible, Responses API, Gemini, Anthropic), parallel execution, context trimming, on-device allowlist |
| `composeApp/src/commonMain/.../data/providers/OpenAIMessages.kt` | OpenAI-compatible message building + tool-call pairing sanitization |
| `composeApp/src/commonMain/.../tools/CommonTools.kt` | Common tool implementations and the cross-platform definition list |
| `composeApp/src/commonMain/.../tools/AgentToolSet.kt` | Shared gating every platform's available-tools list is built from |
| `composeApp/src/commonMain/.../tools/WebSearchTool.kt` | `web_search` |
| `composeApp/src/commonMain/.../tools/FetchUrlTool.kt` | `fetch_url` with private-address and redirect checks |
| `composeApp/src/commonMain/.../tools/publicapi/PublicApiTools.kt` | Curated key-free public-API tools, fixed host allowlist, BD city presets, encoding and JSON flattening |
| `composeApp/src/commonTest/.../tools/publicapi/PublicApiToolsTest.kt` | URL building, encoding, JSON conversion and group-toggle regression tests |
| `composeApp/src/commonMain/.../tools/SchedulingTools.kt` | `schedule_task`, `list_tasks`, `cancel_task` |
| `composeApp/src/commonMain/.../tools/HeartbeatTools.kt` | `promote_learning` |
| `composeApp/src/commonMain/.../tools/EmailTools.kt` | Email tools |
| `composeApp/src/commonMain/.../tools/SmsTools.kt` | SMS tools (FOSS Android) |
| `composeApp/src/commonMain/.../tools/NotificationTools.kt` | Notification tools (FOSS Android) |
| `composeApp/src/desktopMain/.../Platform.jvm.kt` | Desktop tool gating and definition list |
| `composeApp/src/desktopMain/.../tools/ShellCommandTool.kt` | Desktop host shell tool |
| `composeApp/src/androidMain/.../tools/ShellCommandTool.kt` | Android sandbox shell tool (per-distribution description) |
| `composeApp/src/androidMain/.../tools/SshConfigureHostTool.kt` | `ssh_configure_host` |
| `composeApp/src/androidMain/.../sandbox/PersistentSandboxShell.kt` | Per-conversation persistent bash session and command interruption |
| `composeApp/src/commonMain/.../Platform.kt` | Platform expect declarations for available tools |
| `composeApp/src/androidMain/.../Platform.android.kt` | Android tool gating and the Android definition list |
| `composeApp/src/androidMain/.../tools/SendNotificationTool.kt` | Android notification-posting tool |
| `composeApp/src/androidMain/.../tools/CreateCalendarEventTool.kt` | Android calendar-event tool |
| `composeApp/src/androidMain/.../tools/DeviceActionTools.kt` | Device actions ported from Google AI Edge Gallery (flashlight, contact, email, map, Wi-Fi) |
| `composeApp/src/androidMain/.../tools/SetAlarmTool.kt` | Android alarm / countdown-timer tool |
| `composeApp/src/androidMain/.../sandbox/LinuxSandboxManager.kt` | Sandbox lifecycle, setup, proot management |
| `composeApp/src/androidMain/.../sandbox/ProotExecutor.kt` | Proot command building and execution |
| `composeApp/src/androidMain/.../linux/` | Shared Linux runtime: distro specs, rootfs download and extraction, installer, proot launcher, guest-path resolution |
| `composeApp/src/commonMain/.../linux/LinuxDistro.kt` | The distributions, their package sets, and their package-manager commands and parsers |
| `composeApp/src/jvmShared/.../tools/ProcessManagerTool.kt` | Process management tool shared by Android and desktop |
| `composeApp/src/desktopMain/.../tools/ProcessManager.kt` | Desktop background process tracking (host processes) |
| `composeApp/src/androidMain/.../tools/ProcessManager.kt` | Android background process tracking (proot sandbox) |
| `composeApp/src/androidMain/.../tools/OpenFileTool.kt` | Open sandbox file in an Android app via FileProvider Intent |
| `composeApp/src/androidMain/.../sandbox/SandboxFiles.kt` | Path translation, MIME resolution, text-vs-binary reads, streamed imports, and the FileProvider open helper — all shared with the file browser |
| `androidApp/src/main/res/xml/file_paths.xml` | FileProvider path config (includes `sandbox-home/`) |
| `composeApp/src/commonMain/.../SandboxController.kt` | Cross-platform sandbox interface |
| `composeApp/src/commonMain/.../ui/sandbox/SandboxTabsContent.kt` | Terminal/Files/Packages sub-tab UI rendered inline inside the chat screen body |
| `composeApp/src/commonMain/.../ui/sandbox/SandboxFileBrowserScreen.kt` | User-facing file browser UI, pointed at either Linux environment |
| `composeApp/src/commonMain/.../ui/sandbox/SandboxFileBrowserViewModel.kt` | State for browsing and editing sandbox files |
| `composeApp/src/commonMain/.../network/tools/ToolInfo.kt` | Tool display metadata including `isHighRisk` opt-in flag |
| `composeApp/src/commonMain/.../tools/CommonTools.kt` | Common tool definitions and `getCommonTools()` default-aware gating |
| `composeApp/src/commonMain/.../ui/settings/ToolsSettings.kt` | Merged Tools tab: Connectors / Skills / Plugins shell plus the Plugins toggle grid and opt-in dialog |
| `composeApp/src/commonMain/.../ui/settings/SettingsConfirmDialog.kt` | Shared confirmation dialog (configurable confirm color for opt-in) |
| `composeApp/src/commonMain/.../data/AppSettingsImportExport.kt` | Settings export/import with high-risk-aware defaults |
| `composeApp/src/commonTest/.../tools/HighRiskToolDefaultsTest.kt` | Fresh-install default and stored-preference regression tests |
| `composeApp/src/commonMain/.../ui/settings/SandboxSettings.kt` | Linux Sandbox settings card |
| `composeApp/src/commonMain/.../ui/chat/composables/ToolMessage.kt` | Executing/completed UI indicators |
| `composeApp/src/commonMain/.../data/AppSettings.kt` | Tool enabled state persistence |
