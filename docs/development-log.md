# Development Log

Concise, factual log of substantial work. Append new entries; do not invent past work.

## 2026-12-26
- Added chat empty-state suggestion mixing: local recent sent prompts (stored in app settings) + mode default prompts, deduped with fallback. Recorded on send; recent prompts cleared when all conversations are cleared. (branch `feat/chat-empty-state-suggestions`)
- Read-only workspace audit (this session): confirmed Android network security config restricts cleartext to localhost/127.0.0.1/10.0.2.2; `AUDIT_TRACKER.md` ignored/untracked; no TODO/FIXME markers found in source globs; identified stale `docs/android-update-manifest.schema.json` patterns and missing project-memory docs; fixed schema and added minimal architecture/decisions/log docs.
