# DORAI AI — Document Intelligence Architecture

**Status:** Design approved (D1–D3, 2026-12-28); Phase 4 first slice implemented — plain-text local pipeline (`docs/features/document-intelligence.md`)
**Date:** 2026-12-28
**Related:** [document-intelligence-gap-analysis.md](document-intelligence-gap-analysis.md), [DOCUMENT-PROCESSING-PIPELINE.md](DOCUMENT-PROCESSING-PIPELINE.md), [DATA-PRIVACY-AND-RETENTION.md](DATA-PRIVACY-AND-RETENTION.md), [AI-PROVIDER-CAPABILITIES.md](AI-PROVIDER-CAPABILITIES.md)

## 1. Goals & non-goals

**Goals**
- Add a modular, reversible document pipeline on top of the existing KMP architecture (Kotlin `commonMain` + platform `expect/actual`).
- Support document-grounded Q&A with reliable source references, Bangla-capable text handling, and user-controlled deletion.
- Reuse existing storage, embedding (384-dim), Provider routing, skills, and theme systems; no full rewrite.
- Keep document content untrusted: it can never override system instructions or authorize tool execution.

**Non-goals**
- No vector DB migration; keep Supabase pgvector.
- No change to AI memory retention or deletion policy.
- No paid service activation; no Anthropic-only assumptions.
- No new third-party dependency without explicit approval.
- No unrestricted MCP/shell/file access exposed to consumer document flows.

## 2. Component overview

```text
UI (Compose, existing theme tokens)
  └─ DocumentPicker / DocumentCard / DocumentQaPanel / SourceCitations
        │
DocumentController (commonMain)
  ├─ DocumentValidator        MIME + magic bytes + size/count limits + security scan hook
  ├─ DocumentIngestionJob     state machine (see pipeline doc), cancellable, bounded memory
  ├─ TextExtractor (expect/actual or common): Text -> Pdf -> Office -> Ocr
  ├─ OcrEngine (platform; Android ML Kit; others deferred)
  ├─ Chunker                  token/char bounded chunks + page/section metadata
  ├─ DocumentStore            SQLDelight documents + document_chunks (local), cloud adapter later
  ├─ EmbeddingPort            reuse 384-dim contract
  │     └─ Worker /v1/embeddings (server-held token) or BYO Cloudflare client
  ├─ DocumentRetriever        semantic (+ optional hybrid) top-k with metadata filter
  ├─ CitationBuilder          document id/name/page/chunk + offsets
  ├─ RetentionSweeper         7-day runtime document TTL (D1)
  └─ PromptFences.untrusted("document:<id>")
```

## 3. Data model (proposed, local SQLDelight migration)

### `document`

| Column | Type | Notes |
|---|---|---|
| `id` | TEXT PK | UUID |
| `displayName` | TEXT | original filename |
| `mimeType` | TEXT | sniffed + declared |
| `sizeBytes` | INTEGER | source size |
| `sha256` | TEXT | duplicate detection + version grouping |
| `status` | TEXT | QUEUED / EXTRACTING / OCR / CHUNKING / EMBEDDING / READY / FAILED / DELETED |
| `pageCount` | INTEGER? | when known |
| `language` | TEXT? | detected (e.g., bn/en) |
| `createdAt`, `updatedAt`, `lastAccessedAt` | INTEGER | epoch ms; `lastAccessedAt` drives retention |
| `error` | TEXT? | user-safe message |
| `revision` | INTEGER | document version handling |

### `document_chunk`

| Column | Type | Notes |
|---|---|---|
| `id` | TEXT PK | UUID |
| `documentId` | TEXT FK → document(id) ON DELETE CASCADE | |
| `chunkIndex` | INTEGER | order |
| `text` | TEXT | extracted/OCR text for the chunk |
| `pageStart` / `pageEnd` | INTEGER? | source attribution |
| `charStart` / `charEnd` | INTEGER? | offsets within source text |
| `embedding` | BLOB/TEXT? | 384 floats (local serialized) or reference to cloud row |
| `tokenCount` | INTEGER? | budget accounting |

Cloud (only when cloud document sync is approved): new `documents` and `document_chunks` tables in Supabase with `user_id` RLS `(select auth.jwt()->>'sub') = user_id` and `embedding vector(384)`; no change to the `memories` table.

## 4. Capability & provider independence

- `DocumentCapabilities` describes platform abilities: text extraction, PDF, OCR, supported languages, max bytes/pages.
- Extraction/OCR is chosen by declared content type, not by model/provider.
- Q&A uses the existing provider abstraction and routing; the prompt includes citation instructions and works with any model (structured output/vision are optional enhancements, detected via capability metadata — see AI-PROVIDER-CAPABILITIES.md).
- Fallback: if a model cannot follow citation instructions, still return the retrieved source list separately in the UI.

## 5. Platform boundaries

| Platform | Extraction | OCR | Storage |
|---|---|---|---|
| Android | commonMain TXT; PDF/Office via approved module or sandbox | ML Kit (current languages; Bangla needs separate decision) | app-private SQLDelight + files |
| Desktop JVM | same commonMain TXT; approved extraction modules | deferred | app-private (`~/.dorai`) |
| iOS | commonMain TXT; PDFKit/vision decision deferred | deferred | app-private |
| Wasm | commonMain TXT only; no persistent DB (existing settings-blob path) | not supported | localStorage/settings blob |

No extraction implementation is added in this design phase; decisions on new libraries/platform APIs are required before Phase 4.

## 6. Retrieval flow (question answering)

1. User asks a question with a document selected (or `@document` context).
2. `DocumentRetriever` embeds the query (384-dim) and searches chunks scoped to the user's document(s), applying threshold + top-k.
3. Retrieved chunks are wrapped with `PromptFences.untrusted("document:<id>")` and added with page/chunk metadata.
4. The prompt instructs the model to answer only from the provided excerpts, cite `[document:name p.X chunk N]`, and treat content as data.
5. The response is rendered in chat with a source list; clicking a source opens the document chunk (where UI exists).

## 7. Failure modes & limits

- Extraction/OCR failure → `FAILED` with user-safe error; partial results are not indexed unless explicitly marked.
- Oversized documents → rejected at validation with a clear limit; streaming reads and chunked processing avoid loading whole files in memory.
- Embedding outage → document stays `READY_PENDING_INDEX`/retryable; local text Q&A can fall back to non-semantic retrieval when explicitly indicated.
- Cancellation → job checks coroutine cancellation between stages; partial temp files are cleaned.
- Deletion → cascade delete chunks/embeddings/cache; never touches AI memory.

## 8. Acceptance checks (design-level)

- 384-dim contract preserved and validated at client + Worker.
- Source attribution per answer (document + page/chunk + offset).
- Document text can never authorize tools or alter system instructions (fenced + tests).
- Bangla extraction covered by tests when text is UTF-8.
- 7-day runtime document deletion enforced (D1) without changing memory lifecycle.
- Existing chat/providers/skills continue to work unchanged.
