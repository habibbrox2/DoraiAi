# Architecture (verified snapshot)

Last verified: 2026-12-26

This document is a factual, high-level map. Verify details against code before relying on them.

## Modules / targets
- `composeApp/`: Kotlin Multiplatform shared code and Compose Multiplatform UI.
  - `commonMain`: shared UI/state/data/network/tooling logic (no JVM/Android-only APIs).
  - `androidMain`, `iosMain`, `desktopMain`, `wasmJsMain`: platform implementations (`expect/actual`) and platform services.
  - `jvmShared`: shared JVM code used by Android/Desktop.
- `androidApp/`: Android application entrypoint (FOSS/Play flavors), Android services/workers, updater install flow.
- `iosApp/`: iOS app/Xcode project.
- `screenshotTests/`: Paparazzi screenshot tests (desktop/JVM test harness).
- `frontend/`: isolated pnpm TypeScript workspace (not part of Gradle app runtime).
- `hybrid/`: versioned JSON schemas/contracts for cross-language boundaries.

## Runtime surfaces (selected)
- **Chat**: Compose chat UI (`composeApp/src/commonMain/.../ui/chat/`), state in `ChatViewModel`, persistence via conversation storage/DataRepository.
- **Settings/config**: `AppSettings` stores local preferences (russhwolf Settings; secure/platform-backed where available). Export/import is section-based.
- **Android updater**: manifest validation in `composeApp` (`AndroidUpdateManifest`), download validation/workers in `androidApp`; manifest published as `update.json` and APK download proxied via Cloudflare Worker (`download-apk`).
- **Workspace/Sandbox/agents**: platform-specific capabilities; see feature docs under `docs/features/`.

## Build / verification (narrow-first)
- Shared tests: `./gradlew :composeApp:test` / `:composeApp:desktopTest`
- Android: `./gradlew :androidApp:assembleFossDebug`
- Screenshots: `:screenshotTests:verifyPaparazziDebug` / `:screenshotTests:recordPaparazziDebug`
- Formatting: `./gradlew spotlessCheck`

## Notes
- Keep root project name/packages/IDs unchanged unless explicitly approved.
- Preserve security controls (SSRF/network policy, shell allowlists, encrypted storage, signing/release integrity).
