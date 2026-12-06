# Firebase App Distribution setup checklist

This checklist prepares the repository and Firebase project for the separate **Firebase App Distribution** workflow (`.github/workflows/firebase-app-distribution.yml`). Nothing here is needed for local builds or for the production GitHub Release workflow.

## Firebase / Google Cloud

- [ ] The Android app `com.dorai.ai` is registered in the Firebase project and `androidApp/google-services.json` is present. The App ID used by the CLI is read from that file, not hardcoded.
- [ ] The App Distribution page has been opened for the app and **Get started** has been completed.
- [ ] The **Firebase App Testers API** is enabled in the Google Cloud console for the same project. This is required by the in-app feedback and alerts SDK.
- [ ] Tester groups exist in the App Distribution console, and their aliases are known (for example `qa-team`).
- [ ] The person running the release has permission to upload releases and invite testers.

## Service account and GitHub configuration

- [ ] A service account with the **Firebase App Distribution Admin** role has been created, and its JSON private key has been downloaded to a location outside the repository.
- [ ] The repository secret `FIREBASE_SERVICE_ACCOUNT_JSON` holds the raw JSON key (not a path and not a base64 wrapper).

  ```bash
  gh secret set FIREBASE_SERVICE_ACCOUNT_JSON --repo habibbrox2/DoraiAi < /secure/path/service-account.json
  ```

- [ ] At least one repository variable is set: `FIREBASE_APP_DISTRIBUTION_GROUPS` (comma-separated group aliases) and/or `FIREBASE_APP_DISTRIBUTION_TESTERS` (comma-separated emails).

  ```bash
  gh variable set FIREBASE_APP_DISTRIBUTION_GROUPS --repo habibbrox2/DoraiAi --body "qa-team, trusted-testers"
  gh variable set FIREBASE_APP_DISTRIBUTION_TESTERS --repo habibbrox2/DoraiAi --body "tester@example.com"
  ```

- [ ] The key file is not committed, attached to an issue, or printed in CI logs. If it leaks, revoke the key, create a new one, and replace the secret.
- [ ] Reminder: the Firebase App Distribution workflow writes the key only to the ephemeral runner temp directory with `0600` permissions and deletes it in an `if: always()` step.

## Dry run and verification

- [ ] Confirm a GitHub Release tag exists (for example `v2.1.57`) with the `DORAI-AI-vX.Y.Z-Android.apk` asset.
- [ ] Run **Firebase App Distribution** (`.github/workflows/firebase-app-distribution.yml`) manually with that `release_tag`.
- [ ] Preflight passes (service-account secret, tester destination) and the Firebase CLI is pinned to `15.38.1`.
- [ ] Release notes in the action log come from `CHANGELOG.md`, not the generic fallback.
- [ ] The signed FOSS APK appears as a new release in the Firebase App Distribution console with the intended testers/groups.
- [ ] If secrets or variables are not ready, fix them and rerun only the Firebase App Distribution workflow; the GitHub Release is unaffected.

## Tester-device checks (FOSS build only)

- [ ] On Android 13+, `POST_NOTIFICATIONS` is granted so the feedback notification can appear.
- [ ] A tester can tap the notification, sign in once, and submit feedback with a screenshot.
- [ ] A newer release triggers the in-app update dialog; the Play Store flavor never shows App Distribution prompts.

Related docs: [feature spec](../features/firebase-app-distribution.md), [release procedure](../release-procedure.md), [runbook](firebase-app-distribution-runbook.md).
