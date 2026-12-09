# ROKHOU CINEMA

Android IPTV application. The official product and launcher name is **ROKHOU CINEMA**.

## Active source

- The active Android application and Gradle project are in `RokhouCinema/`.
- The current development branch is `rebuild/rokhou-cinema-from-scratch-20261208`.
- The Android application ID remains `com.alin8k.tv` to preserve compatibility with existing installations and their local data.
- `cloudflare/rokhou-cinema-pairing/` contains the phone-pairing Worker and its tests.
- `Alin8K/` and the root-level `app/` are retained as historical reference snapshots. They are not used by the active ROKHOU CINEMA rebuild workflow.

## Validation and APKs

The `.github/workflows/rokhou-rebuild.yml` workflow validates the Worker, runs Android lint and unit tests, builds the debug APK, and attempts a signed upgrade APK when the required signing secrets are available.

A source commit is not proof of a successful build. Download an APK only from a completed workflow run with a matching commit SHA and a verified artifact.

See [ROKHOU_PROJECT.md](ROKHOU_PROJECT.md) for compatibility and preservation rules. The QR pairing feature currently uses the local-network Android receiver; internet-based Worker polling is not yet integrated into the Android app.
