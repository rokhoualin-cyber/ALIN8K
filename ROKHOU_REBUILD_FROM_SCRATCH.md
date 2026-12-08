# ROKHOU CINEMA — Rebuild from Scratch

## Decision
Build a new, clean Android application foundation from scratch. Do not continue patching the legacy Android implementation as the new application foundation.

## Safety rules
- Keep all existing source files and branches intact as read-only reference material.
- Do not delete, rename, or overwrite the legacy application source during the rebuild.
- Work only on `rebuild/rokhou-cinema-from-scratch-20261208` until validation is complete.
- Keep the application identity `com.alin8k.tv` and display name `ROKHOU CINEMA`, subject to signing/version compatibility verification before any upgrade APK is issued.
- No APK is declared install-over compatible until its signing certificate is verified against the installed release.
- Keep the agreed home-screen design unchanged; do not introduce new panels, cards, sidebars, or redesigns.

## Product scope
1. New clean Android project structure and reproducible Gradle build.
2. ROKHOU CINEMA launch branding and agreed cinematic home screen.
3. Navigation and browsing for Live TV, Films, Series, Kids, and Sport.
4. IPTV support for Xtream, Stalker, M3U, and M3U8.
5. Playback, preview, full-screen player, and next/previous channel navigation.
6. QR pairing: TV creates a short-lived one-use session; a phone on any network may submit exactly one IPTV subscription; no other TV/app management actions are exposed.
7. Parental PIN protection focused on adult-channel blocking.
8. French user-facing interface.
9. Automated tests, APK build, source archive, and real-device verification.

## Build sequence
- Milestone 0: isolate a clean rebuild branch and record requirements.
- Milestone 1: create a minimal Android app skeleton; verify Gradle build and launch.
- Milestone 2: implement navigation shell and the agreed home screen.
- Milestone 3: implement subscription models, storage, and import validation.
- Milestone 4: implement IPTV catalogue and playback flows.
- Milestone 5: implement remote QR subscription-only pairing and security tests.
- Milestone 6: implement parental controls and remaining screens.
- Milestone 7: run static checks, unit tests, APK build, signing-compatibility checks, and device tests.

## Acceptance gates
- Each milestone is committed separately.
- No milestone is called complete without a successful check or a clearly recorded manual test.
- Keep the old app installable until the new build is proven and update-signing compatibility is confirmed.
- Do not merge to the default branch or publish a release until all acceptance gates pass.

## Current status
Milestone 0: branch created from `main`; rebuild specification recorded.
Milestone 1: not started.
