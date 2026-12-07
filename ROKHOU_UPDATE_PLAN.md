# ROKHOU CINEMA — Update implementation plan

## Non-negotiable compatibility and design rules
- Product name: ROKHOU CINEMA.
- Keep Android applicationId and namespace `com.alin8k.tv` during this update so existing installs can receive an in-place update.
- Do not remove or reset existing subscription/profile data.
- Do not redesign the approved home screen. Only repair behavior and the approved rotating background.
- Keep the legacy root `app/` untouched until its contents are compared and migration is proven safe. The active Android Gradle project is `Alin8K/`.

## Implementation order
1. **Build and launch stability**
   - Resolve compile/lint/unit-test failures first.
   - Verify launcher -> 7.5-second ROKHOU intro -> MainActivity.
   - Verify back/exit confirmation and TV remote focus/navigation.
2. **Subscription and storage reliability**
   - Test encrypted SubscriptionStore read/write and legacy plaintext migration.
   - Validate Xtream, M3U/M3U8 and Stalker connection checks, status, channel counts and expiry metadata.
   - Preserve data on decryption/storage errors; never silently overwrite unreadable data.
3. **IPTV browsing and playback**
   - Validate Live, Films, Series and Sport catalogs independently.
   - Fix loading/error/empty states, category navigation, preview and full player handoff.
   - Validate playback, next/previous channel, resume, subtitles/audio, PiP and TV remote controls.
4. **Settings and access**
   - Verify all settings screens and persisted preferences.
   - Validate adult-channel-only parental filtering and PIN protection.
   - Keep profile data isolated and backup/restore safe.
5. **Phone-to-TV subscription transfer**
   - Integrate the Cloudflare Durable Object API into Android (session creation, QR display, authenticated polling and one-time receipt).
   - Use an internet-reachable deployed Worker URL; do not pretend local Wi-Fi transfer works over the internet.
   - Accept only Xtream, Stalker, M3U and M3U8 subscription submissions from the phone page; do not expose app editing controls.
   - Keep local Wi-Fi pairing only as an explicit fallback until Cloudflare integration is verified.
6. **Release validation**
   - Run lint, unit tests and signed release build.
   - Install/update on Android phone and Android TV, then test real provider streams.
   - Publish a direct APK only after the build succeeds and artifact is verified.

## Current verified baseline
- Active project: `Alin8K/`; legacy root `app/` is separate.
- Application ID: `com.alin8k.tv`.
- The launcher activity points to SplashActivity; the intro is present in SplashActivity.
- Phone QR transfer currently uses the local NanoHTTPD server and tells the phone to use the same Wi-Fi.
- Cloudflare Worker and Durable Object code exist, but the Android client does not yet call the Worker API.
- Release workflow requires the permanent signing-key secrets and runs lint, unit tests, assembleRelease, then uploads/publishes the APK.
- Do not label features as verified until CI and device/provider testing prove them.
