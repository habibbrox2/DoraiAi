# Firebase App Distribution Runbook

Operational checklist for distributing an already-published DORAI FOSS release APK to Firebase App Distribution.

## When to run

- After the **DORAI Production Release** workflow has published a GitHub Release (the APK asset must exist).
- Use the separate workflow: `.github/workflows/firebase-app-distribution.yml` (**Firebase App Distribution**).
- Do not use the production release workflow for Firebase distribution.

## Prerequisites

- GitHub secret: `FIREBASE_SERVICE_ACCOUNT_JSON` (service-account JSON key with **Firebase App Distribution Admin** role). Do not paste the key into chat/issues/logs.
- At least one destination variable:
  - `FIREBASE_APP_DISTRIBUTION_TESTERS` — comma-separated tester emails, or
  - `FIREBASE_APP_DISTRIBUTION_GROUPS` — comma-separated App Distribution group aliases.
- Firebase project/app: `dorai-ai-app` / `com.dorai.ai` (`androidApp/google-services.json`).
- Tester group aliases must exist in Firebase App Distribution for the app. A missing alias causes `404 Requested entity was not found` during distribution (the APK upload can still succeed).

## Run

1. Confirm the release tag and APK asset exist (example: `v2.1.57`, asset `DORAI-AI-v2.1.57-Android.apk`).
2. Dispatch the workflow from `main`:

   ```powershell
   gh workflow run "Firebase App Distribution" --repo habibbrox2/DoraiAi --ref main -f release_tag=v2.1.57
   ```

3. Watch the run:

   ```powershell
   gh run list --repo habibbrox2/DoraiAi --workflow firebase-app-distribution.yml --limit 5
   gh run watch <run-id> --repo habibbrox2/DoraiAi --exit-status
   ```

## Verify

- Workflow log should show:
  - `Firebase App Distribution configuration validated.`
  - `Release notes prepared from CHANGELOG.md.`
  - `uploaded ... release ... successfully!` or `re-uploaded already existing release ...`
  - `distributed to testers/groups successfully`
- CLI spot check:

  ```powershell
  firebase appdistribution:testers:list --project dorai-ai-app --json
  ```

  Confirm the intended tester is present and `lastActivityTime` is recent.
- Firebase Console: App Distribution → `dorai-ai-app` (`com.dorai.ai`) → Releases → selected version.

## Common failures

| Symptom | Likely cause | Fix |
|---|---|---|
| Preflight fails: `FIREBASE_SERVICE_ACCOUNT_JSON` missing | Secret not set | Set secret from a local JSON key file; never print key contents |
| Preflight fails: groups/testers missing | No destination variable | Set `FIREBASE_APP_DISTRIBUTION_TESTERS` and/or `FIREBASE_APP_DISTRIBUTION_GROUPS` |
| `404 Requested entity was not found` after upload | Group alias does not exist for the app/project | Create/fix the group alias in Firebase Console, or use tester emails |
| Release asset download fails | Wrong `release_tag` or missing APK asset | Use an existing `vX.Y.Z` tag with `DORAI-AI-vX.Y.Z-Android.apk` |

## Security notes

- Prefer migrating to GitHub OIDC + Workload Identity Federation (short-lived credentials) instead of long-lived JSON keys.
- If a JSON key was downloaded, store it only temporarily, set the GitHub secret, then delete the local file and plan key rotation/revocation.
- The workflow writes the service-account JSON to runner temp storage and deletes it with `if: always()`.
