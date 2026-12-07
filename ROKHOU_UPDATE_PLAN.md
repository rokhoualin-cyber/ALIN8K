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

## 8. ROKHOU UNIVERSE — French feature names, Arabic game experience
- Keep feature/module names in French or their established international names, as normal app branding: **SMART FIND**, **CINEMA CLUB**, **REMINDER**, **DAILY CHALLENGE**, and **QUIZ MILLIONNAIRE**. Do not translate every feature name into Arabic.
- The **QUIZ MILLIONNAIRE** game itself must be fully in Arabic: all 15 questions, four answer choices, instructions, lifeline descriptions, confirmations, correct/wrong feedback, score/prize ladder, results, ranking and any spoken/host prompts. Do not use French or English placeholder questions.
- The game should feel like participating in the actual television quiz-show format, not like a plain translated quiz form:
  - An Arabic host/presenter introduces the round and reads/presents each question in natural Arabic.
  - A dedicated question stage shows one question at a time, with four clearly presented answer choices and a dramatic reveal/confirmation sequence.
  - The player selects an answer using Android TV remote or touch; provide a clear confirm-answer step before locking it in.
  - Use suspenseful transitions, answer-lock animation, correct/wrong reveal, progress through 15 questions, and a virtual prize ladder.
  - Present the four lifelines in natural Arabic: **حذف إجابتين** (50/50), **سؤال الجمهور**, **الاتصال بصديق**, and **تبديل السؤال**. Each must behave as specified and be usable only within its rules.
  - Include an Arabic welcome screen, rules, start/resume, pause/exit confirmation, end-of-round result and replay flow.
- Arabic presentation must use proper RTL layout, connected Arabic letter shaping, readable Arabic typography, and carefully tested mixed Arabic/number formatting. Verify remote focus order on Android TV and touch interaction on phones/tablets.
- **SMART FIND** should search across content actually available in the user's connected subscriptions; keep its feature name, but use clear Arabic guidance/results where appropriate.
- **CINEMA CLUB** should provide profiles, watchlist, continue-watching, viewing history and achievements; keep its feature name, with Arabic interface text where appropriate.
- **REMINDER** should provide reminders when supported EPG/schedule data exists, and clearly explain when schedule data is unavailable.
- **DAILY CHALLENGE** should offer a daily five-question challenge; the questions and gameplay are Arabic even though the module name remains in English/French branding.
- Keep all points, prize values and rankings virtual and non-monetary. No paid entry or cash prizes.
- Keep these features in independent sections and do not redesign the approved home screen. They remain planned until implemented, built and tested; do not advertise them as available before validation.

### QUIZ MILLIONNAIRE — full spoken TV-show experience and replay variety
- This must be a complete hosted television-style game, not a static quiz screen or a silent list of questions.
- Use an audible Arabic presenter/host throughout the show: welcome the contestant, explain the rules, read every question and its four answers aloud, react to selections, build suspense before revealing the result, comment on correct/wrong answers, announce milestones and conclude the episode. Spoken audio must be synchronized with the on-screen show flow; provide mute/volume controls and readable captions as an accessibility option.
- Make the episode feel continuous and hosted, with intro music/theme, studio atmosphere, transitions, pauses for the contestant to think, answer lock-in, suspense, reveal, virtual prize ladder and a proper end-of-show sequence. Do not rely on text-only dialogue or silent placeholder audio.
- Build a substantial Arabic question bank, organized by topic and difficulty, with reviewed answer keys. Every new round must draw a fresh randomized 15-question set with difficulty progression and no duplicate question within that round.
- On replay after losing or finishing, generate a different question set. Track recently used question IDs across rounds and avoid repeating them until the available bank for the relevant topic/difficulty is exhausted; only then may questions recycle. Randomize answer order where safe, while keeping the correct answer mapping accurate.
- Ensure every question has exactly one verified correct answer. If the bank cannot provide enough eligible questions, show a clear message rather than silently repeating questions in the same round.
- Test the full spoken flow, Arabic pronunciation/RTL captions, remote-control selection/OK confirmation, pause/resume, lifelines and replay with a new question set on Android TV; also test touch and audio controls on phones/tablets.

