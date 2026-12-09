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

## Consolidated release audit — 2026-12-09 (main run #569)

- Current main commit: `1b7acf9e4e888b642c5a061fe77d3648338b4045`.
- Run `48400672226` completed successfully. All Release build steps passed, including permanent keystore alias validation, `lintRelease`, `testReleaseUnitTest`, `assembleRelease`, artifact upload, and GitHub Release publication.
- Signed Release artifact: `ROKHOU-release-APK`, artifact ID `16332273997`, SHA-256 `6465a7b6e3d0ca094525682bfa1116348b0f528af70b96094d6bab87236dd140`, created 2026-12-09. This artifact represents the current main commit and the QR integration only; it is **not** the promised all-features consolidated update.
- The Android project still uses `applicationId = com.alin8k.tv`; run-number versioning yields `versionCode=569` and `versionName=1.2.569` for this build. The installed app's signing certificate has not been compared with the Release certificate, so install-over compatibility is not yet proven.
- QR integration is now present in the main Android app through `RemotePairingClient`; the Cloudflare Worker exposes session creation, one-time phone submission, and authenticated TV polling. CI success does not replace a real cross-network phone-to-TV transfer test or deployment/runtime confirmation of the configured Worker endpoint.
- Main source audit reconfirmed the home background list is 20 curated images, not the requested 50 nature backgrounds. The 60-second rotation is present. Separate complete section libraries are not yet proven.
- Main source audit found no `ROKHOU WORLD` or `FREE IPTV` implementation markers in `MainActivity.kt`; these remain outstanding, not completed features.
- Playback source inspection did not establish visible in-player next/previous controls or subtitle/audio track selection; these remain to be verified and implemented as needed.
- Open draft PRs #5, #6 and #7 are not safe to merge wholesale. The rebuild PR #7 explicitly states it is a skeleton and not a replacement for the active project. Repair/QR branches are divergent from main; select changes individually only after reviewing exact file diffs and validation.
- Do not publish run #569 as the all-features update. Continue the consolidated implementation on the original `Alin8K/` project, preserve the approved Home layout, application ID, encrypted data and permanent signing configuration. Re-run the full CI suite only after the agreed feature set is implemented.
- Remaining release gates: implement and test the 50 nature backgrounds and section-specific libraries; implement ROKHOU WORLD and FREE IPTV; finish Films/Séries browsing and in-player navigation; verify settings/intro/branding; expand regression tests; deploy and test QR from separate networks; compare APK signing certificates; and run real device/provider tests.

## Source-level continuation check — 2026-12-09 (main)

- Re-read active Android source at commit `1d236c2efcb7aeac3b018c665816f8a9b2a1724a`; this commit is newer than the previous audit snapshot.
- The active app already has a shared `MediaCategoryPage` with a distinct Films hero/details/poster-row presentation and a Séries grouping/episode path. This is a partial existing implementation, not proof of the full approved browsing design or season/episode metadata completeness. Preserve and improve it rather than replacing it wholesale.
- The active player already contains queue URL/title/header data, playback speed, retry handling, and a Media3 track-selection dialog helper. However, visible in-player previous/next navigation for the queue is not yet confirmed from the inspected UI; subtitle/audio track selection is available through the helper but needs end-to-end UI verification.
- The current background library is exactly 20 mixed cinematic/space/family/sport/spiritual images in one `cinemaBackgrounds` list. The 50 requested nature images and independent section libraries are not present in this source snapshot.
- `HomePage` currently has navigation entries for Home, Live TV, Films, Séries, Sport, Library, Search, and Settings. Do not import a divergent UI branch wholesale; compare the approved Home requirements against exact changes before modifying layout.
- The source tree has no dedicated ROKHOU WORLD or FREE IPTV Android module/source file, and the active `MainActivity.kt` has no such section marker. These remain implementation tasks.
- The next safe code work must be split into reviewed commits within the single active `Alin8K/` project: (1) background catalogue/data and fallback tests without changing Home composition; (2) World/add-on catalog model and screens; (3) Films/Séries and player queue controls; (4) integration tests and release validation. Do not call any stage complete until its tests pass.



