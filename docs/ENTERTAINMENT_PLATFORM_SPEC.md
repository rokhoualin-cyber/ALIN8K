# ROKHOU CINEMA — Entertainment Platform Master Plan

Status: Approved product scope; implementation and verification are tracked separately.
Repository: `rokhoualin-cyber/ALIN8K`
Default branch: `main`

## Product rule

Every capability belongs to one clear destination, with its own page and settings where appropriate. Do not duplicate an existing capability, stack unrelated controls on Home, create decorative/non-working buttons, or claim unsupported provider/player features. Home is a cinematic overview; secondary content is revealed progressively while scrolling. Preserve the approved full-screen background, right-side vertical navigation, and top clock/Wi-Fi indicators.

## Main navigation

1. ACCUEIL — concise overview, continue watching, featured/live highlights, and recommendations; sections continue below the fold.
2. CINÉMA — movies, genres, country/language/year filters, new/popular lists, movie details, trailers only when supplied by a lawful source, similar titles, and watchlist actions.
3. SÉRIES — series catalogue, seasons, episodes, next-episode flow, episode history, and new-episode reminders when reliable metadata exists.
4. TV EN DIRECT — country/bouquet navigation, channels, preview, EPG, last five channels, favorites, and four-screen multi-view.
5. SPORT CENTER — live/upcoming matches, results, standings, statistics, team/league favorites, and reminders; data availability and provider/source limits must be visible.
6. MUSIQUE — music/radio catalogue and audio player using authorized provider streams; playlists, artists/albums, favorites, background audio, sleep timer, and lyrics only when licensed/available.
7. JEUNESSE — child-safe movies, cartoons, learning content and stories; child profile, PIN/parental rules and viewing-time limits.
8. DOCUMENTAIRES — documentary catalogue and filters driven by real provider metadata.
9. EXPLORER — discoverable catalogues, categories and filters; do not duplicate Cinema/Series/Live lists.
10. MA BIBLIOTHÈQUE — profile-specific favorites, continue watching, recent history, saved lists, and viewing statistics.
11. AI CINEMA — opt-in AI tools in one dedicated destination: AI Movie Finder, recommendations, voice search, content summary, similar-content discovery, live translation, optional voice dubbing, and subtitle synchronization.
12. JEUX & DIVERTISSEMENT — remote-friendly trivia, family quizzes, puzzles and daily challenges; only ship controls for games that actually work.
13. PARAMÈTRES — grouped settings for profiles, appearance, language, parental control, subscriptions, playback, network, backup/restore, app updates and diagnostics.

## Feature placement and acceptance criteria

### Home and navigation
- Preserve full-screen cinematic background, vertical right navigation, clock and Wi-Fi at the top.
- Add content rows progressively below the fold; avoid showing every section at once.
- Keep focus states and D-pad/Back navigation reliable on TV; retain touch usability on phones/tablets.
- No permanent boxed/side panel and no unrelated controls inserted into Home.
- Main pages have distinct visual hierarchy and relevant controls.

### Cinema and series
- Use actual playlist/provider entries and metadata; never fabricate posters, ratings, cast, seasons or synopsis.
- Detail screens show only fields actually supplied by the source.
- Playback opens the existing player and supports resume where duration/position are valid.
- Similar-content and recommendations use available catalogue metadata and local profile history; explain when data is insufficient.

### Live TV and EPG
- Keep country/bouquet grouping and channel preview.
- Keep the last five channels, per-profile favorites, EPG schedule and reminders in Live/TV Guide.
- Four-screen view is available only when four valid stream URLs exist; preserve expand/return behavior.
- Reminder scheduling must respect notification permission and device scheduling limits.

### Sport Center
- Keep match schedules, scores and standings in Sport Center, not on unrelated screens.
- Use a documented data source; show source/update/error state and never invent fixtures or results.
- Team/league favorites and reminders are profile-aware where implemented.

### Music
- Play only streams/catalogue items the user's provider or a licensed integration makes available.
- Keep audio playback controls, background playback and timer in the music player.
- Lyrics and artist/album metadata appear only when returned by an authorized source.

