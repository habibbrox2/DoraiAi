# Document Intelligence (local pipeline — first slice)

**Last verified:** 2026-12-28

DORAI AI has a local Document Intelligence pipeline for plain-text-family documents, wired into chat: attach a document from the attach sheet, see its processing status, ask questions grounded in it with citations, and delete it. It implements the architecture approved in [DOCUMENT-INTELLIGENCE-ARCHITECTURE.md](../architecture/DOCUMENT-INTELLIGENCE-ARCHITECTURE.md) and [ADR-002](../architecture/architecture-decisions/ADR-002-document-intelligence-pipeline.md).

## Behavior

### Supported documents (first slice)

- Plain-text family: `txt`, `text`, `log`, `md`/`markdown`, `csv`, `tsv`, `json`, `xml`, `yaml`/`yml`, `ini`, `cfg`, `conf`, `properties`.
- Rejected with a clear reason: PDF, DOCX/DOC, XLSX/XLS, PPTX/PPT, and image documents (not yet supported).
- Limits: 1 MB per document (`DocumentValidator.MAX_DOCUMENT_BYTES`), non-empty, strict UTF-8, no NUL bytes; declared binary MIME types are rejected even when the filename looks like text.
- Filenames are sanitized (path segments and control characters removed; fallback `document.txt`).

### Pipeline

`DocumentPipeline.ingest(documentId, fileName, mimeType, bytes)` runs validate → extract → chunk → embed → index:

1. **Validate** (`DocumentValidator`) and compute SHA-256.
2. **Extract** (`PlainTextExtractor`): strict UTF-8, strip BOM, normalize newlines, detect `bn`/`en` language.
3. **Chunk** (`DocumentChunker`): deterministic character budget (default 1,000 chars with 150-char overlap); boundaries never split surrogate pairs, combining marks (including Bengali vowel signs), ZWJ emoji sequences, regional-indicator flags, skin-tone modifiers, keycaps, or Indic virama conjuncts. `maxChars` is a soft cap for indivisible clusters.
4. **Embed** via `DocumentEmbedder` and enforce the 384-dimensional contract (`EmbeddingContract`).
5. **Index** chunks into the local `DocumentStore` and mark the document `READY`.

Failures persist a `FAILED` document with an error message and no chunks. Re-ingesting the same id increments `revision` and replaces chunks.

### Storage

- SQLDelight schema v2 adds `documentEntity` and `documentChunkEntity` (`documents.sq`; migration `1.sqm` upgrades existing v1 installs in place).
- Embeddings are stored as JSON float arrays; `SqlDocumentStore` cascades chunk deletion explicitly because SQLite foreign keys are not enabled consistently across drivers.
- Platforms without SQLite (Wasm) use `InMemoryDocumentStore`.
- `AppDatabaseHolder` shares one `DoraIDatabase` between conversation storage and documents; `DocumentStore` is provided through Koin.

### Retrieval, prompt fencing & deletion

- `DocumentRetriever` embeds the query (384-dim), scores `READY` chunks by cosine similarity, filters by document ids/threshold/top-k, returns `RetrievedChunk` with `DocumentCitation`, and refreshes `lastAccessedAt` for hit documents.
- `DocumentPromptRenderer.renderDocumentQaSection` wraps every excerpt in `PromptFences.untrusted("document:<id>")`, includes the standing untrusted-data rule, citation instructions and a no-tool-authorization rule; returns empty for no chunks.
- `DocumentRetentionPolicy.TTL_MS = 7 days`; `DocumentRetentionSweeper` deletes runtime document data last accessed at/after the TTL boundary and never touches AI memory (ADR-003). `ChatViewModel` invokes the sweep at app start (best-effort, background); UI document ingestion wiring is still pending.

### Chat/UI wiring

- **Attach sheet → Add document:** opens the FileKit picker restricted to the supported text-family extensions; chat text attachments keep their existing inline behavior.
- **Document chips above the composer:** show the document name and localized status (`Processing…` / `Ready` / `Failed`) with a remove action that deletes the document and its derived chunks (never touches AI memory).
- **Ask with citations:** a turn includes every `READY` document as `documentIds`; `RemoteDataRepository` retrieves top-4 chunks (2.5 s budget), renders the untrusted-fenced `DocumentPromptRenderer` section into the system prompt, and the model is instructed to cite `[document:name chunk N]`.
- **Embedder:** `CloudflareDocumentEmbedder` reuses the configured Cloudflare Account ID / API Token and validates 384 dimensions; if not configured, ingestion persists a `FAILED` document with a clear error.
- New UI strings exist in English and Bengali (`values/` + `values-bn/`), validated by `scripts/validate-locales.ps1`.

