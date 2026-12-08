# ROKHOU CINEMA

Android IPTV application source and automated signed release APK build.

The official product name and Android launcher label are **ROKHOU CINEMA**.

## One unified project

- The complete Android application and its Gradle build are in `Alin8K/`. This is the only active Android build root.
- The Cloudflare pairing Worker is in `cloudflare/rokhou-cinema-pairing/`.
- Project requirements, status, and audit records are kept at the repository root and in `docs/`.
- The root-level `app/` directory is an older, incomplete source snapshot. It is preserved only as reference material and is not compiled or merged into the active application.

The feature-branch validation workflow creates one ZIP named **ROKHOU-CINEMA-FULL-PROJECT.zip** containing the active Android project, Worker, documentation, workflow files, and the separately labelled legacy reference folder. It is a source package, not an installable APK.

See [ROKHOU_PROJECT.md](ROKHOU_PROJECT.md) for the project identity, compatibility notes, and preservation rules. See the Actions tab for validation results and downloadable artifacts.


## Latest integrated audit update

- Adult-channel protection is limited to channels classified as adult content; it is separate from Kids Mode.
- Adult-channel filtering is applied to home/catalog surfaces, favorites, history, recommendations, and library counts.
- Cloudflare phone-pairing Worker includes session expiry, one-time phone submission tokens, and response security headers with regression tests.
- The Android QR flow still uses the local-network receiver; online Worker polling is not yet integrated into the Android app.
- The signed release workflow verifies the permanent keystore before producing the release APK.
