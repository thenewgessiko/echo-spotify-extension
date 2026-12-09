# Spotify Extension for Echo

Maintained by **TheNewGessiko**. Independent versioning starts at **v1.0.0**.
Based on the source revision of TheWinner02's v1.0.4 EAPK (`ead8eb7`).

## Features

- Spotify metadata, browsing and integration with Echo.
- Native promotional cards are recognized without interrupting the Home feed.
- Unknown polymorphic item types are skipped instead of breaking known media items.
- Metadata-only extension; native Spotify audio playback is not enabled. Use a compatible separate provider for playback.
- Automatic localization in 13 languages, bounded read retries and opt-in diagnostics.
- Session-local bounded metadata cache (64 entries, 4 MiB), operation-specific TTLs and a manual clear action; optional Home podcast/audiobook filters.
- Smart Runtime Reset clears transient web-token state and invalidates the metadata cache once per authentication I/O failure episode. Keeps credentials, device identity, the independent client-token state, in-flight reads, diagnostic history and the existing cooldown. No automatic retry or alternative authentication mechanism.
- Temporary web authentication I/O failures use bounded 15/30/60-second cooldowns. No automatic authentication retry, new endpoint, credential export or playback-history synchronization. Native Home recent sections remain unchanged; the dedicated recent-section switch has been removed.
- Identical concurrent album, artist and track metadata cache misses share in-flight reads. No new endpoints or audio playback support.
- Canvas fetching and its setting have been removed to avoid unnecessary requests.
- Advanced metadata validates typed ISRCs, release dates and positive durations, preserves same-recording metadata and artist collaborations, and never merges different track IDs. No additional network calls.
- Clearing the metadata cache emits a localized host message and updates the setting summary without changing authentication or diagnostic history.
- Advanced opt-in diagnostics retain up to 200 recent events, session duration, cache hit rate and sanitized authentication guard failure, cooldown block, runtime reset and recovery counters. The first and last safe failure categories survive event rollover. Copy the full current report or explicitly export a TXT in Downloads/Spotify-Diagnostics on Android 10+. No new network requests or authentication changes.
- Grouped settings and independent Home controls for the local New Music Friday and Release Radar cards, plus exact-label filtering of recognized recommendation sections. Unknown sections remain visible; disabling the Radar card skips its discovery.
- Smart Search prioritizes exact title and artist/title matches locally on the first page, removes identical Spotify URIs within each result list, and preserves server pagination and distinct releases.
- New Music Friday (account-market edition when found, plus Global) and optional account-specific Release Radar in the Music tab; weekly card colors, no category thumbnails, and current playlist metadata. Release Radar opens the real playlist tracks directly in a feed.

- Release Radar uses the original playlist title supplied by Spotify, including localized names.
- Opening playlists no longer sends an edit-metadata request to probe permissions. Owned playlists retain editing; unknown ownership and non-owned playlists are read-only in the detail screen. The existing explicit playlist editing and add-to-playlist actions are unchanged.

## Downloads

Stable releases: [GitHub Releases](https://github.com/thenewgessiko/echo-spotify-extension/releases).
Development builds: [GitHub Actions](https://github.com/thenewgessiko/echo-spotify-extension/actions).

## Development

- `dev`: manually installed snapshot builds and offline regression tests.
- `main`: stable-version build artifacts; releases are published manually after testing.
- The current workflows build debug-signed EAPK artifacts with the original extension ID `spotify`.
- The Android module uses compile/target SDK 36 and the upstream Gradle/Kotlin toolchain. The selected revision no longer declares a private AAR dependency in Gradle.

## Credits

Original Echo Spotify Extension contributors, including [Brahmkshatriya](https://github.com/brahmkshatriya),
[TheWinner02](https://github.com/TheWinner02), [Luftnos](https://github.com/LuftVerbot/),
[PwL](https://github.com/PwLDev) and [Adolar0042](https://github.com/Adolar0042).
Original source history is retained. This project is not affiliated with Spotify.
