# UI Token / Theme Boundary (v2)

## Canonical sources

- **v2 semantic colors:** `composeApp/src/commonMain/kotlin/com/dorai/ai/theme/tokens/DoraiColors.kt` (`DoraiSemanticColors`, `LocalDoraiColors`).
  - Use for new v2 UI surfaces (adaptive shell, chat v2 components, settings v2 components).
  - Status colors are luminance-split for WCAG contrast; do not reuse raw palette success/warning/error/info directly.

- **v2 typography:** `composeApp/src/commonMain/kotlin/com/dorai/ai/theme/tokens/DoraiTypography.kt` (`DoraiType`, `DoraiFonts`, `DoraiV2Typography`).
  - Body/label text should prefer 1.6 line-height (Bengali-safe). Avoid ad-hoc `fontSize`/`lineHeight` in shared v2 components.

- **Spacing/radius tokens:** `composeApp/src/commonMain/kotlin/com/dorai/ai/theme/tokens/DoraiSpacing.kt` and `com.dorai.ai.ui.theme.DesignTokens`.

## Legacy/compat layer

- `composeApp/src/commonMain/kotlin/com/dorai/ai/ui/Theme.kt` contains legacy M3 color schemes, compatibility helpers (`DoraiShapes`, `DoraiTypography` legacy, `Dorai*TextField`, card helpers), and preview wiring.
- Treat it as compatibility, not the primary v2 token source.
- Do not add duplicate modifier APIs or new hardcoded color constants here; prefer token-backed v2 APIs.

## Practical rules

- New shared UI: use `LocalDoraiColors.current` + `DoraiTypography`/`DoraiType` styles (or tokenized `copy()` with minimal overrides).
- Decorative icons beside text: `contentDescription = null`. Icon-only actions/status indicators: provide localized `contentDescription`.
- Touch targets: keep interactive controls at least 48dp min size.
- Insets: handle status/navigation/IME insets in shell scaffolds; verify compact/rail/drawer on Android+iOS.

## Migration notes

- `DoraiV2Typography` exists but is not globally swapped; migrate screens incrementally.
- When touching legacy screens, prefer moving them toward v2 tokens rather than adding new hardcoded values.
