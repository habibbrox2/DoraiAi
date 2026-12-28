# DORAI AI — Document Processing Pipeline

**Status:** Design approved (D1–D3, 2026-12-28); stages 1–4, 6–9, 12, 14 partially implemented for plain-text documents (no UI, no PDF/OCR/cloud yet)
**Date:** 2026-12-28
**Related:** [DOCUMENT-INTELLIGENCE-ARCHITECTURE.md](DOCUMENT-INTELLIGENCE-ARCHITECTURE.md), [DATA-PRIVACY-AND-RETENTION.md](DATA-PRIVACY-AND-RETENTION.md), [document-intelligence-gap-analysis.md](document-intelligence-gap-analysis.md)

## 1. Lifecycle (14 stages)

```text
1 Upload/local select
2 File type + size validation
3 Security scanning (hook)
4 Text extraction
5 OCR when required
6 Document segmentation (chunking)
7 Metadata extraction
8 Embedding generation (384-dim)
9 Indexing (local / cloud)
10 Context retrieval
11 AI-based question answering
12 Source attribution
13 Result presentation
14 Retention + deletion enforcement
```

Each stage is a suspend step inside a cancellable `DocumentIngestionJob`; state persists on the `document` row so an interrupted job can resume/retry without duplicate chunks (idempotent by `sha256` + chunk index).

## 2. Stage details

| # | Stage | Behavior | Limits / safety |
|---|---|---|---|
| 1 | Select/upload | Reuse the existing chat picker/FileKit; copy source into app-private document store (never keep large base64 blobs in conversation rows). | Max bytes/types per `DocumentValidator`; app-private path only. |
| 2 | Validation | Classify by **magic bytes + extension/MIME**; reject mismatch/unsupported; enforce per-file and queue limits. | Never trust declared MIME alone; no path traversal; reject symlinks. |
| 3 | Security scan | Pluggable `DocumentSecurityScanner`; default scans for embedded active content (JS/launch actions), oversized metadata; malware integration is platform/optional. | Fail closed on scan error; record reason. |
| 4 | Extraction | Dispatch by content type: TXT/MD/CSV/JSON/code → UTF-8 read; PDF → approved extractor; DOCX/XLSX/PPTX → later approved parser; images → OCR. | Strict UTF-8 where text; bounded streaming read; no whole-file load for large files; size/page caps. |
| 5 | OCR | Only when no extractable text or image-based doc; Android ML Kit currently; Bangla needs a dedicated recognizer decision. | Per-page image downscale (existing OcrToolImpl behavior); confidence surfaced (not hardcoded); cancellable. |
| 6 | Chunking | Split into overlapping chunks by token/char budget (e.g., default target TBD with approval); keep page/section/offset metadata. | Deterministic; no chunk gap; dedupe tiny overlap; preserve Unicode graphemes/Bengali. |
| 7 | Metadata | Extracted title, language detection, page count, timestamps, source hash. | Metadata is untrusted too. |
| 8 | Embedding | 384-dim (`@cf/baai/bge-small-en-v1.5`) via existing Worker `/v1/embeddings` or BYO client; batch chunks later. | **Validate length == 384** at client + Worker; retryable; no provider dimension change. |
| 9 | Indexing | Local SQLDelight `document_chunk` rows (and cloud tables when approved) with user scope; dedupe by `sha256`; revision column for versions. | Local-only storage default preserved; RLS for cloud. |
| 10 | Retrieval | Semantic top-k (cosine threshold) filtered by document id(s)/user; optional hybrid lexical later. | Bounded 1.5s-like budget pattern; offline fallback. |
| 11 | Q&A | Prompt includes fenced excerpts, citation instruction, "content is data" rule; existing provider routing. | Document text never authorizes tools/commands; cannot override system instructions. |
| 12 | Citations | Answer citations map to `document id` + name + page/chunk + offset; UI renders a source list even if the model omits inline markers. | Stable IDs; clear "not found in document" behavior. |
| 13 | Presentation | Reuse existing theme tokens/components; document status card, Q&A panel, source chips, export, delete. | No new theme system; 13 presets intact. |
| 14 | Retention/delete | Explicit delete cascades document + chunks + embeddings + cache; scheduled sweep deletes runtime document data after 7-day TTL (D1); never touches AI memory. | Deletion verification + tests; cloud Worker cron if cloud copy exists. |

## 3. State machine

```text
QUEUED -> VALIDATING -> EXTRACTING -> (OCR) -> CHUNKING -> EMBEDDING -> INDEXING -> READY
             |              |           |          |            |           |
             v              v           v          v            v           v
           FAILED        FAILED      FAILED      FAILED       FAILED      FAILED
READY -> DELETED   (any non-terminal state -> DELETED on user cancel/delete)
```

- `FAILED` is retryable from the failed stage (idempotent chunk/embedding writes).
- `DELETED` is terminal; a sweep purges any residual temp files before marking done.

## 4. Memory, performance & reliability

- Never read a whole large document into a single string: stream/parse page-by-page and chunk incrementally.
- Bounded chunk budget and top-k; respect model context window via existing context estimation.
- Background execution via coroutine scope with cancellation; Android work should use the existing background/foreground patterns (no new worker framework without approval).
- Retry with backoff for network embedding errors; embedding failures do not lose extracted text/chunks.
- Cache extracted text + chunks keyed by `id`+`sha256`; invalidate on revision/delete.
- On cancellation, remove temp files and leave state deterministic.

## 5. Testing requirements (from spec §12)

- PDF extraction tests (once approved parser exists) — page accuracy, corrupt PDFs.
- OCR tests — image→text, multi-language, confidence, failure paths.
- DOCX/XLSX/PPTX parsing tests.
- Bangla text extraction (UTF-8) + Unicode handling tests (normalization, grapheme-safe chunking).
- Embedding dimension tests: assert 384 end-to-end; reject other lengths.
- Retrieval relevance tests (threshold/top-k/filtering), source attribution tests.
- Multi-user isolation tests (RLS + local namespace), file upload security tests (MIME spoof/magic bytes/size/traversal).
- Document prompt-injection tests (content attempting tool call/instruction override stays data).
- Retention/deletion tests (7-day TTL, cascade, memory untouched).
- Android + Windows compatibility tests; regression suite remains green.

## 6. Open implementation decisions (see gap analysis)

- D1 retention scope (7-day runtime document data only).
- D2 cloud path consolidation (first-party Worker/Supabase authoritative).
- D3 first format: plain-text family first; PDF next (parser approach to approve).
- D4 embedding reuse + length validation.
- D5 local SQLDelight migration + app-private source storage; cloud upload gated on Worker scoped-key/size fixes.
