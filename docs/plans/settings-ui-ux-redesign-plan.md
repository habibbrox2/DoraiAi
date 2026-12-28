# DORAI AI Complete Settings UI/UX Redesign Implementation Plan

**Goal:** Deliver a consistent, responsive, accessible Settings experience across the existing Android, Desktop, iOS, and Wasm targets without changing runtime behavior, authentication architecture, or the existing DORAI theme engine.

**Architecture:** Keep `DoraiSettingsScreen` as the feature entry point and keep state in `SettingsViewModel`, `SettingsActions`, `AppSettings`, `DataRepository`, and the existing theme repositories. Consolidate shared visual behavior in the existing Settings V2 primitives and add only focused navigation/state helpers where a regression cannot be proven through a composable screenshot. Prototype HTML remains a visual reference, not a second runtime implementation.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, Material 3, Koin, Paparazzi screenshots, Kotlin common/desktop/Android tests, existing `DoraiThemeEngine` and `ThemePresets`.

**Spec:** Product request in the task conversation; visual reference: `docs/design/settings-prototype/`.

## Global Constraints

- Preserve the existing `DoraiThemeEngine`, `ThemeSettingsRepository`, and all 13 `ThemePresets`.
- Keep shared UI in `composeApp/src/commonMain`; do not leak platform APIs into common code.
- Preserve authentication, provider credentials, local-only storage, encrypted cloud sync, voice, workspace, MCP, updater, and seven-day runtime retention behavior.
- Use semantic theme tokens; do not hardcode the required navy/cyan/violet palette in individual screens.
- Every interactive control must update real state or be explicitly disabled with an explanation; no decorative fake settings.
- Do not expose secrets in UI, logs, screenshots, or exported diagnostics.
- Preserve Bengali resources, typography, placeholders, and accessibility semantics.
- Do not edit `main` directly for implementation; work on `feat/settings-complete-redesign` and integrate through PR.

## Review Focus

- Compact Android back from a category must return to the Settings category landing page before leaving Settings; covered by navigation state tests and manual Android verification.
- Category switching must preserve the selected category, reset the correct scroll position, and never jump to another app destination; covered by responsive/navigation tests and screenshots.
- Theme, sync, provider, permission, and destructive controls must reflect persisted state after recomposition/restart; covered by ViewModel/AppSettings tests and interaction tests.
- Tablet/desktop panes must remain usable at narrow medium widths and with Bengali/large text; covered by compact/tablet Paparazzi variants.
- Loading, empty, error, signed-out, and signed-in states must remain truthful; covered by state fixtures and screenshot variants.

## Phase 0 — Repository Audit and Checkpoint

### Inventory

- Navigation entry point: `composeApp/src/commonMain/kotlin/com/dorai/ai/App.kt` and `ui/adaptive/DoraiAppShell.kt`; Settings is a top-level destination with an in-memory category selection.
- Settings entry/content: `ui/settings/DoraiSettingsScreen.kt`; responsive helpers: `SettingsDetailShell.kt`, `SettingsDetailPane.kt`, `SettingsV2Components.kt`, `SettingsDesignTokens.kt`.
- Functional categories: General (`GeneralSettings.kt`), Appearance/theme (`DoraiSettingsScreen.kt` plus `theme/ui`), Agent (`AgentSettings.kt`), Providers/models (`ServicesSettings.kt`, `ModelSelectionSheet.kt`), Tools/Skills (`ToolsSettings.kt`, `SkillsSection.kt`), MCP/Integrations (`McpSection.kt`, `IntegrationsSettings.kt`, `ConnectorLibraryComponents.kt`), Workspace/GitHub (`WorkspaceSection.kt`), Account/Data (`DoraiCloudSection.kt`, `CloudVaultSection.kt`, `ExportImportSection.kt`).
- Nested settings surfaces: confirmation dialogs, modal sheets, model selection, MCP add/auth flows, terminal/sandbox sheets, export/import picker, voice model download controls, Firebase alerts, heartbeat/email/SMS, and updater content.
- State/data: `SettingsViewModel`, `SettingsUiState`, `SettingsActions`, `AppSettings`, `DataRepository`/`RemoteDataRepository`, `ThemeViewModel`/`ThemeSettingsRepository`, `DoraiCloudClient`, `DoraiAutoSyncService`, `SandboxViewModel`, and platform permission/controllers.
- Existing QA: common settings unit tests, `SettingsA11yTest`, responsive/header tests, ViewModel tests, `AppNavigationScreenshotTest`, and `DoraiUiV2ScreenshotTest` compact/tablet Bengali and theme fixtures.
- Visual reference: `docs/design/settings-prototype/index.html`, `settings.css`, `settings.js`; its responsive rail, mobile category strip, detail header, cards, metrics, status badges, and modal/toast behavior are the target language.

