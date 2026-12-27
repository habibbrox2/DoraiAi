# Firebase App Distribution

**Last verified:** 2026-12-28

Firebase App Distribution delivers pre-release DORAI AI builds to trusted testers and collects feedback without a Play Store listing. It is a release/QA capability, not an alternative update channel for stable installs: production users continue to update from the canonical GitHub Release and `update.json`.

## Distribution pipeline

Firebase App Distribution is handled by a separate manual workflow (`.github/workflows/firebase-app-distribution.yml`), not by the production release workflow. Run it after a GitHub Release exists: it downloads the signed FOSS APK from the selected release tag (`vX.Y.Z`), validates the service-account secret/tester destination, uploads the APK with the pinned Firebase CLI, and cleans up the temporary service-account file. This keeps a missing Firebase secret from blocking GitHub Release publishing.

The Firebase CLI is pinned to `15.38.1` via `FIREBASE_CLI_VERSION` so repeated releases use the same uploader. Release notes are generated from `CHANGELOG.md`: an exact `## DORAI AI vX.Y.Z` section wins; otherwise all `(Unreleased)` sections describe the pending release. A short fallback line is used only when the file has no usable notes. The notes are capped at 6,000 characters on a Unicode code-point boundary before upload.

The Firebase App ID is read from `androidApp/google-services.json`, never hardcoded in the workflow. The service-account JSON is written only to the ephemeral runner temp directory with `0600` permissions and deleted by an `if: always()` step.

## Tester SDK integration

The App Distribution Android SDK is in beta. Two artifacts are used:

| Artifact | Variants | Purpose |
|---|---|---|
| `firebase-appdistribution-api` | All Android variants | API-only calls; stubbed when the full SDK is absent. |
| `firebase-appdistribution` | FOSS variants only | Full self-update implementation, in-app alerts, and feedback notification. |

The Play Store flavor intentionally contains only the API-only artifact. Its self-update code can violate Google Play policy even when unused, so no such code is packaged in Play builds. Tester features are also skipped in debug builds; developers test them with `adb shell setprop debug.firebase.appdistro.devmode true` on a FOSS debug build.

On a FOSS release build, tester features stay completely silent until a tester has actually signed in (`isTesterSignedIn()`): both the new-build check and the feedback notification otherwise make the SDK show its "Enable testing features" sign-in dialog, which blocked the home screen for every FOSS user, including GitHub-release users with no tester access. For a signed-in tester, the main activity requests `POST_NOTIFICATIONS` on Android 13+ and shows the persistent feedback notification (tapping it captures a screenshot and opens the feedback form), and performs the basic new-build alert check on startup; an available release produces the SDK's pre-built update dialog. The notice text shown before submitting feedback is localized in Android resources (`values/strings.xml`, `values-bn/strings.xml`); model names and technical identifiers are never translated.

### Console prerequisites

- Enable the **Firebase App Testers API** in the Google Cloud console.
- Create a service account with the **Firebase App Distribution Admin** role and store its JSON key as the `FIREBASE_SERVICE_ACCOUNT_JSON` repository secret.
- Set `FIREBASE_APP_DISTRIBUTION_GROUPS` and/or `FIREBASE_APP_DISTRIBUTION_TESTERS` as repository variables so the CLI knows who receives each build.
- Feedback email alerts are governed by Firebase project roles (Owner/Editor or Firebase Admin); advanced routing needs Cloud Functions on the Blaze plan.

## Key files

| File | Purpose |
|---|---|
| `.github/workflows/firebase-app-distribution.yml` | Manual tag-based distribution, config validation, release-notes generation, CLI upload, credential cleanup |
| `.github/workflows/release.yml` | Production GitHub Release build/publish (no Firebase distribution step) |
| `androidApp/build.gradle.kts` | API-only SDK in all variants, full SDK restricted to FOSS pre-release builds |
| `androidApp/src/main/kotlin/com/dorai/ai/MainActivity.kt` | Notification permission, feedback notification, new-build alert check |
| `androidApp/src/main/res/values/strings.xml`, `values-bn/strings.xml` | Localized feedback notice |
| `docs/release-procedure.md` | Release-run prerequisites and credential hygiene |
