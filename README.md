# Glassfin

An Android TV app for [Jellyfin](https://jellyfin.org) that looks and feels like Apple's TV app on tvOS 26: glass buttons and menus, a Home banner of what was just added, full-screen title pages, a sidebar, and a player that works like Apple TV's.

Glassfin is a fork of [Wholphin](https://github.com/damontecres/Wholphin) by damontecres. Wholphin's engine does the heavy lifting: talking to your server, playing almost any file directly with ExoPlayer, falling back to MPV, Dolby Vision and HDR. Glassfin gives it a new look and adds the features below. All credit for the parts underneath goes to Wholphin and its contributors.

## What's different from Wholphin

- **tvOS-style screens:** Home with a banner of every recently added film and show, title pages with the artwork full screen, Search, a sidebar that opens with Back, and Settings laid out as on Apple TV.
- **Remote behaves as on Apple TV:**
  - Press the middle button once to pause.
  - Press Left to go back 10 seconds with subtitles on until you're past where you were.
  - On the Home banner, press Down to reach the page dots, then Left and Right to flip through titles.
- **Instant subtitle switching:** every subtitle file is loaded with the film, so changing subtitles doesn't restart playback.
- **Sound:** an optional "Enhance Dialogue" stereo mix made on the TV, for TVs and soundbars that only take stereo. When sound goes out in stereo and a film has its own stereo mix, Glassfin plays that instead of a downmix. FFmpeg decodes audio formats a TV can't, such as DTS and TrueHD.
- **Lighter:** ARM-only build (about 80 MB), with the app's code compiled ahead of time so pages open quickly.

## Install on an Android TV

1. On the TV, install the **Downloader** app (by AFTVnews) from the Play Store.
2. In Downloader, enter:
   `https://github.com/fraserstone97/glassfin/releases/latest/download/Glassfin.apk`
3. Allow Downloader to install apps when asked, then install.
4. Open Glassfin, add your server's address, and sign in. Quick Connect works: approve the code from the Jellyfin web app or another signed-in device.

Glassfin installs alongside Wholphin and the official Jellyfin app; it doesn't replace either.

## Building

See Wholphin's [DEVELOPMENT.md](DEVELOPMENT.md). Two Glassfin notes:

- **MPV and AV1:** the MPV fallback and the AV1 decoder are optional prebuilt libraries from Wholphin's extensions, placed in `app/libs/` as `wholphin-mpv-release.aar` and `lib-decoder-av1-release.aar`. Without them the app still builds, with ExoPlayer only.
- **Signing:** to sign release builds, set the Gradle property `glassfinSigning` (or the environment variable `GLASSFIN_SIGNING`) to a `keystore.properties` file with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

## Licence

GPL-2.0, as Wholphin: see [LICENSE](LICENSE).

- The Jellyfin mark in the icon is the Jellyfin project's, under CC BY-SA 4.0 (see `branding/glassfin-icon`).
- The Inter font is under the SIL Open Font License.

Glassfin is not affiliated with Apple or the Jellyfin project. "Apple TV" and "tvOS" are Apple's trademarks, named here only to describe the style.
