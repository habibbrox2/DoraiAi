# Public API Expansion Notes — Development & Open Data

**Last verified:** 2026-12-17
**Status:** Implemented 2026-12-17 — all six verified candidates below shipped as agent tools in `PublicApiTools.kt` (27-tool pack). Endpoint behavior was live-checked on the date above; re-verify before extending, because keyless tiers and paths change.

Source list: <https://github.com/public-apis/public-apis> (Development and Open Data sections). Integration target if approved: `composeApp/src/commonMain/kotlin/com/dorai/ai/tools/publicapi/PublicApiTools.kt` — fixed HTTPS host allowlist, percent-encoded/validated inputs, EN+BN `Res.string.*` names/descriptions, group switch `public_api_tools`, bounded responses (128 KB read cap, 20K tool-result truncation downstream).

## Development — verified candidates

| Proposed tool | Host / endpoint | Verified call (2026-12-17) | Suggested parameters | Risks / notes |
|---|---|---|---|---|
| `search_js_libraries` | `api.cdnjs.com` — `GET /libraries/{name}` | `GET /libraries/jquery?fields=name,version,latest,description` → 200 JSON | `name` (required, slug), `fields` optional | Response is small. Validate slug pattern before path interpolation. |
| `get_test_post` | `jsonplaceholder.typicode.com` — `GET /posts/{id}` | `GET /posts/1` → 200 JSON | `id` (1–100) | **Test-data only** — fake placeholder data, never present it as real facts. Low user value; include only if a demo/test tool is wanted. |

Other Development entries from the list that still need endpoint verification before use: GitHub API (`api.github.com`, unauthenticated rate limits apply), APIs.guru (full list payload is too large for the 128 KB cap — needs a per-provider endpoint), base64hub (endpoint shape unverified).

## Open Data — verified candidates

| Proposed tool | Host / endpoint | Verified call (2026-12-17) | Suggested parameters | Risks / notes |
|---|---|---|---|---|
| `search_openalex_works` | `api.openalex.org` — `GET /works` | `GET /works?search=artificial intelligence&per-page=2` → 200 JSON | `query`, `limit` 1–5 | Keyless requests share a small daily budget per IP (server notice says so). Default payload is huge — always request `select=id,title,doi,publication_year,cited_by_count` to stay bounded. |
| `search_crossref_works` | `api.crossref.org` — `GET /works` | `GET /works?query=artificial intelligence&rows=2&select=DOI,title,author,published` → 200 JSON | `query`, `limit` 1–5 | Small with `select`. No key. |
| `search_archive_items` | `archive.org` — `GET /advancedsearch.php` | `...?q=mediation&fl[]=identifier&fl[]=title&output=json&rows=2` → 200 JSON | `query`, `limit` 1–10 | Encode `fl[]` brackets. Keep `rows` small; `numFound` can be large but docs list stays small. |
| `get_openfda_drug_label` | `api.fda.gov` — `GET /drug/label.json` | `GET /drug/label.json?search=aspirin&limit=1` → 200 JSON (~large label text) | `search`, `limit` 1 | Label payloads are very large — a single `aspirin` label measures ~132 KB, above the shared 128 KB read cap (which truncated the JSON and failed the call). This tool therefore reads up to 512 KB; the downstream 20K tool-result truncation still bounds what reaches the model. The openFDA disclaimer ("do not rely on openFDA for medical decisions") is surfaced in the tool description. |

## Explicitly excluded after re-check (2026-12-17)

| API | Reason |
|---|---|
| Census.gov API | Now returns "Missing Key" without an `api_key` — no longer key-free for this use. |
| DataUSA | `/api/data?...&year=latest` returned 404 — endpoint shape unverified/changed. |
| Interpol Red Notices | `ws-public.interpol.int` returned 403 to this client. |
| SEC EDGAR `company_tickers.json` | Path returned 404 (`data.sec.gov/files/...`); EDGAR also requires a declared User-Agent with contact info, which the shared tool client does not provide. |
| APIs.guru full list | Payload exceeds the tool response cap; needs a narrower endpoint first. |

## Implementation checklist (when approved)

1. Re-verify each endpoint live on the implementation day; confirm no key is required.
2. Add URL builders + host allowlist entries in `PublicApiTools.kt`; validate every user value (slug/id/query) before interpolation.
3. Add EN + BN Compose Resources strings (`tool_<name>_name/_description`) and refresh `scripts/locale-coverage-baseline.json` (EN and BN counts must stay equal; Bengali strings must be NFC-stable — decomposed `য়/ড়/ঢ়`).
4. Add URL-builder/encoding tests in `PublicApiToolsTest.kt`; update the tool count.
5. Update `docs/features/tools.md` table and `CHANGELOG.md`.
6. Run focused tests (`PublicApiToolsTest`, locale parity/coverage), then `spotlessApply`/`spotlessCheck` once on the final tree.

## Related shipped tools

See `docs/features/tools.md` ("Public API tools (key-free)") for the 27 tools already integrated, including Finance, Government, Development and Open Data batches added 2026-12-17.