### Additional approved quality-of-life ideas for the game
- **Contestant profile and welcome:** allow an optional player nickname, remember the last selected profile, and have the host greet the contestant naturally; do not require account creation or internet access.
- **Presenter voice and accessibility:** provide selectable Arabic voice styles when supported by the device, speech rate, separate presenter/music/effects volume controls, mute, and captions. If Arabic text-to-speech is unavailable or sounds poor on a device, use bundled, properly licensed recorded Arabic voice assets as the fallback; never leave silent placeholder narration.
- **Studio modes:** offer a standard studio presentation and a reduced-effects mode for quieter play. Keep the same game rules and question bank in both.
- **Fair lifelines:** make Audience and Phone a Friend explicitly simulated game helpers, not claims of real audience polling or real phone calls. Their hints must be generated from the question's verified answer data and must not reveal incorrect answer keys.
- **Question review and variety:** tag every question by topic, difficulty, age suitability and stable unique ID; review Arabic spelling, factual accuracy, ambiguity and answer-key uniqueness before shipping a pack. Avoid repeating questions across recent rounds and offer a clear “new episode” action.
- **Progress and records:** show personal best, highest virtual prize tier, completed rounds, correct-answer streak and category performance. Keep records local to the selected profile, with a reset option requiring confirmation.
- **Daily Challenge connection:** use a separate five-question daily set, with a stable daily selection so restarting the app does not change that day's challenge; rotate to a new set on the next local calendar day. Do not let the daily challenge consume or distort the main 15-question episode history.
- **Safe pause and recovery:** pause narration when the player pauses or backgrounds the app; resume from the same question and state after returning. Never replay a locked answer or advance twice after a lifecycle interruption.
- **TV-first controls:** make focus highly visible, keep answer choices large and comfortably spaced, support D-pad navigation and OK/back, and ensure no essential action requires a mouse or keyboard. On phones/tablets, retain touch controls without changing the TV layout rules.
- **Honest offline behavior:** the built-in reviewed question pack and core game must work offline. Clearly label any future downloadable question packs as optional and verify them before activation.
- **No intrusive monetization:** no ads, paid hints, purchases, cash prizes, betting or real-money leaderboards in the game.
- All these are product requirements to implement and validate, not claims that the features already exist.


## 9. Organized ROKHOU CINEMA product map — no scattered features

### Home (Accueil)
- Preserve the approved home-screen composition exactly: full-screen cinematic background, ROKHOU CINEMA identity, clock/Wi-Fi indicators, compact right-side text navigation and the agreed content rows.
- Do not add feature tiles, random shortcuts, large cards, side panels or extra navigation blocks to the home screen.
- The only planned visual rotation on Home is the cinematic background: prepare a curated library of 20–30 licensed/owned cinematic backgrounds and rotate the background every 60 seconds. Preload safely, avoid flashing/black frames, and provide a setting to pause rotation or choose a fixed background.
- Background changes must never move, resize or replace the agreed navigation, logo, clock, Wi-Fi indicators or content rows.

### Live TV
- Keep country/bouquet browsing, channel list, channel search, favorites, preview panel, full player, EPG/program information, Quad View and next/previous channel controls here.
- Add channel collections and recently watched channels here, not as unrelated home-screen widgets.
- REMINDER may create a reminder from a channel's EPG entry only when a reliable schedule exists.

### Films
- Place CINEMA WORLD here: genre, year, language, country, rating and curated film collections based only on catalog metadata actually available.
- Place TRAILERS & EXCLUSIVES here as a dedicated subsection. Show trailers/clips only from authorized, reachable sources; do not imply that a trailer or film is included in the user's IPTV subscription unless confirmed.
- Film details should contain synopsis, cast/director when metadata exists, duration, release year, available playback sources and add-to-watchlist action.
- Add WHERE TO WATCH to film details/search results: show which connected subscription actually contains the title, only when a reliable catalog match exists.

### Séries
- Keep series discovery, seasons, episodes, episode details, continue-next-episode and series watchlist here.
- Keep series progress separate from film progress and synchronize it with CINEMA CLUB profile history.

### Sport
- Place SPORT ARENA here: sports channels, competitions, fixtures, results and team/competition filters.
- Show live scores or schedules only when a reliable feed/EPG source is configured; otherwise show a clear unavailable state.
- REMINDER can be created from verified match/program schedules.

### Divertissement
- Place QUIZ MILLIONNAIRE and DAILY CHALLENGE here as separate game experiences, with their approved Arabic-first TV-show requirements.
- Place WATCH PARTY here, not on Home. Treat synchronized playback as an optional online feature requiring compatible playback sources and a working coordination service; clearly show when synchronization is unavailable.
- Optional seasonal events and trivia can live here without changing the core navigation or scattering cards across other sections.

