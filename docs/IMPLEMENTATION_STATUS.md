# ROKHOU CINEMA — Implementation Status

Last updated: 2026-12-05
This file tracks repository changes separately from release/device verification.

## Added to source since the approved master plan

| Capability | Source status | Verification |
| --- | --- | --- |
| Sleep timer in the player (15/30/60/90 minutes, cancel) | Implemented in source | Pending final release build and device test |
| 20 selectable cinematic backgrounds | Implemented in source | Pending final release build and visual test |
| Optional background rotation (30/60 seconds) | Implemented in source; rotates on Home, Live, Movies and Series while app is foregrounded | Pending final release build and device test |
| Smooth background transition | Implemented in source | Pending final release build and visual test |
| Last five played channels on Home | Implemented in source using the existing per-profile recent history | Pending final release build and device test |
| Music and radio category recognition in M3U | Implemented in source | Pending final release build and tests with real provider playlists |
| Music and Documentaries catalogue destinations | Implemented in source, driven by provider groups/metadata | Pending final release build and tests with real provider playlists |

## Existing code audited and intended for reuse

- Xtream Codes and M3U source loading, encrypted subscription persistence and QR/phone pairing.
- Profile-specific favorites and recent history.
- EPG repository and sports reminder receiver.
- Sports data repository and sports screens.
- PIN protection, per-profile section locks and Kids Mode.
- VOD resume/progress storage.
- Four-screen playback and bounded reconnect attempts.
- Theme selection and in-app GitHub release update check.

These existing features still require regression checks against the final build and representative provider/device tests.

## Pending implementation

- Full navigation and page completion for the 13 approved main destinations.
- Cinema and Series detail metadata, filters and continuation flows.
- AI Cinema tools and the optional AI translation pipeline (must have a safe configured speech-processing/translation/TTS route; no embedded secret keys).
- Sport Center completeness and team/league preferences.
- Music playback enhancements and background audio lifecycle.
- Kids viewing-time enforcement and family-safe catalogue rules.
- Backup/restore with protected credential handling.
- Screensaver and viewing-time statistics.
- Player track selection, speed and sleep timer integration checks; quality/reconnect status.
- Recording only where provider, rights, platform and storage permit.
- Language/RTL completion and final remote/touch navigation review.
- Final signed APK, installation/upgrade test and release link verification.

## Build policy

Intermediate commits do not publish APKs. The Android release workflow builds only when a commit message contains `[release]` or when manually dispatched. The single final release commit will trigger the signed APK build after source review is complete.

A successful CI build is not a substitute for testing on an Android TV/box/phone. Device validation must be reported separately.
