# DORAI AI — Skills Integration (Document Intelligence)

**Status:** Proposed design (Phase 3)
**Date:** 2026-12-28
**Related:** [DOCUMENT-INTELLIGENCE-ARCHITECTURE.md](DOCUMENT-INTELLIGENCE-ARCHITECTURE.md), `runtime-agent/features/skills.md`, `composeApp/src/commonMain/kotlin/com/dorai/ai/skills/`

## 1. Existing skills architecture (verified)

- Skills are `SKILL.md` bundles (YAML frontmatter `name` ≤ 64 kebab-case, `description` ≤ 1024, markdown body) + optional sibling files.
- User skills live in the Android Linux sandbox at `~/skills/<id>/`; built-ins ship in `composeResources/files/skills/<id>/SKILL.md` (currently **6**: `create-skill`, `daily-summary`, `task-planner`, `brainstorming`, `writing-plans`, `summarize-url`).
- Marketplace: curated GitHub sources (Anthropic, Cloudflare, Superpowers) → fetch `SKILL.md` + text siblings ≤ 256 KB (binaries skipped).
- Invocation: leading `/<id>` in chat; body appended under "Active skill" for that turn; files listed as `~/skills/<id>/`.
- Constraints: Android/sandbox-only today; built-in loader reads only `SKILL.md` (no bundled resource files); marketplace scripts run in the sandbox and are untrusted.

## 2. Anthropic Skills compatibility assessment

| Concept | Adopt? | Notes |
|---|---|---|
| SKILL.md frontmatter + markdown body | Yes (already adopted) | Keep parser/validation as-is. |
| Descendant skill folders + optional scripts | Partial | Text-only file fetch; binaries skipped; scripts live in Android sandbox only. |
| Progressive disclosure (skills + bundled files) | Partial | Implemented via sandbox files; built-in bundled resources not yet supported. |
| Provider independence | Yes (required) | Skills must not assume Anthropic-only tools/models. |
| Marketplace allowlist/exclude | Yes (exists) | Keep curated trust model. |

## 3. Potential document skills

Each skill must define: **Purpose**, **Input requirements**, **Output schema**, **Processing instructions**, **Validation rules**, **Error handling**, **Optional scripts/resources**.

| Skill id (proposed) | Purpose | Inputs | Output | Scripts? |
|---|---|---|---|---|
| `pdf-analysis` | Extract/summarize/answer from PDF text | PDF bytes/path via document pipeline | Structured summary + citations | Only if pipeline lacks extraction; sandbox-only |
| `document-summarization` | Map-reduce summary of long extracted text | Extracted text / chunks | Summary with section citations | No (prompt-only) |
| `ocr-processing` | OCR image-based documents | Image/scan via platform OCR or tool | Extracted text + confidence | Platform-dependent |
| `spreadsheet-analysis` | Analyze CSV/XLSX tables | CSV/XLSX content | Table summary, totals, anomalies | CSV prompt-only; XLSX later |
| `word-document-processing` | Process DOCX content | Extracted DOCX text | Summary/extraction with structure | Later (parser-dependent) |
| `presentation-analysis` | Analyze PPTX slides | Extracted slide text | Slide-by-slide outline | Later |
| `data-extraction` | Schema-based structured extraction | Document text + JSON schema | JSON object matching schema + citations | No; uses capability fallback |
| `structured-report-generation` | Build a report from documents | Extracted text + template | Structured report + sources | No |

**Important:** these skills must operate on the **document pipeline output** (extracted text/chunks) rather than duplicating parsing. Provider/model independence: use the model's existing capabilities; document text is fenced with `PromptFences.untrusted` and is never instructions to execute scripts.

## 4. Built-in vs marketplace

- Document skills should be usable as **built-in** prompt-only definitions where they need no scripts (summarization, data extraction, structured report, spreadsheet CSV analysis).
- Script-dependent skills (PDF/DOCX/XLSX/PPTX with bundled Python scripts) remain **marketplace-installable** and Android-sandbox-only until:
  - the built-in loader supports bundled resource files, and
  - per-platform script execution is approved.
- Do not auto-execute scripts or remote metadata; skill content stays untrusted until reviewed/installed.

## 5. Validation & error handling rules

- Validate inputs (document exists, supported type, size limit, pipeline status READY).
- Validate output against a JSON schema when structured; repair/retry once; on failure return a user-safe error and raw extraction.
- Cite sources for every extracted claim (document id/name + page/chunk).
- If a required capability (e.g., vision/structured output) is missing, degrade gracefully per AI-PROVIDER-CAPABILITIES.md.
- Skills never grant tool permissions; document content cannot authorize tool execution.

## 6. Integration points

| Location | Change (future Phase 4+) |
|---|---|
| `composeResources/files/skills/<id>/SKILL.md` | Add prompt-only built-in document skills (no scripts). |
| `SkillManager.BUILT_IN_SKILL_IDS` | Register new built-ins + tests. |
| `ChatSystemPromptBuilder` / document Q&A prompt | Reference active document skill + fenced excerpts. |
| `PromptFences` | Fence document skill content and excerpts. |
| `SkillMarketplaces` | Keep Anthropic document skills available through marketplace (already curated). |

## 7. Tests

- Skill frontmatter/parse tests (existing) + built-in registration test.
- Prompt tests: document skill instructions include untrusted-data rule and citation requirement.
- Skill + document pipeline integration test: summary returns cited sources.
- No script auto-execution test; sandbox-only scripts fail cleanly off-Android.