### Not yet implemented

- Document source panel, extracted-text preview/summary, and export.
- PDF/Office/image extraction; Bangla-capable OCR.
- Cloud document storage/sync; Worker `/v1/rag/*` remains unused.
- Local/on-device models do not receive the document Q&A section (remote-only prompt variant).
- Structured outputs and capability-aware provider selection.

## Key Files

| File | Purpose |
|---|---|
| `composeApp/src/commonMain/kotlin/com/dorai/ai/documents/DocumentModels.kt` | Formats, statuses, document/chunk/extraction models |
| `.../documents/DocumentValidator.kt` | MIME/extension/UTF-8/size validation + filename sanitize |
| `.../documents/PlainTextExtractor.kt` | UTF-8 extraction, BOM/newline normalization, language detect |
| `.../documents/DocumentChunker.kt` | Grapheme-safe overlapping chunking |
| `.../documents/EmbeddingContract.kt` | 384-dim validation + cosine similarity |
| `.../documents/DocumentStore.kt` | Store contract, in-memory implementation, factory |
| `.../documents/SqlDocumentStore.kt` | SQLDelight-backed document/chunk store |
| `.../documents/DocumentPipeline.kt` | Ingest orchestration + failure handling + `DocumentEmbedder` |
| `.../documents/DocumentRetriever.kt` | Semantic retrieval, citations, last-access refresh |
| `.../documents/DocumentPromptRenderer.kt` | Untrusted-fenced prompt section + citation rules |
| `.../documents/DocumentRetention.kt` | 7-day TTL policy + sweeper |
| `composeApp/src/commonMain/sqldelight/com/dorai/ai/db/documents.sq` | Schema v2 tables/queries |
| `composeApp/src/commonMain/sqldelight/com/dorai/ai/db/1.sqm` | Migration v1→v2 |
| `.../documents/CloudflareDocumentEmbedder.kt` | Production embedder adapter (Cloudflare credentials + 384-dim validation) |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/AppModule.kt` | Shared database holder, `DocumentStore`/`DocumentEmbedder`/sweeper DI |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/data/RemoteDataRepository.kt` | Document ingest/list/delete + per-turn document Q&A prompt injection |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/data/ChatSystemPromptBuilder.kt` | Optional `documentQaSection` parameter |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/chat/ChatViewModel.kt` | `addDocument` / `removeDocument`, document list load, selected ids on ask |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/chat/DoraiChatScreenConnected.kt` | Document picker launcher + attach sheet "Add document" row |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/chat/ChatDetailPane.kt` | Document status chips above composer |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/network/CloudflareEmbeddingClient.kt` | Client-side 384-dim validation |
| `cloud/dorai-cloud-api/src/index.js` | Worker 384-dim validation on embeddings/memory upsert |

## Tests

- `composeApp/src/commonTest/kotlin/com/dorai/ai/documents/` — validator, extractor, chunker, embedding contract, stores, pipeline, retriever, prompt renderer, retention sweeper.
- `composeApp/src/commonTest/kotlin/com/dorai/ai/network/CloudflareEmbeddingDimensionsTest.kt`, `.../documents/CloudflareDocumentEmbedderTest.kt`.
- `composeApp/src/commonTest/kotlin/com/dorai/ai/data/ChatSystemPromptBuilderTest.kt` — document Q&A section placement.
- `composeApp/src/desktopTest/kotlin/com/dorai/ai/ui/chat/ChatViewModelDocumentTest.kt` — add/remove document, failure state, ask document ids.
- `composeApp/src/desktopTest/kotlin/com/dorai/ai/documents/SqlDocumentStoreTest.kt` — SQL round-trip, cascade delete, retention, v1→v2 migration.

Run:
- `./gradlew :composeApp:desktopTest --tests "com.dorai.ai.documents.*"`
- `./gradlew :composeApp:desktopTest --tests "com.dorai.ai.network.CloudflareEmbeddingDimensionsTest"`

## Limitations

- Local-only and not yet hooked into chat responses or a document UI.
- No scheduled retention sweep caller yet; `DocumentPipeline.delete`/`DocumentRetentionSweeper` are ready for wiring.
- Only TEXT-family documents are accepted; other formats fail validation intentionally.
- Large-document streaming/extraction and PDF rasterization are not part of this slice.
- Embedding is sequential per chunk; a single document is capped at 1 MB / 1,500 chunks to stay inside the Worker's daily embedding quota. Batch embedding is future work.
- The retention sweep is scheduled at app start only; document ingestion/UI is not wired yet, so expired rows only exist once a future caller ingests them.
