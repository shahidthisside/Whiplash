<div align="center">

<img src="docs/assets/logo.svg" alt="Whiplash logo" width="96">

# Whiplash

**A native Android music player for YouTube Music and your own songs.**

Designed and built from scratch by **Shahid Ansari** with Kotlin, Jetpack Compose and Media3.

[![Latest release](https://img.shields.io/github/v/release/shahidthisside/Whiplash?label=release)](https://github.com/shahidthisside/Whiplash/releases/latest)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3ddc84)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff)
[![License: Proprietary](https://img.shields.io/badge/license-proprietary-red)](LICENSE)

[Download](https://github.com/shahidthisside/Whiplash/releases/latest) · [Website](https://shahidthisside.github.io/Whiplash/) · [Changelog](CHANGELOG.md) · [Privacy](https://shahidthisside.github.io/Whiplash/privacy.html)

</div>

> **Proprietary software. All rights reserved.** The source code is published so it can be read. It may not be copied, modified, renamed, re-skinned, rebuilt, redistributed, or used to train or prompt AI models. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

---

## Contents

- [What's new in 1.2.0](#whats-new-in-120)
- [Screenshots](#screenshots)
- [Features](#features)
- [Stream sources](#stream-sources)
- [Settings](#settings)
- [Privacy](#privacy)
- [Architecture](#architecture)
- [Tech stack](#tech-stack)
- [Known limitations](#known-limitations)
- [Disclaimer](#disclaimer)
- [License](#license)

---

## Download

Get the signed APK from the [Releases page](https://github.com/shahidthisside/Whiplash/releases/latest) or the [Whiplash website](https://shahidthisside.github.io/Whiplash/). It needs Android 8.0 or newer, and installs as an update over earlier versions.

Only APKs from these two places are official. They are signed with the author's own key; the certificate fingerprint is listed in [NOTICE](NOTICE).

---

## What's new in 1.2.0

- **Import from Spotify:** paste or share a public Spotify playlist or album link. No Spotify account is needed. Songs without an exact match are listed with close suggestions you can add.
- **Share and reorder playlists:** share a playlist as a YouTube link or a song list, and drag songs to change the order.
- **Open links in Whiplash:** share a YouTube, YouTube Music or Spotify link to Whiplash to play the song, open the album, playlist or artist, or import a Spotify playlist.
- **Better lyrics:** more songs find their lyrics, Search lyrics lets you pick the right ones, and downloaded songs keep their lyrics offline.
- **Covers for songs without art**, and covers that stay on Home after a break.
- **Faster and lighter on data**, with many fixes to songs on your phone, playback, downloads, backup and sync.

The full list is in the [changelog](CHANGELOG.md).

---

## Screenshots

<div align="center">

| Home | Now Playing | Lyrics | Themes |
|:---:|:---:|:---:|:---:|
| <img src="docs/assets/home.jpg" width="200" alt="Home with Speed dial and Quick Picks"> | <img src="docs/assets/player.jpg" width="200" alt="Now Playing: Perfect by Ed Sheeran"> | <img src="docs/assets/lyrics.jpg" width="200" alt="Synced lyrics"> | <img src="docs/assets/appearance.jpg" width="200" alt="Appearance settings"> |

</div>

---

## Features

### Playback
- Background playback through a real `MediaSessionService` and ExoPlayer, with lock screen, notification, headset and Bluetooth controls.
- Play from the notification or a headset always resumes, even after the app was closed or the connection dropped.
- The queue, and where you were in the current song, are kept after the app closes.
- Gapless playback, fade between tracks, playback speed from 0.5x to 2x, and Skip Silence.
- A sleep timer: fixed times, end of song or end of queue.
- Previous restarts the song after its first 3 seconds.
- A home screen widget with the cover, Previous, Play/Pause and Next, and app icon shortcuts for Resume, Shuffle downloads and Search.
- Separate audio quality for Wi-Fi and mobile data, an audio cache for instant replays, and an audio output picker in the player menu.
- Stats for nerds: where the audio comes from, its format and bitrate.

### Built for weak connections
- A lighter stream is picked automatically on a slow link.
- A dropped connection is retried while the song keeps playing.
- The likely next songs are looked up before you tap them.
- Song lookups are kept small, and calls to YouTube Music have a time limit.

### Autoplay and recommendations
- Autoplay starts a YouTube Music radio for the song you play, falling back to NewPipe.
- Songs are ranked on the device by mood, genre, energy, era and language.
- The radio learns from what you finish and skip, which artists go together, and what you play at each time of day.
- Re-uploads, lyric videos and music videos of a song you already have are dropped, and the official audio is preferred.
- Settings › Reset recommendations forgets what the radio learned.

### Home
- A greeting for the time of day (can be turned off) and mood pills (Energize, Relax, Workout, Focus and more) that show that mood's songs and playlists.
- **Jump back in:** your pinned and recent songs in two columns, eight to a page, swiping sideways for more.
- **Quick picks:** built from the radios of songs you finish and YouTube Music's "You might also like", four to a column, with Play all.
  - Both appear instantly on launch from their last saved copy.
  - Quick picks refresh only when the list is a few hours old, on a new day, or when your listening has moved, and never change while you're using them.
- **Your mixes:** a Daily Mix for each of your top artists and a Discover mix, new every day.
- Shelves with a reason: Because you listened to, More from, Forgotten favourites and Your favourites. Pull to refresh.

### Now Playing and lyrics
- Colours from the album art with a drifting backdrop, and an optional full-bleed cover.
- Swipe the cover to skip, and drag down to close.
- Five seek bar styles: Classic, Wavy, Waveform, Minimal and Hairline.
- Full-screen synced lyrics, opened by swiping up on the player.
  - Word-by-word highlighting.
  - Optional blur of the other lines.
  - Per-song timing.
  - The current line above the seek bar, if you want it.
- Share lyrics as a card: pick up to five lines and a colour, and share it as a picture.
- Lyrics come from LRCLIB with lyrics.ovh as a fallback. They're cached for offline use and never made up.
- Search lyrics: edit the song name and artist and pick the right lyrics from LRCLIB, or go back to the automatic ones. Downloaded songs save their lyrics so they work offline.
- The queue has sections (played, now playing, from autoplay), drag to reorder, swipe to remove with undo, and shuffle up next.

### Search and Explore
- Search songs, albums, artists and playlists, with infinite scroll. Suggestions show songs, artists and playlists with covers, and recent searches have a ↖ arrow to edit them.
- Long-press a card on Home or Explore for Play next, Add to queue and Save.
- Album, artist and playlist pages with the cover edge to edge, fading into the page, and Play, Shuffle, Start radio, Download and Share.
- Explore, from YouTube Music's own pages: new albums and singles, numbered Trending songs, YouTube Charts, Top artists, and Moods and Genres tiles that open YouTube Music's playlists. It opens instantly from its last copy.

### Library
- A Library start page with Downloads, Songs, Albums, Artists, History and Shuffle all.
- Your own on-device music (MediaStore), refreshed automatically when files change.
- Offline downloads with embedded tags and cover art, Wi-Fi-only downloads, Download album/playlist, and Save to device.
- Playlists:
  - custom covers (photo crop)
  - pinning
  - grid or list view
  - import from a Spotify, YouTube or YouTube Music link, with no Spotify account needed
  - drag to reorder
  - share as a YouTube link or a song list
- Share a YouTube, YouTube Music or Spotify link to Whiplash to play the song, open the album, playlist or artist, or import a Spotify playlist.
- Favorites, including adding or removing a whole album or playlist.
- Multi-select across song, album and playlist lists.

### Monthly Replay
- A recap of your month: top songs, top artists and listening time, shown as a story.
- A poster you can share, and Play top songs.

### Look and feel
- Eight themes:
  - Dark
  - OLED Black
  - Light
  - Liquid Glass
  - Catppuccin Mocha
  - Nord
  - Rosé Pine Dawn
  - Custom
- Accent colours with a colour picker.
- Generated covers for songs with no art: Vivid, Pastel, Moody or Plain.
- Liquid Glass: see-through glass with adjustable tint and lens strength, and a glass player and tab bar.
- Reduce animations, for less motion.
- First-run onboarding: pick your languages, genres and artists, so Home is personal from the first launch.

### Backup and sync
- Local backup and restore by category: playlists, favorites, history, pinned songs, downloads and settings.
- Optional Google Drive sync of playlists, favorites, history, Speed dial and settings.
  - Your data is kept in a private app folder in your own Drive.
  - Changes made offline sync when you're back online.
  - You can switch sync off, by category or entirely.

---

## Stream sources

Whiplash can get a song's audio in two independent ways:

| Source | How it works |
|---|---|
| **NewPipe** | Extracts the stream with NewPipeExtractor. The default, and the most resilient long term. |
| **YouTube direct** | Asks YouTube directly for the stream, often faster to start. |

In **Settings › Stream source** you can choose:
- **Automatic** (default): NewPipe first, then YouTube direct if a song won't play.
- **NewPipe only**.
- **YouTube direct only**.

The page also shows which source played the last song. If one source breaks after a YouTube change, the other usually keeps playback working.

---

## Settings

Settings are searchable and grouped into sections:

| Section | What's in it |
|---|---|
| **Audio quality** | Streaming quality, separate Wi-Fi and mobile data quality |
| **Stream source** | Automatic, NewPipe or YouTube direct |
| **Playback** | Autoplay, Reset recommendations, gapless, Skip Silence, crossfade, playback speed, system equalizer |
| **Downloads** | Download quality, Wi-Fi-only downloads |
| **Now Playing** | Seek bar style, artwork colours, full-bleed cover, Stats for nerds |
| **Lyrics** | Lyric line in the player, swipe up for lyrics, blur, lyrics source |
| **Appearance** | Theme, accent colour, Liquid Glass tint and lens, Home shelves, Reduce animations |
| **Account & sync** | Google sign-in and Drive sync |
| **Storage** | Cache songs, cached data, downloaded songs, Reset app |
| **Backup & Restore** | Back up and restore by category |

The start page also has Quit Whiplash.

---

## Privacy

- No ads, no analytics, no tracking, and no Whiplash servers.
- Your library stays on your phone. With sync on, it's stored in your own Google Drive.
- Requests for music go straight from your phone to YouTube, and requests for lyrics to LRCLIB or lyrics.ovh.

Details are in the [privacy policy](https://shahidthisside.github.io/Whiplash/privacy.html).

---

## Architecture

```
UI (Compose)  →  ViewModel  →  PlaybackController  →  MediaController  →  MediaSessionService (ExoPlayer)
                                      │
                                      ├── PlaybackManager (stream sources with fallback)
                                      │      ├── NewPipe (NewPipeExtractor)
                                      │      └── YouTube direct
                                      ├── RadioEngine + InnerTube client (autoplay and Quick Picks)
                                      ├── LibraryRepository / LocalLibraryRepository (Room + MediaStore)
                                      ├── SettingsRepository (DataStore)
                                      ├── Lyrics providers (LRCLIB, lyrics.ovh)
                                      └── Backup and Google Drive sync
```

---

## Tech stack

| Layer | Technology |
|---|---|
| Language | Kotlin, coroutines |
| UI | Jetpack Compose, Material 3 |
| Playback | AndroidX Media3 (ExoPlayer, MediaSession) |
| YouTube | NewPipeExtractor, YouTube direct, and a small YouTube Music (InnerTube) client |
| Storage | Room, DataStore |
| Networking | OkHttp |
| Images | Coil |
| Lyrics | LRCLIB, lyrics.ovh |
| Sync | Google Drive (Google Play services sign-in) |
| Performance | Baseline profile |
| Tests | 491 unit tests (JUnit) |

**Minimum SDK:** 26 (Android 8.0) · **Target SDK:** 36

---

## Known limitations

- YouTube access relies on unofficial extraction. YouTube can change its systems at any time, which may need an app update; the second stream source makes this less likely to stop playback.
- Networks with YouTube Restricted Mode (common on school and office Wi-Fi) block some songs.
- Some vendor skins (for example Vivo/iQOO OriginOS) limit which apps appear in their own media pickers. Whiplash uses the standard Android media session, so this is outside the app's control.
- The app is portrait only.

---

## Disclaimer

Whiplash accesses publicly available YouTube and YouTube Music content and is intended for personal use. It is not affiliated with, endorsed by or sponsored by YouTube, Google, Spotify, LRCLIB or lyrics.ovh. Spotify, YouTube and YouTube Music logos are trademarks of their owners and are shown only to say where an imported link comes from. Users are responsible for following YouTube's Terms of Service where they live.

---

## License

**Copyright (c) 2026 Shahid Ansari. All rights reserved.**

Whiplash is proprietary software under the [Whiplash Proprietary License](LICENSE). Every file in this repository that isn't a third-party library is covered by it, and each source file carries the copyright notice.

- **Allowed:** reading the code, and installing the official APK for personal use.
- **Not allowed without written permission:**
  - copying, modifying, renaming, re-skinning, rebuilding, redistributing or selling it
  - presenting it as your own
  - using it to train, prompt or feed AI systems

This applies to earlier versions too: the MIT License that versions before 1.1.0 were once offered under was withdrawn on 4 October 2026 (see section 4 of the [LICENSE](LICENSE)). For permission requests, contact [@shahidthisside](https://github.com/shahidthisside).

## Acknowledgements

Whiplash uses these libraries and services, which remain under their own licenses:

- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor): YouTube and YouTube Music extraction
- [AndroidX Media3](https://github.com/androidx/media): ExoPlayer and MediaSession
- [LRCLIB](https://lrclib.net) and [lyrics.ovh](https://lyrics.ovh): lyrics
- [Coil](https://github.com/coil-kt/coil), [OkHttp](https://github.com/square/okhttp) and [Room](https://developer.android.com/jetpack/androidx/releases/room)
