# ROKHOU IPTV PREMIUM

## Official project identity

- Product name: **ROKHOU IPTV PREMIUM**
- Android launcher label: **ROKHOU**
- Gradle root project name: **ROKHOU**
- Main development branch: `main`

## Compatibility and migration notes

The current Android application ID and Kotlin namespace are still `com.alin8k.tv`.
They are intentionally preserved in this identity pass so existing installations can
continue receiving compatible updates. Changing the application ID would make Android
treat the next build as a different app and may interrupt updates or access to locally
stored app data. A package/namespace migration must therefore be planned and tested
separately before it is applied.

The repository's current GitHub path is `rokhoualin-cyber/ALIN8K`.
The product identity is ROKHOU IPTV PREMIUM; the repository path can be renamed
separately in GitHub settings when the owner is ready. Renaming the repository does
not require changing the Android application ID.

## Project preservation rules

- Continue development from the existing codebase and preserve existing features.
- Keep completed changes committed to GitHub.
- Do not delete user subscriptions, profiles, favorites, history, or settings during
  branding or package migrations.
- Build and verify the APK after each meaningful change.
