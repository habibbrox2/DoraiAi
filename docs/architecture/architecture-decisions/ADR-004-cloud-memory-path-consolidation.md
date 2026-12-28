# ADR-004: Consolidate cloud memory/vector path on the first-party Worker + Supabase

- **Status:** Accepted (2026-12-28; D2 approved)
- **Date:** 2026-12-28
- **Decision owners:** DORAI AI maintainers

## Context

Two divergent cloud memory paths exist:
1. Legacy `SupabaseVectorStore` (currently wired into chat): targets legacy `dorai_memories` + `match_memories`, writes **plaintext** memory content, and sends the Supabase anon key as bearer (`RemoteDataRepository.kt:254-304`, `SupabaseVectorStore.kt:21-88`).
2. First-party `DoraiCloudClient` + Cloudflare Worker `/v1/memories*` + Supabase `memories` (`content_ciphertext`, `content_iv`, `embedding vector(384)`) with RLS `auth.jwt()->>'sub'`, but its memory/embedding methods currently have no production callers.

The migration `supabase/migrations/20261127130000_reset_dorai_cloud_firebase.sql` defines the RLS-scoped `memories` table and `match_user_memories` RPC; `dorai-cloud-runtime.md:78-79` states the legacy tables were removed.

## Decision (proposed)

1. Make the first-party Worker/Supabase path authoritative for embeddings, memory write-through, and retrieval.
2. Disable the legacy plaintext `SupabaseVectorStore` write/read path behind a migration flag; do not delete existing data silently. Document a read-only deprecation or owner-approved migration.
3. Reuse Worker `/v1/embeddings` (384-dim, server-held token) and `/v1/memories*` (ciphertext + RLS); do not change the vector dimension or vector database.
4. Keep BYO-key mode only if explicitly required by product; if kept, fix it to ciphertext, user JWT/RLS, and the current schema.
5. Existing `memories` table is preserved; document tables are a future additive migration, not a replacement.

## Consequences

- Removes plaintext memory upload; aligns with the documented zero-knowledge/RLS model.
- Users of the legacy path may need a compatibility flag or explicit migration.
- Requires Worker/Supabase integration tests (RLS, ciphertext, dimension checks) and a rollback flag.
- No vector DB migration.

## Rejected alternatives

- Keep both paths active: rejected (plaintext exposure + inconsistent schema).
- Migrate to Cloudflare Vectorize: rejected (new store, loss of existing RLS isolation, unnecessary migration).
- Silently drop legacy tables: rejected (data-loss risk; requires owner approval/migration plan).
