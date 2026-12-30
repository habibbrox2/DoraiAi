# Settings UI/UX Foundation

**Last verified:** 2026-12-28

DOR AI settings screens share one consistent, accessible, reusable foundation so every detail page (General, Agent, Providers, Tools, MCP) fills in content instead of reinventing UI.

## Behavior

### Shared header

Every Settings detail page opens with the same shared header: a back button when a parent screen exists, a category icon in a filled pill, the screen title announced as a semantic heading, an optional one-line description, and contextual actions on the right. Back navigation always returns to the Settings home, never to a different category.

### Shared rows

Settings content uses a small set of shared rows:

- **Preference row**: title, optional subtitle, optional leading icon, full-width tap target that navigates to a sub-screen.
- **Switch row**: title and description with the whole row as one switch target, so the label and control are announced together. Minimum 48dp touch height.
- **Action row**: title, optional subtitle, and a labelled action button (primary, secondary, destructive, or outlined variant).

Every interactive control meets the 48dp minimum touch target and exposes the correct accessibility role (`Role.Button`, `Role.Switch`, `Role.RadioButton`).

### Shared states

Screens render real states, never placeholder or fake data:

- **Status card**: a labelled status value with a semantic color tone.
- **Info card**: an informational banner.
- **Empty state**: icon, title, helper text, and an optional primary call-to-action; shown when a section genuinely has no data.
- **Error state**: an error banner with an optional retry action, announced politely to screen readers.
- **Loading state**: a progress indicator with an optional label; no invented content appears while loading.

### Responsive layout

Settings reuse the existing adaptive list/detail scaffold and category-specific content layouts:

- **Compact** (under 600dp): a single scrollable detail column; category cards on the home and a fixed header above each detail page.
- **Medium and wider**: a category list pane on the left plus the detail pane on the right, with category selection driving the detail content. Scroll position resets per category.

The landing page uses a softly accented header and elevated category cards. Compact screens use horizontal category rows to keep scanning efficient; wider screens use a two-column grid. The selected category in the wider list pane has a clear accent marker. Detail pages share a contained header panel and a readable maximum content width, including on wide desktop windows. Appearance presets adapt their column count to the available detail width. Agent, provider, tool, connector, workspace, and account sections split into columns only when each column has enough room; compact and tablet detail panes keep related controls together in one readable flow.

Shared section cards use the same raised surface and border treatment across categories. Navigation rows show a trailing chevron, disabled switch rows disable both the full-row target and the switch, and warning/error status banners pair their semantic color with an icon.

### Duplicate titles

A category heading and the card beneath it never repeat the same title. The title appears once, at the page header.

### Interaction states

Buttons, switches, and rows show pressed, focused, disabled, loading, error, and success states through color and semantics, not color alone. Destructive actions use the error tone and require a confirmation dialog with undo where data is removed.

### UX consistency fixes (2026-11-22)

A follow-up pass removed duplicated or ambiguous controls:

- The model picker shows exactly one **Active** badge and one labelled **Auto (try all)** entry; the header pill uses the same label as the picker. `Auto` is a selector mode, not a model: the `auto` / `openrouter/auto` aliases were removed from the catalog and service defaults, and any alias still discovered from a provider is filtered out of the list.
- "Auto-run read-only tools" has a single control (the switch); it is no longer also offered as an approval-policy mode.
- Workspace errors expose one authoritative **Connection failed** title plus a single detail banner with inline Retry; repository-empty copy no longer points at a Retry that may be hidden.
- Character counters are labelled ("Characters: n/max") instead of bare numbers, and long catalog descriptions expand in place.
- The Voice settings are three independent cards (Voice Mode, offline models, mobile data) instead of one bundled card.
- The empty email section offers an explicit action that copies the "connect my email" chat command.
- The free-service fallback privacy note names the built-in free service instead of the vague "this provider".
- The TTS tip uses the same percent units as the sliders, and the voice model row shows only the public license label; internal provenance notes stay out of the UI.
- Keyboard hints use localized resource strings; Bengali keys keep the physical key names.

## Accessibility

- Every interactive control is at least 48dp.
- Section titles use `heading()` semantics exactly once per group.
- Selected state is exposed on chip rows and category list items. The General language options and the Appearance theme presets form proper radio groups, and General sliders expose their localized label and current value to screen readers.
- The Bengali screenshot fixtures render with the actual Bengali locale (compact, tablet, and 200% font-scale variants), so Bengali clipping regressions are caught by the golden tests.
- Focus order follows visual order; visible focus uses Material 3 defaults.
- All user-facing strings live in Compose Resources; Bengali strings are added in lockstep for any new key.

## Key Files

| File | Role |
|------|------|
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/SettingsV2Components.kt` | `SettingsDetailHeader`, `SettingsGroup`, `SettingsSwitchCard`, `SettingsChipRow`, shared primitives |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/SettingsRows.kt` | Preference/switch/action row primitives, navigation affordance |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/SettingsStates.kt` | Status/info/empty/error/loading state components |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/SettingsStatusBanner.kt` | Inline status states with severity icon and live-region semantics |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/SettingsConfirmDialog.kt` | Destructive-action confirmation dialog |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/SettingsScreen.kt` | Shared runtime settings cards and responsive section columns |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/DoraiSettingsScreen.kt` | Responsive settings shell, Appearance grid, and Account detail layout |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/AgentSettings.kt` | Agent behavior, memory, and notification detail layout |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/ServicesSettings.kt` | Provider configuration and fallback layout |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/ToolsSettings.kt` | Responsive plugin controls |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/McpSection.kt` | Installed and discoverable connector layout |
| `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/settings/WorkspaceSection.kt` | Workspace connection and project flow |
| `screenshotTests/src/test/kotlin/com/dorai/ai/screenshots/DoraiUiV2ScreenshotTest.kt` | Compact and tablet settings detail screenshots |
| `composeApp/src/commonTest/kotlin/com/dorai/ai/ui/settings/` | Compile-time signature tests for shared components |
| `composeApp/src/commonMain/composeResources/values/strings.xml` | All user-facing strings (`Res.string.*`) |
