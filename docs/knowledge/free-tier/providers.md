---
okf_version: "0.2"
last_verified: "2026-12-17"
---

# Free provider routes (verified from runtime code)

This is a **verified inventory of what the app already ships** — no new provider was added. Every row below is derived from `composeApp/src/commonMain/kotlin/com/dorai/ai/data/Service.kt` and `FreeTierModels.kt` at the date above. "Free-ness" is per service **and** per model; a provider with a paid tier is not free just because it has a free plan.

## Keyless / optional-key routes

| Service id | Display name | Key policy | Chat endpoint | Free models in code |
|---|---|---|---|---|
| `free` | Free | `requiresApiKey = false` | `https://api.kai9000.com/chat/completions` | Legacy hosted proxy; Mistral → Groq → OpenRouter chain. Text-only (images unsupported) |
| `dorai_cloud_auto` | DORAI Cloud Auto | `requiresApiKey = false` | `https://dorai-cloud-api.hrhabib.workers.dev/v1/ai/chat/completions` | `nvidia/nemotron-3.5-lightning-30b-a3b` (free), `gemini-3.5-flash-lite` |
| `openrouter` | OpenRouter | Optional key | `https://openrouter.ai/api/v1/chat/completions` | Curated `$0` set in `FreeTierModels.kt` (`openRouterFree`) |
| `opencode` | OpenCode | Optional key | `https://opencode.ai/zen/v1/chat/completions` | `big-pickle`, `glm-5.3-flash-free`, `deepseek-v4.1-flash-free`, `minimax-m3.1-flash-free`, `beam-free`, `ll-alpha-free`, `exo-free`, `mimo-v2.6-flash-free`, `nemotron-3-ultra-free`, `nemotron-3.5-lightning-free` (limited-time offers) |
| `kilo` | Kilo Gateway | Optional key | `https://api.kilo.ai/api/gateway/chat/completions` | `kilo-auto/free`, `kilo-auto/efficient`, `minimax/minimax-m3.1-flash:free`, `nvidia/nemotron-3.5-lightning:free`, `reflection/beam-free`, `poolside/laguna-s-2.1:free`, `cohere/north-mini-code:free` |
| `openai_compatible` | OpenAI-Compatible API | Optional key | User-supplied base URL | **Not free by default** — depends entirely on the URL the user enters |

## Key-required but free-tier capable

| Service id | Note |
|---|---|
| `ollamacloud` | Requires a key; free-plan models curated in `FreeTierModels.kt` (`ollamaCloudFree`: `gpt-oss:20b`, `gemma4:31b`, `nemotron-3-nano:30b`). |
| `aihorde` | Requires a key field, but the documented anonymous key `0000000000` works at lowest priority; availability depends on volunteer workers. |

Providers such as Groq, Gemini, Cerebras, Mistral and Cloudflare have free usage tiers in the wild, but this repository does not mark their models as free — they are deliberately **not** listed here. Adding them requires a verified model/pricing source and a matching runtime entry, not just a doc edit.

## Freshness rule

- Runtime truth for Free badges: `FreeTierModels.kt` (only `openrouter` and `ollamacloud` sets).
- This inventory mirrors `Service.kt` flags and curated `defaultModels`; refresh both together.
- Do not invent model ids or endpoints. Verify against the provider's own model list before changing either file.
- No live pricing call is made by the app. See [index.md](index.md) and [refresh-playbook.md](refresh-playbook.md).
