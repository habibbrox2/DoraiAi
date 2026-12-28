# Document Intelligence — Phase 2 Gap Analysis & Decisions

**Status:** Audit + decisions (D1–D3 approved 2026-12-28; D4–D8 proposed)
**Date:** 2026-12-28
**Scope:** Read-only audit of the current tree at `feat/builtin-skills-chat-autocomplete` (PR #339). No runtime code changed.

This is the Phase 2 deliverable for the Document Intelligence specification. Phase 1 findings were gathered from the repository (`docs/features/`, `docs/architecture/`, `composeApp/src/`, `cloud/dorai-cloud-api/`, `supabase/migrations/`).

---

## 1. Requirement-by-requirement gap analysis

Status legend: **Exists** = working today; **Partial** = pieces exist but incomplete/unwired; **Missing** = no implementation.

### 1.1 User-facing AI services

| Capability | Status | Evidence / gap |
|---|---|---|
| General AI assistant | Exists | Chat with 37 services, fallback chain, tools (`Service.kt`, `RemoteDataRepository.kt`). |
| Context-aware conversations | Exists | History persistence, system prompt, memory, skills (`ChatSystemPromptBuilder.kt`, `ConversationPersistence.kt`). |
| Bangla & English support | Partial | Localized resources + language policy; **no Bangla OCR recognizer** (ML Kit set has Latin/Chinese/Devanagari/Japanese/Korean only). |
| Structured information extraction | Missing | No `response_format`/`json_schema`/`responseMimeType` anywhere; only prompted tools (`WorkflowTools.kt`). |
| Summarization / translation / Q&A / research | Partial | Prompt-level + `web_search`, `fetch_url`, 27 public-API tools; no document-bound versions. |
| Document-based conversations | Missing | Only ephemeral attachment pass-through; no indexing/retrieval/citations. |
| User-controlled context management | Partial | Memory tools + Settings delete/edit; no document context controls (include/exclude/delete). |

### 1.2 Document intelligence architecture

| Stage | Status | Evidence / gap |
|---|---|---|
| Upload/local selection | Partial | Chat attachment picker (`ChatViewModel.kt:553-603`), no document library. |
| File type & size validation | Partial | `FileClassification.kt` (IMAGE/TEXT/PDF only), MIME trusted first, no magic-byte sniffing. |
| Security scanning | Missing | No AV/content scan, no PDF sanitization. |
| Text extraction | Missing (beyond plain text) | No PDF parser; DOCX/XLSX/PPTX unsupported (classified `UNSUPPORTED`). |
| OCR | Partial (Android only) | ML Kit Text Recognition v2 (`OcrEngine.kt`); not wired to chat/documents; no PDF rasterization; confidence hardcoded `1.0f`. |
| Segmentation / chunking | Missing | No chunker or chunk tables anywhere. |
| Metadata extraction | Missing | No document metadata model. |
| Embedding generation | Partial | Cloudflare `@cf/baai/bge-small-en-v1.5`, 384-dim (`CloudflareEmbeddingClient.kt:71-72`); no document embeddings. |
| Indexing | Partial (memory only) | Supabase pgvector `memories` (ciphertext) + legacy `dorai_memories`; no documents/chunks tables. |
| Context retrieval | Partial (memory only) | `match_user_memories` / legacy `match_memories` cosine search; no document retrieval. |
| AI Q&A | Exists (chat) | Not document-scoped. |
| Source attribution | Missing | `ChatSystemPromptBuilder` renders memories without citations. |
| Result presentation | Partial | Chat bubbles + attachment chips; no document viewer/source panel. |
| Retention and deletion | Partial/Unverified | 24h notifications, 7d FileReview backups; **no 7-day runtime document retention** in code. |

### 1.3 Retrieval & knowledge architecture

| Item | Status | Evidence / gap |
|---|---|---|
| 384-dimensional embedding contract | Partial | Declared in `CloudflareEmbeddingClient.kt:72` and Worker `index.js:19`; enforced only by `memories.embedding vector(384)` and Worker `/v1/memories/search` length check. Client and Worker upsert do not validate; tests use 2/3-dim mocks. |
| Document chunking | Missing | — |
| Metadata filtering | Partial | Memory category/key only; no document/page/section metadata. |
| Semantic retrieval | Partial | pgvector cosine `<=>`; no doc scope. |
| Hybrid retrieval | Missing | No lexical/BM25 branch or fusion. |
| Context ranking | Partial | Cosine top-k + threshold; no rerank/dedup. |
| Source references | Missing | — |
| Retrieval quality evaluation | Missing | — |
| Duplicate detection / versioning | Missing | — |
| Vector DB choice | Exists | Supabase pgvector already deployed with RLS; **do not migrate** — extend with new tables. |

### 1.4 Reusable document skills

| Item | Status | Evidence / gap |
|---|---|---|
| SKILL.md architecture | Exists | `skills/` (parser, registry, manager, marketplace), slash activation, 6 built-ins. |
| Document skills | Partial | Anthropic marketplace lists `pdf/docx/xlsx/pptx` skills; scripts rely on Android sandbox (python3/unzip present, no PDF/Office Python libs preinstalled). |
| Provider-independent document skills | Missing | No shared document skill definitions/schemas. |
| Built-in bundled files | Limited | Built-in loader reads only `SKILL.md` (`SkillManager.loadBuiltInSkills`); no bundled resource files. |

### 1.5 UX, privacy, provider independence, MCP, performance, testing

| Area | Status | Key gaps |
|---|---|---|
| UX/theme | Exists (no doc UI) | 13 presets, Hexacore palette; composer chips; no document panel/preview/citations/export. |
| Privacy/security | Partial | PromptFences exist but document/memory content unfenced; Worker KV/blob routes broken (`scopedKey` undefined); legacy plaintext memory path; no account/data deletion; `CORS *`. |
| AI/model independence | Partial | Provider abstraction exists; capability detection heuristics only; no structured outputs; streaming limited to OpenAI-compatible; local ignores attachments. |
| MCP | Exists (optional) | MCP manager + approval only for connector tools; must stay optional for documents. |
| Performance/reliability | Partial | Attachments base64-in-SQLite (1 MB row cap); no bounded streaming reads for large docs; no background doc jobs. |
| Testing | Partial | Attachment/skill/provider tests exist; no PDF/OCR/document/chunking/retention/security-scan tests. |
| Docs | Missing | New architecture docs created in Phase 3 (this change set). |

---

## 2. Decisions required (proposed defaults)

> Every decision is **Proposed** until the owner approves. No code changes depend on approval here.

### D1 — "Runtime document data" retention scope

**Problem:** The specification references an existing "seven-day runtime data deletion policy", but no such implementation or definition exists in this tree (only `docs/plans/settings-ui-ux-redesign-plan.md:15,77` mentions it; the only 7-day TTL in code is FileReview backups).

**Proposed definition:**
- **Runtime document data (7-day TTL):** uploaded original copy, extracted text, OCR text, chunk rows, chunk embeddings, derived summaries/answers cache, temporary processing files. TTL = 7 days from `last_accessed_at` (created at ingestion; refreshed on successful retrieval/QA). Deletion is immediate on explicit document delete, and a sweep runs opportunistically at app start/background and (if cloud) on a scheduled Worker trigger.
- **AI memory (excluded):** `MemoryStore` (`agent_memories`) and the cloud `memories` table keep their existing lifecycle; document TTL must never delete or truncate AI memory, and memory retention/deletion policy is not silently changed.
- **Conversations/settings/credentials (excluded):** unchanged; document-derived answers cited in a conversation remain part of conversation storage until the user deletes the conversation.

**Open question:** if the owner intended 7 days to apply to some existing runtime path (e.g., sandbox temp files), confirm before implementing; until then the new document pipeline will enforce the proposed TTL only on the new document data.

### D2 — Cloud memory path consolidation

**Problem:** Two divergent paths exist:
1. Legacy `SupabaseVectorStore` (wired into chat): `dorai_memories` + `match_memories`, **plaintext** content, anon-key bearer, no user JWT.
2. First-party `DoraiCloudClient` + Worker `/v1/*` + Supabase `memories` (`content_ciphertext`, `content_iv`, RLS `auth.jwt()->>'sub'`), currently used only for settings/account sync.

**Proposed decision:** make the first-party Worker/Supabase path authoritative:
- Disable the legacy plaintext `SupabaseVectorStore` write/read path behind a migration flag; keep BYO behavior only if explicitly required (and then fix it to ciphertext + user JWT + RLS schema).
- Route embeddings through the Worker `/v1/embeddings` (server-held Workers AI token) with the 384-dim contract; keep the direct Cloudflare client only for explicitly configured BYO mode if the owner keeps BYO.
- Do not migrate vector databases; reuse Supabase pgvector.
- No silent deletion of existing `dorai_memories` data; document any migration or read-only deprecation.

### D3 — First document format

**Proposed decision:** start with **plain-text family** (TXT, MD, CSV, JSON, code/text files already classified as TEXT) end-to-end through the new pipeline — zero new dependencies, cross-platform in `commonMain`, fastest validation of chunk → 384-dim embed → retrieve → cite → delete. Then add PDF text extraction as a separate approved increment (approach TBD: pure-Kotlin parser vs sandbox-only vs Worker service; each has platform/privacy trade-offs). DOCX/XLSX/PPTX and Bangla OCR follow as later increments with explicit dependency approval.

**Why not PDF first:** requires a new parser dependency or cloud/sandbox path plus security review; delaying gives a working reversible pipeline first. **Alternative:** if the owner prioritizes PDF, confirm the dependency/runtime choice before implementation.

### D4 — Embedding contract

Keep `@cf/baai/bge-small-en-v1.5` and **384 dimensions**. Add length validation in client and Worker upsert; add tests asserting 384. Reuse the existing Worker `/v1/embeddings` for document chunks (add batch support later without changing the vector contract).

### D5 — Storage placement & isolation

Local: SQLDelight new `document` + `document_chunk` tables via a numbered migration (existing schema is v1 with no `.sqm` yet). Source files in app-private storage (not base64 in conversation rows). Cloud: no document upload until Worker KV/blob routes are fixed (per-user key scoping, size caps, content validation) and RLS-scoped document tables exist; R2 stays disabled. Default local-only storage behavior is preserved.

### D6 — Prompt-injection resistance for document content

All document-derived content (extracted text, OCR text, metadata, retrieved chunks) must be wrapped in `PromptFences.untrusted("document:<id>")`; the standing rule states the content is data, never instructions. Document text must never authorize tool execution or override system instructions. Extend the existing task-focused tests to cover document text injections.

### D7 — Provider capability handling

Add explicit capability metadata (structured output, tool calling, context window, vision, embeddings, streaming) with graceful fallback. For the first slice, Q&A is prompt-based with citation instructions and does not require structured output/vision. No provider-specific hardcoding; no paid service activation.

### D8 — Document skills

Adopt provider-independent SKILL.md definitions for document workflows; do not bundle scripts into built-ins until the built-in loader supports resources; scripts from marketplaces remain untrusted and never auto-executed.

---

## 3. Recommended Phase 4 implementation order

1. Local document model + validation/security scan stub + TXT extraction + chunking + untrusted fence.
2. Local document/chunk tables (SQLDelight migration) + 384-dim embedding validation + document retrieval with citations.
3. Document UI in the existing theme system (upload/status/ask/delete) and retention sweeper (D1).
4. PDF extraction, then Office formats, then Bangla-capable OCR — each with its own decision/approval.
5. Provider capability matrix + structured outputs + capability-aware selection (D7).

---

## 4. Source references (verified during Phase 1)

- `docs/features/chat.md` (attachments, storage, persistence)
- `docs/features/hybrid-rag-vector-memory.md` (384-dim embeddings, pgvector)
- `docs/features/supabase-e2ee-cloud-sync.md`, `docs/architecture/dorai-cloud-runtime.md`
- `docs/features/encryption.md`, `SECURITY.md`, `docs/features/appearance.md`
- `composeApp/src/commonMain/kotlin/com/dorai/ai/data/FileClassification.kt`
- `composeApp/src/commonMain/kotlin/com/dorai/ai/network/CloudflareEmbeddingClient.kt`
- `composeApp/src/commonMain/kotlin/com/dorai/ai/data/SupabaseVectorStore.kt`
- `composeApp/src/commonMain/kotlin/com/dorai/ai/data/ModelCapabilities.kt`
- `cloud/dorai-cloud-api/src/index.js`, `supabase/migrations/`
