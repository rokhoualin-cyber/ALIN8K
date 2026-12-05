# ROKHOU CINEMA — Implementation Status

Last updated: 2026-12-06

## Source changes currently committed

| Capability | Source status | Verification |
| --- | --- | --- |
| Player sleep timer: 15/30/60/90 minutes and cancel | Implemented | Pending CI build and device test |
| Player playback speed controls: 0.75×, 1×, 1.25×, 1.5× and 2× | Implemented for single-stream playback | Pending CI build and device test |
| Kids daily viewing limit (0–240 minutes), daily usage persistence and parent-PIN override | Implemented per profile; counts foreground app time while Kids Mode is enabled | Pending CI build and device test |
| 20 cinematic backgrounds, persistent selection and optional 30/60-second rotation | Implemented | Pending CI build and visual test |
| Smooth background transitions | Implemented | Pending CI build and visual test |
| Last five channels on Home using profile history | Implemented | Pending CI build and device test |
| M3U music/radio stream classification | Implemented | Pending provider playlist test |
| Music and Documentaries destinations | Implemented, catalogue-driven | Pending provider playlist test |
| AI Cinema local catalogue finder and history-based suggestions | Implemented as local discovery, not a generative AI service | Pending CI build and catalogue test |
| Personal Library overview | Implemented using profile-aware favorites/history stores | Pending CI build and profile-switch test |
| Remote-friendly quiz game | Implemented locally with scoring and replay | Pending CI build and TV remote test |
| Personal Library hub for favorites/history/profile settings | Implemented using existing profile-aware stores | Pending CI build and profile-switch test |
| Remote-friendly local quiz | Implemented | Pending CI build and TV remote test |

## Existing source features audited for reuse

- Xtream Codes, M3U/M3U8 and Stalker source support, encrypted subscription persistence and QR/phone pairing.
- Profile-specific favorites and recent history.
- EPG repository and sports reminder receiver.
- Sports data repository and sports screens.
- PIN protection, per-profile section locks and Kids Mode.
- VOD resume/progress storage.
- Four-screen playback and bounded reconnect attempts.
- Theme selection and in-app GitHub release update check.

## Not yet complete — do not advertise as working

- Generative AI assistant, true AI recommendations and live AI translator/voice dubbing/subtitle synchronization. These require a configured secure provider or on-device models; no API secrets may be embedded in the APK.
- Full language switching and complete Arabic RTL / French / English localization.
- Backup/restore with protected credential handling.
- Idle screensaver with clock.
- Enforced per-child viewing-time limits.
- Full Sport Center fixtures, results, standings and statistics from a verified data provider.
- Background music playback and licensed lyrics/catalogue integration.
- Complete metadata-rich movie/series details, cast and external trailers where lawful data is available.
- Recording (only if provider, rights, platform and storage permit).
- Advanced audio/subtitle track selection, playback speed and player settings where supported by the source/player.
- Full regression, performance and remote-navigation testing on actual TV/box/phone devices.

## Current test build scope

This release candidate includes the committed UI/player improvements above. It is not the completion of every item in the master plan; the not-yet-complete list below remains explicit. Provider-dependent and credential-dependent integrations cannot be marked complete without a configured lawful data/service provider and device validation.

## Release policy

Intermediate commits do not publish APKs. The release workflow builds only for a commit message containing `[release]` or a manual workflow dispatch. The test APK build must pass lint, unit tests and signed assembly before it can be shared.

A successful CI build is not proof of installation or device behavior. Those require separate user/device testing.


## Current expanded test candidate

This candidate also includes selectable playback speed and a profile-specific daily Kids Mode viewing limit with persistent daily usage and a parent-PIN override. The limit counts foreground app time while Kids Mode is active; it does not claim to monitor other apps or device-wide screen time.
