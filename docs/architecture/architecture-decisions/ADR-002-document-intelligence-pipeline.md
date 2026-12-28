# ADR-002: Document Intelligence pipeline on the existing KMP architecture

- **Status:** Accepted (2026-12-28; D1–D3 approved)
- **Date:** 2026-12-28
- **Decision owners:** DORAI AI maintainers

## Context

DORAI AI currently supports ephemeral chat attachments (images, text, PDF pass-through) and on-device Android OCR, but has no document ingestion, extraction, chunking, chunk-level embedding, indexing, retrieval, source attribution, or retention for documents. The specification requires a modular document intelligence pipeline while preserving the KMP architecture, provider routing, theme engine, 384-dimensional embedding contract, and existing security controls.

## Decision

1. Build the pipeline in Kotlin `commonMain` behind small interfaces (`DocumentValidator`, `TextExtractor`, `OcrEngine`, `Chunker`, `DocumentStore`, `EmbeddingPort`, `DocumentRetriever`, `RetentionSweeper`), with platform `expect/actual` only where a platform capability is required.
2. Store documents and chunks locally in new SQLDelight tables via a numbered migration; keep source copies in app-private storage rather than base64 in conversation rows.
3. Reuse the existing 384-dimensional Cloudflare Workers AI embedding contract; validate vector length at client and Worker.
4. Start with plain-text family formats for the first end-to-end slice; PDF/Office extraction and Bangla-capable OCR require separate dependency/platform approvals.
5. Treat all document-derived content as untrusted input via `PromptFences.untrusted("document:<id>")`; document content never authorizes tool execution or overrides system instructions.
6. Keep document intelligence opt-in and provider-independent; no Vector DB migration; no new third-party dependency without explicit approval.

## Consequences

- Modular, reversible delivery; existing chat/providers/theme remain unchanged.
- New SQLDelight migration and document storage lifecycle require tests and rollback notes.
- PDF/Office/OCR increments each carry a separate dependency/security decision.
- Document data is isolated from AI memory retention and deletion policies.

## Rejected alternatives

- Store document chunks only in cloud or only in memory: rejected (offline-first requirement, privacy, large-document memory constraints).
- Replace Supabase pgvector with another vector database: rejected (unnecessary migration; existing RLS-safe schema).
- Duplicate parsing logic in each document skill: rejected (skills operate on pipeline output).
- Bundle script-heavy skill implementations as built-ins: rejected until bundled-file loading and per-platform script execution are approved.
