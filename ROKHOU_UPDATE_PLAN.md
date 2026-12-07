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


## 7. New standalone game section — QUIZ MILLIONNAIRE
- Add a separate `QUIZ MILLIONNAIRE` experience inside the existing Games section; do not change the approved home-screen layout or navigation design beyond the agreed Games entry if one is already present.
- Each round contains exactly 15 questions, progressing from easy to difficult, with four answer choices per question.
- Game mode: one player per round, with points/score tracking and a leaderboard/ranking so results can be compared.
- Include these four lifelines: `50/50` (remove two wrong answers), `Audience` (show a simulated audience vote), `Phone a Friend` (show a hint), and `Switch Question` (replace the current question).
- Use virtual points and a fictional prize ladder only; no cash wagering, paid entry, or real-money prizes.
- Add a polished TV quiz-show presentation: question stage, answer choices, progress/virtual prize ladder, clear correct/wrong feedback, and optional sound effects that can be muted.
- Save round progress and results locally; handle app restart without corrupting the round. Keep a built-in offline question pack, with a safe path to add more reviewed question packs later.
- Questions must have one verified correct answer, plausible distractors, and categories such as general knowledge, sport, cinema, history/geography, and a separate child-friendly pack. Apply age-appropriate content in Kids mode.
- Test remote-control focus and navigation on Android TV as well as touch interaction on phones/tablets.
- This is a planned feature until implemented, built, and tested; do not advertise it as available before that validation.


## 8. Arabic-first ROKHOU UNIVERSE experience
- The new ROKHOU Universe features must be presented in Arabic, not French. Use right-to-left (RTL) layouts, correct Arabic shaping, readable Arabic typography, and Arabic numerals/labels consistently across screens.
- Keep the approved home screen unchanged. Add these as independent sections within the app:
  - **من سيربح المليون؟** — exactly 15 questions per round, four Arabic answer choices, Arabic instructions and feedback, and the four lifelines labeled **احذف إجابتين** (50/50), **استعن بالجمهور**, **استعن بصديق**, and **بدّل السؤال**. Question packs, categories, score ladder, results, and leaderboard are Arabic.
  - **البحث الذكي** — unified search across the user's available subscriptions and catalogs; Arabic screen labels and search guidance. Search should return only content actually available from connected sources.
  - **نادي السينما** — family/user profiles, watchlist, continue-watching and viewing history, achievements and badges; Arabic interface.
  - **المنبّه الذكي** — reminders for programs/events when supported by available EPG or schedule data; Arabic interface and clear unavailable-data states.
  - **تحدّي اليوم** — daily five-question challenge, Arabic questions and choices, categories, points, achievements and history.
- Games must be Arabic end-to-end: question text, four choices, category names, help/lifeline descriptions, confirmations, scores, results, rankings and any sound/voice prompts. Do not ship English or French placeholder questions.
- Use an Arabic-capable font and verify RTL behavior, punctuation, mixed numbers, focus order and remote-control navigation on Android TV, plus touch interaction on phones/tablets.
- Keep all points, prizes and rankings virtual and non-monetary. Do not require paid entry or offer cash prizes.
- These are planned features until implemented, built and tested; do not advertise them as available before validation.
