# Development Log

Concise, factual log of substantial work. Append new entries; do not invent past work.

## 2026-12-28
- Document Intelligence Phase 4 first slice (branch `feat/document-intelligence-pipeline`): added plain-text document pipeline in `composeApp/.../documents/` (validator with NUL/UTF-8/size/MIME checks, extractor, grapheme-safe chunker, 384-dim embedding contract + client/Worker validation with finite checks, SQLDelight schema v2 `documentEntity`/`documentChunkEntity` with `1.sqm` migration, in-memory fallback, pipeline with exception/cancellation handling and chunk cap, retriever with citations and corrupt-chunk skipping, untrusted prompt renderer with sanitized fence labels/metadata, 7-day runtime retention sweeper invoked at app start). Shared `AppDatabaseHolder`/`DocumentStore` DI. Added unit + SQLite migration tests; docs `docs/features/document-intelligence.md`. D1–D3 approved; ADR-002/003/004 accepted. Not yet wired to chat/UI.
- Document Intelligence Phase 2 + Phase 3 (docs-only): added gap analysis + proposed decisions (`docs/architecture/document-intelligence-gap-analysis.md`) and design docs `DOCUMENT-INTELLIGENCE-ARCHITECTURE.md`, `DOCUMENT-PROCESSING-PIPELINE.md`, `AI-SERVICES-ARCHITECTURE.md`, `SKILLS-INTEGRATION.md`, `DATA-PRIVACY-AND-RETENTION.md`, `AI-PROVIDER-CAPABILITIES.md`; added proposed ADRs 002–005 (pipeline, retention scope, cloud memory path consolidation, 384-dim embedding contract). No runtime code changed.

## 2026-12-26
- Added chat empty-state suggestion mixing: local recent sent prompts (stored in app settings) + mode default prompts, deduped with fallback. Recorded on send; recent prompts cleared when all conversations are cleared. (branch `feat/chat-empty-state-suggestions`)
- Read-only workspace audit (this session): confirmed Android network security config restricts cleartext to localhost/127.0.0.1/10.0.2.2; `AUDIT_TRACKER.md` ignored/untracked; no TODO/FIXME markers found in source globs; identified stale `docs/android-update-manifest.schema.json` patterns and missing project-memory docs; fixed schema and added minimal architecture/decisions/log docs.