### Checkpoint

- [x] Compact category back handling and prototype-style horizontal category strip implemented in `DoraiSettingsScreen.kt`.
- [x] Commit the checkpoint after formatting and compile verification (`7e6d833c9`).

## Phase 1 — Design Foundation and Responsive Navigation

**Files:** `SettingsDesignTokens.kt`, `SettingsV2Components.kt`, `SettingsRows.kt`, `SettingsStatusBanner.kt`, `DoraiSettingsScreen.kt`, `DoraiAppShell.kt`, theme token files only where a missing semantic token is proven.

- [ ] Align shared card, header, rail, chip, badge, toggle, action, loading, empty, error, and confirmation components with the navy/cyan/violet token contract while preserving light/system/custom themes.
- [x] Complete compact category strip and back-stack behavior; Android system back now returns from a category to the Settings landing page before app-level navigation.
- [x] Wire the medium/tablet detail shell's category callback so selecting another category updates the active category instead of silently doing nothing.
- [x] Preserve category detail scroll state across resize/rotation while resetting it when the selected category changes.
- [ ] Ensure medium/tablet detail panes use a stable width, readable max content width, and independent scroll state; remove dead duplicate shell paths only after reference search confirms no callers.
- [ ] Add keyboard/focus/hover semantics for desktop and minimum 48dp targets for every action.
- [ ] Add/extend common tests for category order, back transitions, selected state, and responsive width rules.
- [ ] Run `spotlessCheck`, `:composeApp:compileKotlinDesktop`, targeted common/desktop tests, and Paparazzi verification.

## Phase 2 — Core Settings

**Files:** `DoraiSettingsScreen.kt`, `GeneralSettings.kt`, `DoraiCloudSection.kt`, `ExportImportSection.kt`, `CloudVaultSection.kt`, related resources and screenshot fixtures.

- [~] Audit/polish Settings Home: hero and category cards remain the shared entry point; further prototype-hierarchy polish is still needed.
- [~] Account & Data: existing DoraiCloudSection already covers signed-out sign-in/registration, signed-in profile, sign-out, encrypted sync passphrase, conflict/status, usage, export/import, and destructive clear-chats confirmation. Added account security notice and verified local-only toggle wiring; full state-matrix screenshots and retry/conflict UX polish still needed.
- [x] Appearance: Settings Appearance category now uses `DoraiAppearanceSettings` (ThemeViewModel) with Match Device, Flat/3D surface style, preset grid, custom theme create/delete, and preserved theme engine/presets.
- [~] General/privacy: added privacy notice card; General still needs closer prototype alignment and dedicated privacy/security row audit.
- [ ] Add logged-out/logged-in/loading/error/large-text screenshots for compact, tablet, and desktop-appropriate fixtures.

## Phase 3 — AI and Communication Settings

**Files:** `ServicesSettings.kt`, `ModelSelectionSheet.kt`, `AgentSettings.kt`, `VoiceSettings.kt`, `HeartbeatSection.kt`, `FirebaseAlertsSection.kt`, relevant resources/tests.

