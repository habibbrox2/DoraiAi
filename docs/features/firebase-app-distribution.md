# Firebase App Distribution

**Last verified:** 2026-12-06

Firebase App Distribution delivers pre-release DORAI AI builds to trusted testers and collects feedback without a Play Store listing. It is a release/QA capability, not an alternative update channel for stable installs: production users continue to update from the canonical GitHub Release and `update.json`.

## Distribution pipeline

The production release workflow (`.github/workflows/release.yml`) uploads the production-signed FOSS APK after the signature check. The `distribute_firebase` workflow input defaults to enabled; set it to `false` to skip distribution for a run. Preflight fails fast when the service-account secret or the tester destination is missing.

The Firebase CLI is pinned to `15.38.1` via `FIREBASE_CLI_VERSION` so repeated releases use the same uploader. Release notes are generated from `CHANGELOG.md`: an exact `## DORAI AI vX.Y.Z` section wins; otherwise all `(Unreleased)` sections describe the pending release. A short fallback line is used only when the file has no usable notes. The notes are capped at 6,000 characters on a Unicode code-point boundary before upload.

The Firebase App ID is read from `androidApp/google-services.json`, never hardcoded in the workflow. The service-account JSON is written only to the ephemeral runner temp directory with `0600` permissions and deleted by an `if: always()` step.

## Tester SDK integration

The App Distribution Android SDK is in beta. Two artifacts are used:

| Artifact | Variants | Purpose |
|---|---|---|
| `firebase-appdistribution-api` | All Android variants | API-only calls; stubbed when the full SDK is absent. |
| `firebase-appdistribution` | FOSS variants only | Full self-update implementation, in-app alerts, and feedback notification. |

The Play Store flavor intentionally contains only the API-only artifact. Its self-update code can violate Google Play policy even when unused, so no such code is packaged in Play builds. Tester features are also skipped in debug builds; developers test them with `adb shell setprop debug.firebase.appdistro.devmode true` on a FOSS debug build.

On a FOSS release build, the main activity requests `POST_NOTIFICATIONS` on Android 13+ and then shows the persistent feedback notification. Tapping it captures a screenshot and opens the feedback form (a one-time tester sign-in may be required). The same activity performs the basic new-build alert check on startup; an available release produces the SDK's pre-built update dialog. The notice text shown before submitting feedback is localized in Android resources (`values/strings.xml`, `values-bn/strings.xml`); model names and technical identifiers are never translated.

### Console prerequisites

- Enable the **Firebase App Testers API** in the Google Cloud console.
- Create a service account with the **Firebase App Distribution Admin** role and store its JSON key as the `FIREBASE_SERVICE_ACCOUNT_JSON` repository secret.
- Set `FIREBASE_APP_DISTRIBUTION_GROUPS` and/or `FIREBASE_APP_DISTRIBUTION_TESTERS` as repository variables so the CLI knows who receives each build.
- Feedback email alerts are governed by Firebase project roles (Owner/Editor or Firebase Admin); advanced routing needs Cloud Functions on the Blaze plan.

## Key files

| File | Purpose |
|---|---|
| `.github/workflows/release.yml` | Distribution input, preflight validation, release-notes generation, CLI upload, credential cleanup |
| `androidApp/build.gradle.kts` | API-only SDK in all variants, full SDK restricted to FOSS pre-release builds |
| `androidApp/src/main/kotlin/com/dorai/ai/MainActivity.kt` | Notification permission, feedback notification, new-build alert check |
| `androidApp/src/main/res/values/strings.xml`, `values-bn/strings.xml` | Localized feedback notice |
| `docs/release-procedure.md` | Release-run prerequisites and credential hygiene |
