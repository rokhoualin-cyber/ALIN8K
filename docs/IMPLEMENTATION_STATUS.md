# ROKHOU CINEMA — Implementation Status

Last updated: 2026-12-06 — release build #396

## Implemented in source — CI verification passed; device verification pending

| Area | Current implementation | Verification |
| --- | --- | --- |
| Home and navigation | Full-screen cinematic background, progressive content rows, right-side navigation, home Settings shortcut, clock and Wi-Fi indicators | Release CI build #395 passed; actual TV/remote visual test pending |
| Settings | Profiles, PIN protection, themes, 36 backgrounds, playback options, subscriptions, network diagnostics, screensaver, backup/restore, notifications, remote shortcuts and system information | Release CI build #395 passed; each control still requires device-level interaction tests |
| Branding | ROKHOU CINEMA identity and seven-second opening screen | Release CI build #395 passed; visual test pending |
| Backgrounds | 36 cinematic backgrounds, persistent selection, optional 30/60-second rotation and smooth transitions | Release CI build #395 passed; image delivery depends on network and Unsplash availability |
| Screensaver | TV/Leanback-only idle overlay, five-minute default, configurable timeout, rotating backgrounds, large clock/date, remote-key dismissal | Release CI build #395 passed; real TV idle and remote test pending |
| Player | Sleep timer, playback speed for single-stream playback, resume/progress and bounded reconnect attempts; PiP entry is user-controlled | Release CI build #395 passed; source/provider-specific device tests pending |
| Live TV | Xtream Codes, M3U/M3U8 and Stalker sources; country/bouquet navigation, mini preview, EPG, favorites, custom lists and four-screen playback | Release CI build #395 passed; provider playlist and device tests pending |
| Movies and series | Provider catalogue filtering, search, posters, metadata where available, season/episode grouping and resume data | Release CI build #395 passed; provider data and device tests pending |
| Subscriptions | Separate AES-GCM/Android-Keystore encrypted subscription stores per family profile; QR and local phone pairing; user-added subscription editing/deletion; official source protected from ordinary-user modification | Release CI build #396 passed; provider and phone-pairing tests pending |
| Profiles and Kids Mode | Up to five profiles; separate encrypted subscriptions, favorites, history, VOD progress, appearance and profile-specific content locks; PIN protection, adult-content filtering and daily app-foreground-use counter with parent-PIN override | Release CI build #396 passed; five catalogue regression tests pass; device tests pending; counter is app-foreground time, not device-wide screen time |
| Library and discovery | Profile-aware favorites/history, local catalogue search and history-based recommendations | Release CI build #395 passed; catalogue/profile tests pending |
| Music and documentaries | Catalogue-driven destinations and M3U audio/radio classification | Release CI build #395 passed; provider playlist tests pending |
| Games | Millionaire-style 10-question quiz with 50/50 help, logic-riddle quiz and memory-pairs game; local/offline and remote-friendly | Feature branch CI run #728 passed; TV remote test pending |
| Sports Center | ESPN scoreboard/standings integration for seven football competitions plus NBA, WNBA, MLB, NFL and NHL; automatic refresh every 60 seconds for matches and every five minutes for standings; separate local channel/EPG reminders | Release CI build #396 passed; live provider availability and TV/device notification tests pending |
| Build checks | Android lint, five focused JUnit regression tests and signed release assembly | Build #396: lintRelease passed, testReleaseUnitTest executed successfully, assembleRelease passed, signed APK artifact uploaded and GitHub Release asset published. |

## Not yet complete — do not advertise as working

- Generative AI assistant, true AI recommendations and live AI translator/voice dubbing/subtitle synchronization. The current AI CINEMA page provides local catalogue search and history-based recommendations only. Generative chat, semantic recommendations and live translation require a configured secure provider/proxy or on-device models; no API secrets may be embedded in the APK.
- Full language switching and complete Arabic RTL / French / English localization.
- Broader Sport Center coverage beyond the current seven football competitions, including other sports, deeper statistics and guaranteed provider availability. The current football fixtures, scores and standings are already connected to ESPN endpoints; the separate 15-minute channel reminder is not a match-kickoff alert.
- Background music playback and licensed lyrics/catalogue integration.
- Complete metadata-rich movie/series details, cast and external trailers where lawful data is available and returned by the provider.
- Recording, only where the provider, rights, platform and storage explicitly permit it.
- Advanced audio/subtitle track selection beyond the formats exposed by the active Media3 source.
- True synchronized Watch Party with shared playback position and live chat. Current Watch Party sends a shareable invitation only; a persistent room backend and Android client integration are not yet deployed.
- Cloud activation and subscription transfer between devices. Local QR/Wi-Fi pairing is implemented; the cloud backend, production domain, encrypted transfer client and account/device binding are not deployed.
- Full regression, performance and remote-navigation testing on actual TV/box/phone devices.

## Release verification

The GitHub Actions workflow runs on pushes to main and can also be started manually. A release APK is published only after Android lint and signed assembly succeed; unit tests run when test sources are present.

A successful CI build does not prove installation, launch stability, provider playback, remote navigation or certification on every TV/box/phone. Those require real-device testing. The current #396 release includes the Arabic catalogue search fix, streaming Xtream movie catalogue loading, and five passing catalogue regression tests. Source review also confirms per-profile encrypted subscription stores and a live ESPN-backed football Sport Center; these had been incorrectly listed as pending in earlier status notes. A user-reported app-closing issue remains open until reproduced and validated on the affected device. Lint currently reports non-blocking compatibility/deprecation and dependency-update warnings; these were not treated as build errors.


## Independent expansion branch — CI validation passed

The branch `feature/rokhou-cinema-expansion` contains the following source changes, kept inside the active `Alin8K/` Android project:

- Sport Center now uses sport-specific ESPN endpoint paths and adds NBA, WNBA, MLB, NFL and NHL alongside the existing seven football competitions. Availability depends on the public ESPN endpoints and each competition's returned data.
- Games & Entertainment now includes a 10-question Millionaire-style quiz with a 50/50 helper, a separate logic-riddle quiz, and a local memory-pairs game. All are offline/local and remote-friendly.
- No other repository's source files, package IDs, subscription data, credentials or databases were copied.

GitHub Actions run #728 completed successfully: Android validation passed, the validation debug APK was assembled and uploaded, and the complete source project package was uploaded. Artifacts are attached to workflow run `51044885435`. TV/remote and phone behavior still require real-device validation. The feature branch is still a draft PR and has not been merged; the main-branch release APK does not contain these changes.
