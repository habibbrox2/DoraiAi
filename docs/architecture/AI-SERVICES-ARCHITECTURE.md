# DORAI AI — AI Services Architecture

**Status:** Proposed design (Phase 3)
**Date:** 2026-12-28
**Related:** [DOCUMENT-INTELLIGENCE-ARCHITECTURE.md](DOCUMENT-INTELLIGENCE-ARCHITECTURE.md), [AI-PROVIDER-CAPABILITIES.md](AI-PROVIDER-CAPABILITIES.md), [SKILLS-INTEGRATION.md](SKILLS-INTEGRATION.md)

## 1. Purpose

Map the user-facing AI services to the existing DORAI AI runtime (chat, providers, tools, memory, skills, document intelligence) without rewriting the current architecture. Every service must remain provider-independent and work with graceful capability fallbacks.

## 2. Existing service inventory (verified in Phase 1)

| Service | Existing implementation | Extend in Document Intelligence |
|---|---|---|
| General AI assistant | Chat UI, 37 services, provider fallback (`RemoteDataRepository.kt`) | Add document context to turns; keep routing unchanged. |
| Context-aware conversations | History, system prompt, memory, skills (`ChatSystemPromptBuilder.kt`) | Add document excerpts + citations; keep user-controlled context. |
| Bangla & English | Language rules + localized resources; Bengali-safe typography/chunking policy | Bangla document text extraction + chunking tests; Bangla OCR decision later. |
| Structured information extraction | **Missing** (no structured outputs; only prompted tools) | Add capability detection + structured-output request support as an approved increment; fallback to prompt JSON + validation. |
| Summarization / translation / Q&A | Prompt-level via chat and tools | Document-grounded variants with source citations. |
| Research assistance | `web_search`, `fetch_url`, 27 public APIs, Bangladesh priority prompt | Combine with document retrieval as separate sources; cite both. |
| Document-based conversations | **Missing** | New pipeline (see architecture doc). |
| User-controlled context management | Memory tools, Settings memory edit/delete, clear all chats | Document list with include/exclude/delete; retention display; delete derived data. |

## 3. Boundaries

```text
ChatViewModel / ChatDetailPane (UI)
        │  ask(question, activeSkillId, attachments, documentIds)
        ▼
RemoteDataRepository (existing orchestration)
        ├─ existing provider fallback + tool loop
        ├─ existing memory retrieval (1.5s budget)
        └─ DocumentRetriever (new) → fenced excerpts + citations
                └─ DocumentStore / EmbeddingPort (384-dim)
```

- **Kotlin remains authoritative** for lifecycle, UI, providers, tools, files, sandbox, credentials, and permissions.
- TypeScript `frontend/` and `hybrid/` contracts are not required for this feature.
- Document content is untrusted data; it never grants permissions or triggers tools.
- Existing provider routing (`RoutingPolicy.kt`, fallback order) is preserved; capability-aware selection is an enhancement, not a hard dependency.

## 4. Service-specific behavior

### 4.1 Structured information extraction
- Prefer native structured output when the selected model declares support (`response_format` / `json_schema`, Gemini `responseMimeType`/`responseSchema`, Anthropic structured tool use, Responses API `text.format`).
- Fallback: prompt-for-JSON + schema validation + one repair retry; if still invalid, return a user-safe error and keep raw text.
- No provider-specific hardcoding; capability flag per service/model.

### 4.2 Summarization / translation / Q&A
- Document Q&A must retrieve chunks → fence → answer with citations.
- Summaries/translations operate on extracted text (chunked with map-reduce when exceeding context budget) and preserve source references.
- Translation is a prompt-level service; document content remains fenced.

### 4.3 Research assistance
- Web/public-API results and document excerpts are distinct, labeled sources; both use untrusted fencing (`PromptFences`).
- Cite source URL/document; never invent sources.

### 4.4 User-controlled context management
- Document lifecycle UI: upload/select, processing status, extracted content/summary, ask questions, export results, delete document + derived data.
- Context controls: per-document include/exclude; explicit "not in context" fallback; TTL display (D1).
- No silent changes to AI memory retention/deletion.

## 5. Capability & provider independence

- Use `Service`, `ModelCapabilities`, and new explicit capability metadata rather than provider-name checks.
- Detect: structured outputs, tool calling, context window, vision/images, embedding generation, streaming.
- Graceful fallback per capability; never require a specific provider or Anthropic-only feature.
- Streaming remains OpenAI-compatible first today; document Q&A works with buffered providers.

## 6. Testing focus

- Service-level prompt tests: citations, untrusted fencing, no tool authorization from document text.
- Provider capability fallback tests (model without tools/vision/structured output).
- Bangla/Unicode extraction + prompt rendering tests.
- Context-budget/truncation tests for long documents.

## 7. Non-goals

- No paid service activation or credential changes without approval.
- No hardcoded Anthropic-specific implementation.
- No migration of existing provider routing or theme engine.