## ROKHOU WORLD follow-up repair — 2026-12-09

- Reviewed the current WORLD add-on detail and season/episode flow on the feature branch.
- Fixed metadata fallback behavior: when an add-on detail response omits poster/background or returns blank id/type/name fields, the detail model now preserves the catalog metadata rather than replacing it with empty values.
- Fixed season initialization: when a series provider exposes seasons beginning at a number other than 1 (for example, season 2 only), the UI now selects the first season actually returned instead of showing an empty episode list.
- Metadata lookup failures are no longer silently swallowed; the UI retains a readable error while still attempting the stream endpoint as a fallback.
- Added regression tests for catalog-artwork fallback, blank metadata identity fallback, and a series whose first available season is season 2.
- Commits: `030c574522bd09df26a206b35f4bdd616afaf144`, `5da4f4c350809ff24d0e952974f02d54476b41db`, `336b66c778728911210448e546d8d7e93c8e5949`.
- Automated validation for these commits is pending. This repair does not complete unified search, full add-on capability negotiation, complete subtitle format support, device/remote validation, or the remaining FREE IPTV discovery/availability work.

- Additional WORLD search repair: saved add-ons are now opened automatically on entry when a previously saved source exists. Search now scans catalogs across all saved add-ons, continues past an unavailable source/catalog instead of aborting the whole search, deduplicates results, and reports when no source/catalog could provide results. Commit: `965570c6ece5242698d140a1223dec807567bc75`. CI validation is pending; this does not constitute proof of complete metadata/capability coverage or device validation.
- WORLD search cancellation handling: canceled searches now propagate coroutine cancellation rather than swallowing it as a source error, preventing stale network/catalog work from continuing after the query changes. Commit: `19d31feccad191d365c248951e238ec22c2811dc`. Validation pending.

- Follow-up cancellation safety: manifest/detail/episode subtitle operations now rethrow coroutine cancellation; optional subtitle lookup treats provider failures as optional but no longer swallows cancellation. Commit: `5a4eaf7dd6d307b2561fe6a611b6d1b766f2f296`.
- Playback queue subtitle continuity: previous/next queue navigation now rebuilds each MediaItem through the subtitle-aware builder instead of dropping the selected WORLD subtitle on queue changes. Commit: `0c4e13f64dd3afb28905d37f3d678c82d1e20169`.
- Both changes are awaiting CI validation. They do not yet provide per-episode subtitle selection across a full season queue; that remains an enhancement to verify/implement.

- URL credential policy: added shared validation that rejects user-info and authentication parameters embedded in query strings (username/password/token/API key/MAC) for both WORLD add-on manifests and FREE IPTV public playlists. Added regression coverage for credential and non-credential query parameters. Commits: `de3b7518819f02c513684c1025c02e5ff3e2ce8f`, `27fea31d5be425cc1a7ee7651e5ff145a77fefe0`, `213bc9fc3ecf0e43eb67445ec8bb6687556c4e7d`, `c865b63856d245306f7980944fead075589f8fcf`. CI validation pending.

- WORLD capability negotiation: the manifest model now exposes declared resources. Catalog search, metadata detail, stream lookup, and subtitle lookup honor declared capabilities; legacy manifests without a resources list retain endpoint compatibility. Added tests for declared and legacy capability behavior. Commits: `e80c557a15f8bd4993a50f9164bb296e6dbbaf36`, `45009ef5b5c8a0b13b08e73759e7d321c721ab8e`, `8424edc16907a12567f3b27351dbcf3fe2295ea6`. CI validation pending.
- WORLD capability feedback: when an add-on does not declare stream support, the detail screen now explains that playback capability is unavailable instead of silently presenting an empty stream list. Commit: `094ad8a331fe76c404f1afa3b80d41ab060f0304`. CI pending.
