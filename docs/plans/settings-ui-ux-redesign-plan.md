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

- [ ] Group provider/model cards around status, active model, capabilities, credentials, local model storage, fallback, and discovery while preserving existing ViewModel actions.
- [ ] Make all model, routing, memory, chat, voice, notification, heartbeat, email, and SMS switches source from `SettingsUiState` and persist through `SettingsActions`.
- [ ] Preserve Bengali language controls, voice model download/error states, and seven-day runtime retention versus long-term memory separation.
- [ ] Add state transition tests and screenshots for configured/empty/offline/error provider and voice states.

## Phase 4 — Advanced Settings

**Files:** `ToolsSettings.kt`, `SkillsSection.kt`, `McpSection.kt`, `IntegrationsSettings.kt`, `ConnectorLibraryComponents.kt`, `WorkspaceSection.kt`, `SandboxSettings.kt`, `TerminalSheet.kt`.

- [ ] Redesign tool/skill safety cards, MCP connector discovery, GitHub connection/repository states, workspace defaults, sandbox, and terminal actions using shared components.
- [ ] Keep SSRF/security guards, permission checks, OAuth/device flows, clone confirmations, and tool approval policies intact.
- [ ] Add empty/loading/error/connected/permission-denied tests and responsive screenshots.

## Phase 5 — About, Updates, Storage, and Cleanup

**Files:** updater/settings entry points discovered in audit, `DoraiSettingsScreen.kt`, `SettingsViewModel.kt`, docs/resources.

- [ ] Surface version/build/update/license/help content only where existing runtime APIs support it; do not invent release actions.
- [ ] Audit duplicate legacy Settings composables and unused prototype-only controls; remove only after `git grep` confirms no production/test callers.
- [ ] Keep updater, export/import, cache/model deletion, and diagnostics flows functional with explicit destructive confirmations.
- [ ] Update `CHANGELOG.md` and feature documentation for user-facing behavior changes.

## Phase 6 — Quality Assurance

- [ ] Run locale validation, `git diff --check`, `spotlessCheck`, common/desktop tests, Android FOSS compile/unit tests, and Paparazzi verification.
- [ ] Re-record only intentional golden changes after inspecting diffs; include compact Bengali, light/dark, tablet, and desktop-relevant images.
- [ ] Run `scripts/verify-agent-scope.ps1` and the narrowest suitable `scripts/validate-changes.ps1` profile.
- [ ] Manually verify Settings Home → category → category strip → back → app destination on Android and Desktop; verify theme changes, account transitions, cloud sync gating, provider/model edits, voice, Workspace, MCP, export/import, and destructive confirmations.

## Phase 7 — Final Review and Delivery

- [ ] Review every discovered Settings file against this inventory and prototype reference.
- [ ] Run a code-quality/security regression review for auth, cloud sync, credential display, SSRF/MCP, and permissions.
- [ ] Create small conventional commits, push the implementation branch, open/update one PR into `main`, and monitor CI/workflow logs through completion.
- [ ] Report changed files, tests/results, screenshots, known limitations, and any remaining follow-up.

## Acceptance Criteria

- Every discovered Settings surface has a consistent DORAI dark-minimal responsive layout and remains usable in light/system/custom themes.
- Compact back returns to Settings categories first; category strip and desktop/tablet navigation never lose state or jump unexpectedly.
- Every visible interactive control is wired to real state or clearly disabled with an accurate explanation.
- Account, local-only, encrypted sync, provider credentials, voice, workspace, MCP, updater, export/import, and destructive flows preserve existing behavior.
- Accessibility semantics, touch targets, keyboard/focus behavior, Bengali rendering, and screenshot regressions are verified.
- The plan and feature documentation reflect the implementation actually shipped.
