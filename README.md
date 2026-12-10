# ROKHOU CINEMA

ROKHOU CINEMA is maintained as **one Android project and one authoritative project record**.

## The only source of truth

- **Project master / status / repairs / next steps:** [ROKHOU_MASTER_TRACKER.md](ROKHOU_MASTER_TRACKER.md)
- **Only Android Gradle project:** `Alin8K/`
- **Only Android app module:** `Alin8K/app/`
- **Cloudflare QR Worker:** `cloudflare/rokhou-cinema-pairing/`
- **Product requirements:** `docs/ENTERTAINMENT_PLATFORM_SPEC.md`
- **Platform roadmap:** `docs/PLATFORM_ROADMAP.md`

There is no second root-level Android `app/` source tree. Do not create or copy another Android project.

## Build and delivery

The GitHub Actions workflow is `.github/workflows/android-apk.yml`. A feature-branch validation APK is a **debug validation build**, not a signed release. A release APK is not ready until the workflow succeeds on the exact current commit and its artifact, version, package ID, and signing certificate have been checked.

See the [GitHub Actions run list](https://github.com/rokhoualin-cyber/ALIN8K/actions) and the [current development PR](https://github.com/rokhoualin-cyber/ALIN8K/pull/9).

## Important limitations

A feature is not considered complete merely because a button, tab, Kotlin class, or backend endpoint exists. The master file distinguishes source presence, CI verification, and real-device/provider testing. QR internet transfer, ROKHOU WORLD completeness, section-specific backgrounds, and FREE IPTV public-source discovery must not be described as fully working until their stated tests pass.
