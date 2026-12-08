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
- [x] R2 — New profiles start with no whole-section locks; legacy whole-section lock values are ignored on load. Parental settings expose one PIN-protected switch for adult channels only, and adult filtering applies to the active catalogue, Home recent items, favorites, and history. Kids Mode continues to filter adult channels too.
- [ ] R3 (tests added, CI pending) — Added English/French adult-label and ordinary “18e édition” false-positive regression tests. Broader provider-label coverage and CI verification remain.
- [ ] R4 — Complete internet QR transfer integration using the deployed Worker/Durable Object endpoint; keep local Wi-Fi only as an explicitly labelled fallback until cloud transfer is verified.
- [ ] R5 — Add tests for subscription parsing/validation, encrypted persistence/migration, PIN/profile isolation, and failure recovery.
- [ ] R6 — Review playback/catalog loading and TV remote navigation for lifecycle, cancellation, empty/error states, and stream handoff.
- [ ] R7 — Verify release workflow, versionCode monotonicity, signing configuration, certificate compatibility, and release artifact contents.
- [ ] R8 — Run lint, unit tests, release build, APK metadata/signature checks, then device/provider testing before declaring ready.

## Repair log
- First source repair committed on this branch: `77e402bd066f2158c061ac85c58098175f2f12ab` (new profiles default to no locked sections).
- Regression tests committed: `f8f5bf6dcf5f779c8659328027a41fe91e069328`.
- Adult-channel-only parental PIN filter committed: `4463d89ebe6ae3f161e33ab517184c47b9586e94`; legacy whole-section lock migration committed: `45dc84742f78c0f237fc9c5f9fe54243f67005ed`.
- The Cloudflare Worker/DO backend code exists, but the Android app still calls only the local NanoHTTPD server; Worker deployment URL and app-side HTTPS session/polling integration remain outstanding.
- Workflow now ignores tracker-only commits so updating this single file does not cancel code validation.
- Updated CI workflow to validate this repair branch on push; latest validation is pending.
- This tracker file is the single consolidated audit artifact.
- Record each repair here with commit SHA, files changed, test commands/results, and remaining limitations.

## Release gate
A build is **not ready for delivery** until all applicable automated checks pass, the APK is signed with the same certificate as the installed version, versionCode is higher, and the user has a real APK artifact to test. Device/provider checks must be labelled separately from CI checks. Never state “no errors remain” unless every defined check has actually been completed.