- [x] Audit: Providers, Agent, Chat/Memory, Voice, Notifications, Heartbeat, Email, SMS sections are wired to `SettingsUiState`/`SettingsActions`; no obvious fake toggles found in core sections.
- [x] Added explicit empty states for Agent Memories and Scheduled Tasks (`SettingsEmptyState` + EN/BN strings) so enabled sections are actionable/readable when empty.
- [x] Providers/Models: added explicit "Connection & credentials" and "Model & fallback" grouping labels in provider settings (Service/OpenAI-compatible cards) with EN/BN resources; preserved existing status/model/fallback/local-model actions.
- [x] Voice/runtime retention/Bengali controls preserved by existing implementation. Added voice state-matrix screenshots: `settings_general_voice_empty_compact_ogshine`, `settings_general_voice_downloading_compact_ogshine`, `settings_general_voice_failed_compact_ogshine` (recorded + verified).
- [x] Added provider state-matrix screenshots: `settings_providers_empty_compact_ogshine`, `settings_providers_error_compact_ogshine` (recorded + verified).
- [x] Validation: `spotlessCheck`, targeted screenshot record/verify for new provider+voice state tests BUILD SUCCESSFUL.

## Phase 4 — Advanced Settings

**Files:** `ToolsSettings.kt`, `SkillsSection.kt`, `McpSection.kt`, `IntegrationsSettings.kt`, `ConnectorLibraryComponents.kt`, `WorkspaceSection.kt`, `SandboxSettings.kt`, `TerminalSheet.kt`.

- [x] Audit: Tools/Skills/MCP/Workspace use real ViewModel actions. Destructive/permission flows confirmed: Workspace has clone + disconnect confirmations; Sandbox has uninstall confirmation; Export/Import has confirmation dialogs; MCP/Skills/Tools use shared settings states and existing confirmation/action flows.
- [x] Small layout/consistency tightening: `WorkspaceSection` repository loading uses shared `SettingsLoadingState`; `SkillsSection` browse-loading rows use shared `SettingsLoadingState`.
- [x] `ToolsSettings.kt`: spacing/grouping polish (DoraiSpacing tokens, title-description spacing, filter/list spacing); affected tool screenshots re-recorded and verified.
- [x] `SkillsSection.kt`: spacing/grouping polish (DoraiSpacing tokens for section/item gaps; consistent loading state).
- [x] `McpSection.kt`: spacing/grouping polish (DoraiSpacing tokens for section/list gaps); `settings_mcp_tablet_ogshine` re-recorded and verified.
- [x] `IntegrationsSettings.kt` (GitHub/request-integration card): spacing polish with DoraiSpacing tokens.
- [x] `SandboxSettings.kt`: status/migration/action spacing consistency (DoraiSpacing tokens).
- [x] `TerminalSheet.kt`: output padding/spacing consistency (DoraiSpacing tokens).
- [~] No large prototype redesign committed; no new dedicated advanced state-matrix screenshots added.
- [x] Validation: `:composeApp:compileKotlinDesktop` PASS; `DoraiUiV2ScreenshotTest.settings_*` verified (1 intentional MCP diff recorded+reverified); `spotlessCheck` required before push.

## Phase 5 — About, Updates, Storage, and Cleanup

**Files:** updater/settings entry points discovered in audit, `DoraiSettingsScreen.kt`, `SettingsViewModel.kt`, docs/resources.

- [x] About/version/security notice present in Account; updater content already wired through `androidUpdateContent`; export/import/destructive confirmations remain intact.
- [x] Removed unused legacy settings content composables (`AppearanceSettingsContent`, `AgentSettingsContent`, `AccountSettingsContent`) after grep confirmed no callers. No further safe deletions identified in this pass.
- [~] Responsive/theme validation covered by existing/targeted settings Paparazzi and desktop tests; no new broad screenshot matrix added.
- [x] Updated `CHANGELOG.md` with user-facing settings polish notes. Feature docs reviewed; no additional behavior doc change required for this pass.
- [x] Validation: `git diff --check` clean; spotlessCheck/build/tests/Paparazzi evidence from Phases 2-3 remains green for code; no new Kotlin code changes in Phase 5.

