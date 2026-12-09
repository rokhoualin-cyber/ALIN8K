# ROKHOU CINEMA

## Official identity and active source

- Product name and Android launcher label: **ROKHOU CINEMA**
- Active Android Gradle project: `RokhouCinema/`
- Active development branch: `rebuild/rokhou-cinema-from-scratch-20261208`
- Android application ID and Kotlin namespace: `com.alin8k.tv`

The application ID is intentionally preserved so existing installations can receive compatible updates and retain local app data. Do not change it as part of visual or feature cleanup.

The repository path is currently `rokhoualin-cyber/ALIN8K`. The repository name can be changed separately in GitHub settings; this does not require changing the Android application ID.

## Historical source folders

- `Alin8K/` is retained as a historical source snapshot.
- Root-level `app/` is an older incomplete source snapshot.
- Neither folder is used by the active rebuild workflow. Do not copy their files over `RokhouCinema/`.

## Preservation and release rules

- Keep the home-screen layout and its agreed cinematic background behavior stable.
- Do not alter the Coran section during unrelated UI work.
- Preserve subscriptions, profiles, favorites, history, parental settings, and playback progress.
- Commit each verified change to the active development branch.
- A build is complete only after lint and unit tests pass and the APK artifact is present for the exact commit being released.
- A signed upgrade APK must use the established permanent signing key; never replace it with a newly generated key.
- The Android QR flow is integrated through `RemotePairingClient` over HTTPS. Final acceptance still requires a successful Cloudflare Worker deployment, its smoke test, and a real phone-to-TV transfer from a separate internet connection.
