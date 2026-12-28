# ADR-003: Runtime document data retention and deletion scope

- **Status:** Accepted (2026-12-28; D1 approved)
- **Date:** 2026-12-28
- **Decision owners:** DORAI AI maintainers

## Context

The specification requires respecting an existing "seven-day runtime data deletion policy" and distinguishing runtime data from AI memory. Phase 1 audit found no implementation or definition of that policy in the repository; only a plan-doc reference exists (`docs/plans/settings-ui-ux-redesign-plan.md:15,77`). The only 7-day TTL in code is File Review accepted-backup retention (`FileReviewEngine.kt:535-539`). AI memory currently has no TTL and is user/agent-managed.

## Decision (proposed)

1. Define **runtime document data** as: uploaded document source copy, extracted text, OCR text, chunk rows, chunk embeddings, derived summaries/answer cache, and temporary processing files for the document pipeline.
2. Apply a **7-day TTL from `lastAccessedAt`** to runtime document data only; sweeps run on app start/background and (when cloud documents exist) via a scheduled Worker trigger.
3. Explicit document deletion immediately cascades to source copy, chunks, embeddings, cache, and temp files.
4. **Exclude AI memory** (`MemoryStore` and cloud `memories`) from the document TTL; memory lifecycle/retention is unchanged and memory deletion stays user-initiated.
5. Conversations/settings/credentials keep their existing lifecycle. Document-derived answers retained in a conversation remain conversation data.
6. Confirm with the owner whether the referenced existing 7-day policy applies to another (non-document) runtime path before touching it.

## Consequences

- Document data is bounded and predictable; privacy risk from processed documents is limited.
- No silent change to AI memory or conversation retention.
- Requires a sweep scheduler and deletion verification tests.
- If owner defines "runtime data" differently, this ADR must be superseded, not edited.

## Rejected alternatives

- Apply 7-day TTL to AI memory: rejected (would silently change memory retention policy).
- Rely only on user-initiated deletion: rejected (spec requires retention enforcement).
- Store document blobs indefinitely in conversation rows: rejected (privacy, size, 1 MB row cap).