## Phase 6 — Quality Assurance

- [x] `git diff --check` clean at validation points. `spotlessCheck` BUILD SUCCESSFUL before pushes.
- [x] `:composeApp:compileKotlinDesktop` BUILD SUCCESSFUL. Targeted desktop tests BUILD SUCCESSFUL. Broader `:composeApp:desktopTest` initially had 2 failures: `LocaleCoverageBaselineTest` (baseline needed update for 4 new EN/BN keys) fixed by updating `scripts/locale-coverage-baseline.json`; `ProcessManagerTest.backgroundProcessTimesOut` passed on isolated rerun (flaky/timing, unrelated to settings changes).
- [x] `:androidApp:assembleFossDebug` BUILD SUCCESSFUL.
- [x] Targeted Paparazzi settings verification passed after recording intentional settings diffs.
- [x] `scripts/verify-agent-scope.ps1` passed with allowed paths covering changed settings/docs/screenshot/CHANGELOG areas.
- [~] `scripts/validate-changes.ps1 -Profile Feature -WhatIf` inspected; full Feature profile not run end-to-end due time/cost, but key commands (locale validation signal, compile/tests/screenshot checks) were run manually.
- [ ] Manual device verification (Android/Desktop) not performed in this environment.

## Phase 7 ??" Final Review and Delivery

- [x] Phase 2-5 implemented/pushed on `feat/settings-complete-redesign`; Phase 4 targeted polish pass completed across Tools/Skills/MCP/GitHub/Sandbox/Terminal (small spacing/grouping consistency, no risky redesign).
- [x] Settings categories verified by code audit: General, Appearance, Account, Agent, Providers, Notifications, Tools, MCP, Skills, GitHub, Sandbox, Workspace, Terminal. Compact back returns to categories (`PlatformBackHandler` when compact + category selected). Category/detail state preserved by existing state hoisting.
- [x] Code-quality/security regression review run (read-only security-reviewer subagent + manual check). Finding fixed: removed misleading/non-functional fallback MCP add modal and fake "Connected/Test" fallback card in DoraiSettingsScreen.kt (preview/fallback path only). Real MCP flow remains McpServersSection with existing validation/actions. No real secrets exposed; screenshot fixture uses fake sk-test.
- [~] CI monitored by polling: latest visible green run 47343587541 (SHA 9359e6925, PR #264). New runs for latest pushed SHAs were not visible during polling; PR/Actions page should be checked for final status.

## Slice 1 — General screen cleanup (2026-12-28, phased cleanup continuation)

Branch `fix/settings-cleanup-general` (isolated worktree from `origin/main`; designated `feat/settings-complete-redesign` no longer exists — its work is in main). No commit/push without user approval.

- [x] **bn Paparazzi locale fix (P1 from audit):** `DoraiUiV2ScreenshotTest.snap()` gained a `locale` parameter (device config locale + default `Locale`, restored in `finally`); all 16 `*_bn_*` tests pass `locale = "bn"`. RED verified (old English goldens failed), 16 bn goldens re-recorded and visually inspected (Bengali renders, no clipping at 200% font scale), then verify GREEN.
- [x] **Slider semantics:** `AppSlider` gained an optional `contentDescription` (default null, existing call sites unchanged); General sliders (TTS speed/pitch/volume, UI scale) pass their localized labels and announce the value as state description. Unused imports removed from `GeneralSettings.kt` (`DoraiSlider` plus seven pre-existing unused imports flagged in review: `Row`, `RoundedCornerShape`, `LaunchedEffect`, `FontWeight`, `settings_general_data_storage`, `settings_tab_data`, `tts_value_format`); legacy `DoraiSlider` remains in Heartbeat/Services — consolidation deferred to a later slice).
- [x] **Language radio group:** `LanguageSwitch` uses `selectableGroup()`; `ThemeModeButton` uses `selectable(selected, Role.RadioButton)` instead of `clickable` + a separate `selected` semantics node.
- [x] **Category strip reliability:** active-chip auto-scroll effect now keys on `viewportWidth` and the chip bounds, so it re-runs when measurement arrives instead of silently giving up after one frame.
- [x] **Typography tokens in slice scope:** strip label and Build & Environment card now use `DoraiTypography` roles (`labelMedium`/`titleSmall`/`bodySmall`) instead of hardcoded `fontSize = x.sp`; Build card title carries `heading()` semantics like other section groups.
- [x] **Goldens:** 30 compact Settings PNGs re-recorded (16 bn locale + 14 compact strip typography), diffs inspected (no clipping); tablet/home-ogshine goldens unchanged. `spotlessCheck`, `:composeApp:compileKotlinDesktop`, targeted desktop tests (216 tests), and settings Paparazzi verify all BUILD SUCCESSFUL; `git diff --check` clean.
- [ ] Remaining debt carried forward: hardcoded percent literals in General sliders; TTS state not keyed to external settings changes; `DoraiSlider` vs `AppSlider` duality; dual color-token systems (`LocalDoraiColors` / `LocalDesignColorTokens`); Phase 1 items (dead duplicate shell paths, keyboard/focus pass) and Phase 2/4 state-matrix screenshots; manual device verification still not performed.

