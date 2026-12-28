# ADR-005: Preserve the 384-dimensional embedding contract for documents

- **Status:** Proposed (pending owner approval)
- **Date:** 2026-12-28
- **Decision owners:** DORAI AI maintainers

## Context

The existing embedding contract is 384-dimensional dense vectors from Cloudflare Workers AI `@cf/baai/bge-small-en-v1.5` (`CloudflareEmbeddingClient.kt:71-72`, Worker `index.js:18-19`), stored in Supabase pgvector `vector(384)` with an HNSW cosine index and used by memory retrieval. Phase 1 found the dimension is declared in three places but not consistently enforced: the KMP client does not validate the vector length, Worker memory upsert accepts any array, and tests mock 2/3-dimensional vectors. The specification requires preserving the existing 384-dimensional contract unless a documented compatibility review and approved migration justify a change.

## Decision (proposed)

1. Keep 384 dimensions strictly; no silent dimension changes.
2. Validate length == 384 in the KMP embedding client and Worker endpoints (embeddings response, memory upsert, document chunk upsert).
3. Reuse the same embedding pipeline for document chunks; no separate document embedding model/dimension in the first iteration.
4. Add tests asserting the 384-dim contract end-to-end (parser, client, Worker handlers); existing 2/3-dim mocks are updated/clarified as parser-shape tests only.
5. Any future dimension change requires a written compatibility review, a dual-read/migration plan, and explicit owner approval (new ADR).

## Consequences

- Memory and document vectors are compatible and share pgvector cosine search semantics.
- Chunk length must stay within the embedding model's input limit; batching/chunk budgeting is a pipeline concern.
- Validation may surface embedding provider errors earlier; failure handling stays graceful/retryable.

## Rejected alternatives

- Switch to a different embedding model/dimension: rejected for now (would require pgvector schema migration and re-embedding all memories).
- Skip validation and rely on database errors: rejected (silent failures, mixed dimensions).