### Ma Bibliothèque / CINEMA CLUB
- Make this the personal area for profiles, watchlist, continue watching, viewing history, favorites, achievements and local viewing statistics.
- Keep each profile's data separate. Do not require cloud accounts for local profile features.
- SMART RECOMMENDATIONS can use local viewing history and available catalog metadata to suggest titles, but must never fabricate titles or availability.

### Recherche / SMART FIND
- Search across the user's connected Live TV, Films and Séries catalogs in one place.
- Include filters for type, genre, language and subscription when that metadata exists.
- WHERE TO WATCH should report actual matched subscription sources, not general web availability or guesses.

### Kids / KIDS UNIVERSE
- Place age-appropriate film/series collections, child-friendly games and a child profile here.
- Enforce the approved parental controls and adult-channel-only PIN rules. Do not expose adult catalog items through Kids search or recommendations.

### Audio / ROKHOU RADIO
- Keep radio and audio-only streams in a dedicated Audio section.
- Use only user-provided streams or sources that are authorized for playback. Keep radio playback controls separate from video playback.

### Notifications / REMINDER
- Centralize upcoming reminders and notification preferences here.
- Create reminders only from verified EPG, match or program schedules; show a clear message if schedule data is missing or stale.
- Avoid duplicate reminders and provide edit/cancel controls.

### Paramètres
- Keep subscriptions, profiles, adult-channel PIN, background rotation, audio/accessibility preferences, network, notifications, QR pairing and backup/restore in Settings.
- Do not place entertainment browsing or game content inside Settings.

## 10. Additional approved product features and quality improvements
- **SMART RECOMMENDATIONS:** suggest films/series from the user's real available catalog, using optional local profile history and genre preferences. Explain why a title is suggested and never invent availability.
- **CINEMA CALENDAR:** a calendar of verified film releases, sports fixtures and scheduled programs. Only show dates from configured reliable metadata/EPG sources; distinguish release dates from local broadcast schedules.
- **COLLECTIONS:** curated shelves such as action, family, science fiction, classics and documentaries, generated from actual catalog metadata. Keep shelves inside Films or Séries, not scattered on Home.
- **WHERE TO WATCH:** indicate which connected subscription contains a matching title, with confidence checks to avoid false matches. If no reliable match exists, say it was not found in connected subscriptions.
- **WATCH PARTY:** optional synchronized viewing room under Divertissement, with invite/code, participant status, host controls and clear connection/error states. Do not promise universal synchronization across providers or DRM-restricted sources.
- **SMART RESUME:** resume the last playback position and next episode per profile when the provider/player exposes reliable progress; allow the user to restart from the beginning.
- **CINEMA NEWS:** optional editorial feed inside a dedicated discovery/news subsection, using a configured legitimate news source. It must not interrupt playback or alter Home.
- **AUDIO EXPERIENCE:** independent volume controls for presenter voice, game music and sound effects, plus captions and mute. Do not change film audio settings unexpectedly.
- **Accessibility and usability:** consistent Arabic/French localization, correct RTL shaping, readable text, high-contrast focus, remote-first navigation, touch support, captions and reduced-motion options.
- **Performance and reliability:** lazy-load posters and metadata, cache safely, show loading/empty/error states, avoid blocking the UI, and provide clear offline behavior.
- **Privacy and family safety:** local-first profiles and history, transparent backup/restore, no hidden collection of viewing activity, and parental controls applied consistently to search, recommendations and playback.
- Every feature belongs only to its dedicated section as mapped above. No random feature tiles or extra blocks on the approved Home screen.
- These additions are product requirements only until each is implemented, built and validated on Android TV and phone/tablet. Do not label them available before testing.

## 11. Background refresh — approved Home-only visual change
- Replace the current/placeholder home background set with a curated cinematic collection (target 20–30 backgrounds) covering cinema, landscapes, city night scenes, science fiction and premium theater moods.
- Rotate the background every 60 seconds without changing the approved layout.
- Ensure images are licensed/owned or otherwise authorized for app distribution; optimize dimensions and file sizes for Android TV and mobile.
- Add safe fallback behavior if an image fails to load, and prevent black/blank frames during transitions.
- This is the only planned change to the Home screen's visual composition.