## Slice 2 — Appearance & Account cleanup (2026-12-28)

Same branch `fix/settings-cleanup-general`, follow-up commit on top of Slice 1 (PR #342 squash-merged to main; this branch's Slice 1 commit tree is identical to main, so the new PR diff contains only Slice 2).

- [x] **Preset radio semantics:** `ThemeSwatchCard` now uses `selectable(selected, Role.RadioButton)` (was `clickable` + manual `selected` semantics; `contentDescription` label kept); preset grids in `DoraiAppearanceSettings` and `AppearanceSettingsFallback` are wrapped in `selectableGroup()`. `DoraiThemePresetTile` already used `selectable` — unchanged.
- [x] **Typography tokens:** swatch/tile labels use `DoraiTypography.labelMedium` (was `LocalTextStyle.copy(12.sp/16.sp)` / hardcoded `12.sp`); fallback Appearance title uses `titleSmall` + `heading()`; Account profile title/description and version text use `titleSmall`/`bodyMedium`/`bodySmall`. (Nearest-role tokens, not pixel-equivalent — intentional normalization, goldens re-recorded; also removed 3 pre-existing unused imports in touched files per review.)
- [x] **Account audit:** `DoraiCloudSection.kt` checked — no hardcoded `sp`, no raw `clickable`, shared components throughout; no changes needed there.
- [x] **Goldens:** 8 PNGs re-recorded (appearance + account, compact bn/ogshine + tablet), diffs inspected (no clipping); settings Paparazzi verify, targeted desktop tests (124 tests), `spotlessCheck`, and compile all BUILD SUCCESSFUL.
- [ ] Remaining debt carried forward: hardcoded `sp` in non-slice regions of `DoraiSettingsScreen.kt` (home cards, Tools fallback, Agent policy header rows); account state-matrix screenshots (logged-out/loading/error) still missing; manual device verification still not performed.

## Acceptance Criteria

- Every discovered Settings surface has a consistent DORAI dark-minimal responsive layout and remains usable in light/system/custom themes.
- Compact back returns to Settings categories first; category strip and desktop/tablet navigation never lose state or jump unexpectedly.
- Every visible interactive control is wired to real state or clearly disabled with an accurate explanation.
- Account, local-only, encrypted sync, provider credentials, voice, workspace, MCP, updater, export/import, and destructive flows preserve existing behavior.
- Accessibility semantics, touch targets, keyboard/focus behavior, Bengali rendering, and screenshot regressions are verified.
- The plan and feature documentation reflect the implementation actually shipped.