### Kids and parental controls
- Reuse the existing profile and PIN infrastructure; do not create a second profile system.
- Kids mode filters navigation and content, with clear exit/guardian protection.
- Per-profile locks and viewing-time limits must persist and be enforced, not merely displayed.

### AI Cinema and translation
- AI tools are opt-in and grouped in AI CINEMA, with playback-specific controls remaining in the player.
- Live text translation is OFF by default. After the user enables it, the user selects Arabic, French or English; captions then continue automatically only while the source audio can be processed.
- Voice dubbing is a separate optional toggle and can be turned off independently.
- Speech recognition, translation, text-to-speech, subtitle sync and summaries require an explicitly configured/approved service or on-device capability, network handling, privacy disclosure, and error/latency handling. Do not embed secret API keys in the APK or upload protected media/audio without an authorized path.
- No captions or voice output before explicit activation. Preserve original audio unless dubbing is enabled.

### Player
- Keep full-screen playback, remote controls, resume, queue navigation and four-screen live mode.
- Audio/subtitle track selection, playback speed and aspect ratio appear only when supported by the active player/source.
- Sleep timer options: 15/30/60/90 minutes and cancel.
- Network quality and bounded reconnect behavior must be truthful and visible.
- Recording is disabled unless the provider, content rights, platform and available storage explicitly permit it.
- AI translation controls belong in the player; AI discovery and preferences belong in AI CINEMA/settings.

### Personal library and profiles
- Reuse existing profile-aware encrypted favorites/history/subscription storage.
- Continue watching, recently watched, saved lists and viewing statistics must be isolated per profile.
- Keep the existing maximum profile/security behavior unless explicitly changed.
- Backup/restore must protect credentials and never export secrets in plaintext; provide validation and confirmation before restore.

### Settings
- Appearance: 20 cinematic backgrounds, manual selection, persistent choice, and optional 30/60-second rotation. Rotation pauses during playback and transitions smoothly.
- Language: French, Arabic and English, with correct RTL layout where applicable.
- Profiles: create/switch/manage existing profiles.
- Parental control: PIN and profile-specific locks/kids mode.
- Subscriptions: Xtream Codes, M3U/M3U8 and Stalker Portal where supported; QR/phone pairing; user-added sources editable/deletable; protected official source not editable/deletable by ordinary users.
- Playback: player defaults and supported controls; avoid duplicating in-player controls.
- Network: diagnostics, source checks and bounded retry settings.
- Backup/restore: protected local export/import for settings, favorites and subscriptions.
- System: version, update check and diagnostics. Update prompt must use verified release metadata and a stable APK asset.

### Screensaver
- A separate idle/screen-saver state with cinematic visuals and clock; it is not a Home card or navigation destination.
- Respect playback and device power/idle behavior.

### Games and entertainment
- Remote-first focus and back behavior.
- No online gambling, paid chance mechanics, or nonfunctional demo tiles.
- Persist scores/settings only where a working game exists.

## Existing implementation to reuse (verify before changing)
The repository already contains parts of the following: IPTV source parsing and encrypted subscription storage, profile-specific favorites/history, EPG repository, sports data/reminder components, parental PIN/profile locks, kids mode, VOD resume storage, four-screen playback, reconnect handling, theme selection, phone/QR subscription pairing, and GitHub-release update checking. Audit each implementation before adding anything; extend it instead of duplicating it.

## Delivery sequence

1. Audit and stabilize the current Android foundation, navigation, Home, remote/touch behavior and existing features.
2. Complete Cinema, Series, Live TV, Player and profile-aware Library using real provider data.
3. Implement AI Cinema and optional AI translation only after a safe, configured processing path is available.
4. Add/complete Sport Center, Music, Kids, Documentaries and Games with real data and working interactions.
5. Complete appearance, language, parental control, backup/restore, screensaver and settings.
6. Run source/build checks, review regressions and produce one signed APK release. Validate installation and remote behavior on actual target devices separately.

## Release truthfulness

A feature is complete only after implementation and a successful build; device-specific behavior also needs device testing. A successful CI build does not prove installation, playback, remote navigation or certification on every TV/box/phone. Keep a per-feature status and list any external service, permission, provider metadata or rights dependency.
