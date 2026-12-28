# DORAI AI — AI Provider Capabilities

**Status:** Proposed design (Phase 3)
**Date:** 2026-12-28
**Related:** [DOCUMENT-INTELLIGENCE-ARCHITECTURE.md](DOCUMENT-INTELLIGENCE-ARCHITECTURE.md), [AI-SERVICES-ARCHITECTURE.md](AI-SERVICES-ARCHITECTURE.md), `composeApp/src/commonMain/kotlin/com/dorai/ai/data/ModelCapabilities.kt`

## 1. Existing provider abstraction (verified)

- `Service` sealed class with 37 services (`Service.kt:101-710`): OpenAI, Anthropic, Gemini, DeepSeek, OpenRouter, Groq, xAI, Mistral, Cloudflare, Nvidia, Together, HuggingFace, OpenCode, Kilo, OpenAI-Compatible, LiteRT on-device, Free tier, etc.
- Shared adapters in `network/Requests.kt`: Gemini, OpenAI-compatible chat (+ SSE streaming), OpenAI Responses API, Anthropic.
- Routing: `RoutingPolicy.kt` modes MANUAL / LOCAL_FIRST / CLOUD_FIRST / AUTOMATIC_HYBRID / LOCAL_ONLY; default MANUAL. `CapabilityNegotiator` exists but production wiring feeds hardcoded eligibility values (`RemoteDataRepository.kt:1292-1307`).
- Capability detection today is heuristic:
  - `supportsTools(modelId)` = deny-list `LIMITED_MODELS` (`ModelCapabilities.kt:8-34`)
  - `modelSupportsImages(modelId)` = deny-list default true (`ModelCapabilities.kt:46-95`)
  - vision/PDF flags per service (`Service.supportsImages`, `Service.supportsPdf`)
  - context window from `ModelCatalog` (fallback 100k tokens)
  - local bundle declares tools/thinking/vision/audio (`LocalInferenceEngine.kt:108-115`)
- **Structured outputs are absent** (no `response_format`/`json_schema`/`responseMimeType` anywhere).
- **Streaming** is only implemented for OpenAI-compatible chat; Gemini, Anthropic, OpenAI Responses, and local are buffered.
- **Embeddings**: only Cloudflare Workers AI `@cf/baai/bge-small-en-v1.5`, 384-dim (`CloudflareEmbeddingClient.kt:71-72`); not part of the provider abstraction.
- **Vision gaps**: OpenAI-compatible path drops PDFs; on-device path ignores attachments; unknown models default to vision-capable.

## 2. Current capability matrix (audit, by provider family)

Legend: ✅ supported · ⚠️ partial/heuristic · ❌ none

| Provider family | Tool calling | Vision/images | PDF | Structured output | Streaming | Embeddings |
|---|---|---|---|---|---|---|
| OpenAI (chat + Responses) | ✅ | ✅ | PDF only via Responses (current chat path drops on compatible) | ❌ | ✅ chat only; Responses buffered | ❌ |
| Anthropic | ✅ | ✅ | ✅ native document block | ❌ | ❌ buffered | ❌ |
| Gemini | ✅ | ✅ | ✅ inline_data | ❌ | ❌ buffered | ❌ |
| OpenAI-compatible providers (Groq, DeepSeek, OpenRouter, xAI, Mistral, Cerebras, Together, Fireworks, Z.AI, MiniMax, Moonshot, Venice, LongCat, Nvidia, Cloudflare, etc.) | ✅ heuristic (`supportsTools`) | ⚠️ heuristic (`modelSupportsImages`, default true) | ❌ dropped | ❌ | ✅ SSE + tool-call deltas; plain fallback | ❌ |
| Perplexity Sonar | ❌ (limited list) | ⚠️ default true | ❌ | ❌ | ✅ shared adapter | ❌ |
| Free (keyless legacy) | ⚠️ | ❌ (`supportsImages = false`) | ❌ | ❌ | ✅ | ❌ |
| Keyless Kilo/OpenCode fallback | ✅ | ⚠️ heuristic | ❌ | ❌ | ✅ | ❌ |
| OpenAI-Compatible (user endpoint) | ✅ | ⚠️ heuristic | ❌ | ❌ | ✅ | ❌ |
| LiteRT local | ⚠️ fixed allowlist | ⚠️ declared but not wired | ❌ | ❌ | ❌ | ❌ |
| AICore / Gemini Nano | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Cloudflare Workers AI embeddings | — | — | — | — | — | ✅ only (384-dim) |

## 3. Proposed capability model

Add explicit, per-provider/per-model capability metadata (approved increment):

```kotlin
data class ProviderCapabilities(
    val toolCalling: Capability,
    val vision: Capability,
    val structuredOutput: Capability,
    val streaming: Capability,
    val embeddings: Capability,
    val maxContextTokens: Int?,
    val pdfSupport: Capability,
)
```

- Sources of truth: provider discovery metadata when available → curated catalog → conservative fallback (never optimistic default true for unknown vision/structured output).
- Capability-aware selection in `CapabilityNegotiator` with real turn values (context tokens, attachments, required capabilities) — fix the hardcoded eligibility inputs.
- `ModelDiscoveryAdapter` / `DiscoveredModel` extended with capability fields where the provider exposes them.
- Document Q&A requires none of structured output/vision; if a model lacks a capability, degrade gracefully:
  - no structured output → prompt JSON + schema validation + one repair retry → fallback to text
  - no vision → reject image attachment with a clear message instead of provider 400
  - no tools → skip tool loop, plain answer
  - no streaming → buffered answer
  - no embeddings → use the existing Cloudflare 384-dim path (client or Worker)

## 4. Required improvements for Document Intelligence

1. **Structured outputs:** add request fields per adapter (OpenAI-compatible `response_format`/`json_schema`, Gemini `responseMimeType`/`responseSchema`, Anthropic structured tool use, Responses API `text.format`), capability-gated, with prompt fallback.
2. **Tool schema fidelity:** converter currently drops `additionalProperties`/`$defs`/`anyOf`/`allOf` (`Requests.kt:779-812`) and OpenAI `strict` is not sent; improve without breaking existing tools.
3. **Streaming parity:** add streaming for Gemini/Anthropic/Responses/local as separate approved work; document answers must work buffered.
4. **Embedding provider flexibility:** keep 384-dim and Workers AI default; optionally support OpenAI-compatible `/embeddings` with dimension check. Do not change dimension without approved compatibility review/migration.
5. **Local engine attachments:** wire vision/attachment path or explicitly disable; fix `CapabilityNegotiator` inputs (`RemoteDataRepository.kt:1292-1307`).
6. **PDF routing consistency:** don't advertise PDF on providers where the request path drops it; wire PDF through the document pipeline instead.

## 5. Provider independence rules

- No Anthropic-only feature assumptions; every document feature works with the generic provider abstraction.
- Capability detection, not provider-name checks.
- Graceful fallback for every missing capability.
- No paid service activation or credential changes without owner approval.
- Preserve existing routing modes/behavior; changes must be reversible and tested.

## 6. Tests

- Capability matrix unit tests per capability and model.
- Structured output request/fallback tests.
- Vision/PDF gating regression tests (no silent drop; clear user message).
- Embedding dimension enforcement (client + Worker) tests.
- Routing/negotiator tests with real turn inputs and required capabilities.
- Existing provider routing/fallback tests stay green.
