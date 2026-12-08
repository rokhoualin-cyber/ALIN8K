# ROKHOU CINEMA — MASTER AUDIT & REPAIR TRACKER

> Single source of truth for the audit, confirmed defects, repairs, validation, and release readiness. Update this file after every verified change. Do not create parallel status/checklist files.

## Current baseline
- Active Android Gradle project: `Alin8K/`.
- Legacy root `app/` is separate and must remain untouched until a safe migration is proven.
- Application ID / namespace: `com.alin8k.tv` (preserve for in-place updates).
- Baseline main commit at audit start: `c65ca186b3ce52429cc4a7852cde7ef28bdb13f3`.
- UI/navigation PR #3 is merged into main.
- Latest branding branch validation run: `48067623328` on `branding/rokhou-cinema-purple-green`; Debug validation passed. Its Release job was **skipped**, so it did not publish a Release APK containing that branch's branding.
- Published Release `v1.0.0` currently points at the main release line; do not assume it contains unmerged branding or the newest branch-only changes.

## Verified findings

### Blockers / release safety
1. **Branch workflow does not build Release for the branding branch.** The run above executed `validate-feature-branch` successfully and skipped `build`. Its uploaded APK is Debug, not a safe update for an installed Release build.
2. **Verified main Release baseline:** run `47909441127` (run #503, commit `c65ca186b3ce52429cc4a7852cde7ef28bdb13f3`) completed successfully, including permanent signing-key verification, lint, unit tests, signed Release APK upload, and publication. This confirms the CI signing secrets were usable for that build, but not that its certificate matches an APK currently installed on the user's device.
3. **Signing identity still needs a certificate comparison.** The workflow uses permanent signing secrets on main, but no comparison against the certificate of the user's installed APK has been completed. Never generate a replacement key or claim update compatibility without that comparison.
4. **Key password configuration:** workflow sets `ROKHOU_KEY_PASSWORD` equal to `KEYSTORE_PASSWORD`; the successful run #503 proves this configuration worked for that build.

### Confirmed functional gaps / defects
5. **Phone QR transfer is local-network only.** `PhoneSubscriptionServer` advertises a local Wi-Fi IP and the page explicitly requires the phone to be on the same Wi-Fi. It does not use the planned Cloudflare Worker/Durable Object API. This fails the required internet-based QR transfer.
6. **Default profile restrictions conflict with adult-only parental protection.** New non-owner profiles default to locking whole sections: Films, Séries, Sport, Jeunesse, Ramadan. User requirement is to restrict adult channels only, not lock entire sections by default.
7. **Adult filtering was tied to Kids Mode before the current repair.** In `MainActivity`, channel filtering calls `filterNot(::isAdultContent)` only when `kidsModeEnabled` is true. Confirm and implement the agreed PIN-protected adult-channel-only behavior separately from whole-section locks.
8. **Adult classification is keyword-based.** `isAdultContent` currently uses a limited set of Latin and Arabic words. It can miss provider-specific labels and may misclassify ambiguous names. Improve coverage and add unit tests; do not claim perfect detection because provider metadata is inconsistent.

### Test coverage / unverified behavior
9. Only one unit-test class is present in the active project tree (`CatalogSearchTest`), with eight tests. No Android instrumented/E2E suite was found in the inspected tree.
10. Real Xtream, M3U/M3U8 and Stalker provider behavior, playback, Android TV remote focus, phone/tablet layouts, and install-over-old-version have not been device-tested in this audit.
11. Encrypted subscription storage, migration, backup/restore, PIN verification, profile isolation, and error recovery need dedicated regression tests. Never overwrite unreadable user data.
12. Full UI branding assets must be checked on the actual main/release source and visually inspected; a successful Debug CI run alone does not prove launcher, TV banner, splash, or home appearance.

## Repair queue (single ordered list)
- [ ] R1 — Inspect current main + branding diffs and select the correct approved branding source without changing the agreed home layout.
- [x] R2 — New profiles start with no whole-section locks; legacy whole-section lock values are ignored on load. Parental settings expose one PIN-protected switch for adult channels only. The shared filterAdultChannels helper now applies to the active catalogue, Home recent items, AI Cinema suggestions, favorites, counts, and history. Kids Mode continues to filter adult channels too.
- [x] R3 (baseline regression tests) — Added English/French adult-label and ordinary “18e édition” false-positive tests; lint, unit tests, and debug assembly passed in CI. Broader provider-label coverage remains.
- [ ] R4 — Complete internet QR transfer integration using the deployed Worker/Durable Object endpoint; keep local Wi-Fi only as an explicitly labelled fallback until cloud transfer is verified.
- [ ] R5 — Add tests for subscription parsing/validation, encrypted persistence/migration, PIN/profile isolation, and failure recovery.
- [ ] R6 — Review playback/catalog loading and TV remote navigation for lifecycle, cancellation, empty/error states, and stream handoff.
- [ ] R7 — Verify release workflow, versionCode monotonicity, signing configuration, certificate compatibility, and release artifact contents.
- [ ] R8 — Feature-branch lint, unit tests, and debug assembly passed on baseline commit 38c58e7; rerun after the latest adult-filter and source-package workflow commits. Signed release build, APK metadata/signature checks, and device/provider testing remain.

## Repair log
- First source repair committed on this branch: `77e402bd066f2158c061ac85c58098175f2f12ab` (new profiles default to no locked sections).
- Regression tests committed: `f8f5bf6dcf5f779c8659328027a41fe91e069328`.
- Adult-channel-only parental PIN filter committed: `4463d89ebe6ae3f161e33ab517184c47b9586e94`; legacy whole-section lock migration committed: `45dc84742f78c0f237fc9c5f9fe54243f67005ed`.
- The Cloudflare Worker/DO backend code exists, but the Android app still calls only the local NanoHTTPD server; Worker deployment URL and app-side HTTPS session/polling integration remain outstanding.
- Workflow now ignores tracker-only commits so updating this single file does not cancel code validation.
- Updated CI workflow to validate this repair branch on push. Run `48118924259` completed successfully: lint, unit tests, debug assembly, and validation APK upload all passed.
- This tracker file is the single consolidated audit artifact.
- Record each repair here with commit SHA, files changed, test commands/results, and remaining limitations.

## Release gate
A build is **not ready for delivery** until all applicable automated checks pass, the APK is signed with the same certificate as the installed version, versionCode is higher, and the user has a real APK artifact to test. Device/provider checks must be labelled separately from CI checks. Never state “no errors remain” unless every defined check has actually been completed.


## Additional audit findings — 2026-12-08

- The repository currently contains two divergent Android source roots: the active Gradle project is `Alin8K/` (its settings file includes `:app`), while root-level `app/` contains a second, older `MainActivity.kt` and `SubscriptionStore.kt` but no root Gradle settings/build entry point. They must not be merged or copied over the active app. The full-project ZIP should identify `Alin8K/` as the only Android build root and preserve the root-level legacy tree only as clearly labelled reference material until a dedicated comparison/removal decision is made.
- Cloudflare Worker/Durable Object routes are present (`/api/session`, phone form/submit, and receiver poll), but source inspection confirms the Android client does not call `/api/session`, does not receive the `receiver` token, and does not poll `/api/poll`. The currently wired Android pairing UI starts `PhoneSubscriptionServer` on port 8765 and produces a local HTTP/LAN URL only. Therefore internet QR transfer is not implemented end-to-end.
- The local pairing server uses plain HTTP and requires the phone to be on the same Wi-Fi/LAN. It has a 10-minute token and a bounded 20-item queue, but credentials are not protected by TLS in transit. Keep this explicitly labelled as LAN-only; do not describe it as secure internet transfer.
- The active Android project keeps the package identity `com.alin8k.tv` and has a release signing configuration populated from environment variables. The release workflow currently maps the store password to the key password; this is only safe if the keystore was created with identical passwords. Verify against the actual keystore metadata/configuration before relying on that assumption.
- Adult-channel detection is a keyword heuristic over channel name/category/group. It now covers the tested Arabic, English and French labels, but cannot guarantee classification of opaque provider labels or every language. Maintain a visible limitation and expand regression tests with real, sanitized provider labels.
- Latest confirmed branch validation run `48118924259` completed successfully. The `validate-feature-branch` job passed, and artifact `ROKHOU-validation-debug-APK` was uploaded. The release job was skipped because release builds are main-only; this run did not produce a signed release APK.

## Current blockers before one-file project delivery

1. Active branch Android lint + unit tests + debug assembly passed in run `48118924259`; repeat after the source-package workflow change.
2. Finish the subscription/security and playback error-path audit; add tests where safe before changing behavior.
3. Decide how to package the duplicate root-level `app/` reference tree without mixing it into the active Android module.
4. Integrate the Android client with the deployed Cloudflare Worker endpoint and verify one-time submission/polling end-to-end; this requires a real deployed HTTPS Worker URL and a successful device test.
5. Run a signed release build on the approved source, verify APK signature certificate and versionCode against the installed app, and package the complete project tree as one ZIP only after validation.


## Follow-up verification — 2026-12-08

- Recursive Git tree inspection returned 76 entries with no truncation. The active Android Gradle project is `Alin8K/`; root `app/` contains only two older Kotlin source files and is not a Gradle build root. These files are preserved separately as `legacy-reference/root-app/` in the single source ZIP and are not copied into the active module.
- Added a feature-branch workflow step to package the complete source tree into one ZIP artifact named `ROKHOU-CINEMA-FULL-PROJECT.zip`. It includes the active Android project, Cloudflare Worker source/configuration, documentation, workflow, and a clearly labelled legacy reference. The package workflow has not yet been run; its artifact must be verified in the next CI result.
- Confirmed CI run `48118924259` passed `lintDebug`, `testDebugUnitTest`, and `assembleDebug`, and uploaded the validation APK artifact. This is not a signed release build and does not prove install-over-existing compatibility.
- Confirmed Cloudflare Worker backend is present but Android internet pairing remains unintegrated; LAN pairing remains the only connected Android flow.
- Remaining release/device gates: verify key-password configuration and installed-app signing certificate match, run signed release build, and test playback, QR transfer, and remote navigation on actual devices/providers.


## Latest repair and packaging work — 2026-12-08

- Fixed adult-only protection leakage from Favorites, Recently Viewed, Library counts, and AI Cinema recommendations. Root cause: these views checked kidsModeEnabled only, even though the separate adult-channel lock was also active in the catalogue.
- Added shared filterAdultChannels logic and a regression unit test covering adult and family entries when the adult-only protection flag is enabled independently of Kids Mode.
- Source commits: MainActivity repair bdb6ed4c4b3bdc1dc9d3c1fd797d0c874ba3b0a9; regression test 26aa75705e9e2e044fede8d3e4d161e5c966a967.
- Added a single ZIP source-package step to the feature-branch validation workflow. It stages the active Android project, Cloudflare Worker, docs, workflow files, and the old root app snapshot in a clearly labelled legacy-reference/root-app/ folder. It uploads one artifact named ROKHOU-CINEMA-FULL-PROJECT. This packaging change is awaiting a successful CI run and artifact inspection.
- The successful run 48118924259 validated the previous code state. The latest run must pass after the above commits before these new changes can be called verified.

## Latest verification — 2026-12-08 (run 541)

- Branch head: `1241b38f9e763045826fcece5b5c1e0765845905`.
- GitHub Actions run `48121989902` completed successfully. Android lint, unit tests, debug APK assembly/validation, source ZIP assembly, and both artifact uploads passed.
- The complete source archive was downloaded and inspected after extracting the outer Actions wrapper: the inner ZIP passed integrity verification (`testzip=None`) and contains 79 entries. SHA-256: `1ea4a600cfcd0ac626f18e52752dff7e5244613e0547fb5278fbbbe3199c907a`.
- Validation APK artifact is a debug APK, not a signed release. Its signing certificate has not been compared with the installed app; do not promise in-place update compatibility.
- The Android pairing screen still uses the local NanoHTTPD server at port 8765. The Cloudflare Worker backend is not integrated into Android. Internet QR transfer remains blocked pending a deployed HTTPS Worker URL, Android session creation/receiver-token storage/polling, and end-to-end testing from a different network.
- The current run proves CI checks only. Playback against real provider credentials, TV remote navigation, phone/tablet behavior, signed release build, and installed-app signature compatibility remain unverified.


## Corrective source inspection — 2026-12-08 (repair branch)

This section supersedes earlier tracker statements that described the QR implementation as LAN-only or not integrated. Those statements were stale relative to the inspected branch head.

- Created preservation branch `backup/rokhou-before-repair-20261208` from `fix/rokhou-master-audit`. No existing branch or source files were deleted.
- Created active repair branch `repair/rokhou-cinema-cleanup-20261208` from the same inspected source baseline.
- Confirmed the active Android Gradle project remains `Alin8K/`, applicationId remains `com.alin8k.tv`, and the app label remains `ROKHOU CINEMA`. The legacy root `app/` remains outside the build.
- Inspected `RemotePairingClient.kt`: Android code calls the HTTPS Worker `/api/session`, validates the returned HTTPS phone URL/receiver token/expiry, and polls `/api/poll` using the receiver Bearer token.
- Inspected `MainActivity.kt`: the add-from-phone action creates a remote session, displays the returned phone URL as the QR payload, polls while the dialog is active, and saves the received subscription through `SubscriptionStore`. The old local `PhoneSubscriptionServer` is not referenced in the active MainActivity flow.
- Inspected Worker routes: the Worker implements session creation, one-time phone submission, and receiver polling; it maps incoming `M3U8` submissions to the app's internal `M3U` type.
- Added a Cloudflare Durable Object regression test confirming that an `M3U8` submission is returned to the TV as `M3U`. Commit: `9c5e7076a8228222405b9b27a8364f6eaf11c8ae`.
- Not yet verified: whether the currently deployed Worker is running this exact source, successful real phone-to-TV transfer over two different networks, real subscription playback, and release signing compatibility with the APK installed on the user's device. Do not claim these tests passed until evidence is collected.
- Next checks: run the branch workflow (Node pairing tests, Android lint/unit tests/debug assembly, source ZIP packaging), inspect the resulting logs/artifacts, then test the deployed Worker and real cross-network QR flow.


## Repair branch checkpoint — 2026-12-08

- Active branch: `repair/rokhou-cinema-cleanup-20261208`.
- Preservation branch: `backup/rokhou-before-repair-20261208`.
- Branch comparison against `fix/rokhou-master-audit`: 3 commits ahead, 0 behind; only the tracker, Worker README, and Worker regression test changed in this checkpoint. No Android application source or user data schema was changed.
- Commit `9c5e7076a8228222405b9b27a8364f6eaf11c8ae`: added an M3U8-to-M3U pairing regression test.
- Commit `c6c982855f13b7bcaee566e26a5a00bca62344cb`: corrected the Worker README to match the inspected Android HTTPS client integration and clearly separate source presence from deployed/real-device verification.
- GitHub Actions did not start automatically for these connector-created commits (no workflow run is associated with the latest commit). Therefore no new test or APK build is claimed for this checkpoint. The latest verified CI result remains the earlier run recorded above, for an earlier source state.
- Next required action is to run the branch validation workflow through GitHub Actions, then inspect test logs and artifacts. Real cross-network QR, deployed Worker version, playback, and signed update compatibility remain open release gates.


## CI wiring and validation checkpoint — 2026-12-08

- Updated `.github/workflows/android-apk.yml` so the isolated repair branch is included in push validation and pull requests targeting `main` can run the same validation job. The release-signing job remains restricted to pushes on `main`; the repair PR is draft and has not been merged.
- Opened draft validation PR #6: `https://github.com/rokhoualin-cyber/ALIN8K/pull/6`. It is for validation only; do not merge before all release gates pass.
- GitHub Actions run `48157976355` (pull_request) and run `48157954747` (push) both reached the Cloudflare regression-test step successfully. At the time of this checkpoint, both were still running `gradle -p Alin8K lintDebug testDebugUnitTest assembleDebug`; no APK artifact was yet available.
- An earlier push run `48157757217` was cancelled when a newer commit superseded it; it is not a successful build.
- The Cloudflare Node test step is green in both current runs. Android lint/unit tests/assembly and source-package upload are not yet confirmed.
- Worker deployment and the external workers.dev endpoint could not be verified through the available page inspection. Real cross-network QR transfer, subscription import/playback, and release-signature compatibility remain unverified.
- Current PR is draft and unmerged. Do not merge, publish a release, or instruct the user to uninstall the installed app based on these checks.
