# Spotify Extension for Echo

Maintained by **TheNewGessiko**. Independent versioning starts at **v1.0.0**.
Based on the source revision of TheWinner02's v1.0.4 EAPK (`ead8eb7`).

## Features

- Spotify metadata, browsing and integration with Echo.
- Native promotional cards are recognized without interrupting the Home feed.
- Unknown polymorphic item types are skipped instead of breaking known media items.
- Original authentication and playback code retained unchanged from the selected base.

## Downloads

Stable releases: [GitHub Releases](https://github.com/thenewgessiko/echo-spotify-extension/releases).
Development builds: [GitHub Actions](https://github.com/thenewgessiko/echo-spotify-extension/actions).

## Development

- `dev`: snapshot builds and targeted offline parser regression tests.
- `main`: stable-version build artifacts; releases are published manually after testing.
- The current workflows build debug-signed EAPK artifacts with the original extension ID `spotify`.
- The Android module uses SDK 37 and the upstream Gradle/Kotlin toolchain. The selected revision no longer declares a private AAR dependency in Gradle.

## Credits

Original Echo Spotify Extension contributors, including [Brahmkshatriya](https://github.com/brahmkshatriya),
[TheWinner02](https://github.com/TheWinner02), [Luftnos](https://github.com/LuftVerbot/),
[PwL](https://github.com/PwLDev) and [Adolar0042](https://github.com/Adolar0042).
Original source history is retained. This project is not affiliated with Spotify.
