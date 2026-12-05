# Changelog

All notable changes to Whiplash are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [1.3.0] - 2026-12-05

### Highlights
- **A new Home:** a greeting, mood pills, Jump back in, Quick picks in columns, daily mixes, and shelves that say why they're there.
- **Explore from YouTube Music's own pages:** Trending, new releases, charts, top artists, moods and genres.
- **Cover pages edge to edge** for albums, artists, playlists and your Library.
- **A home screen widget, app shortcuts, and lyrics you can share as a card.**
- **Richer search:** suggestions with covers, recent searches you can edit, and long-press menus on Home and Explore.
- **Many fixes** to playback, backup, sync, downloads, imports and search, found in a full audit.

### Added
- **Share lyrics as a card**, like Spotify: long-press a lyric line, or use ⋯ › Share lyrics. Pick up to five lines and a colour from the song's cover, and share the picture with the cover, title and artist.
- **Search suggestions show songs, artists and playlists with their covers** under the typed suggestions. Tap a song to play it, or long-press it for its menu.
- A **↖ arrow on each recent search** puts it back in the search box to edit.
- **Long-press menus on Home and Explore:** song cards and Trending rows open the song menu (Play next, Add to queue, Add to playlist and more); album and playlist cards open Play, Shuffle, Play next, Add to queue, Favorites, Save to Playlists, Download and Share.
- **A home screen widget** with the song's cover across the whole widget, its name and artist, and Previous, Play/Pause and Next.
- **App shortcuts** on the app icon: Resume, Shuffle downloads and Search.

### Changed
- **A new Home, laid out like the big streaming apps.**
  - A greeting for the time of day, and mood pills (Energize, Relax, Workout, Focus, Party, Romance, Sad, Commute). Tapping one shows that mood's songs and playlists, in your first picked language; tapping it again goes back.
  - **Jump back in** replaces the Speed dial grid: recent and pinned songs in two columns, eight to a page, swiping sideways for more. Pinned songs carry a pin, the playing song is marked, and a song played again slides to the front. See all opens your listening history.
  - **Quick picks** are a sideways list of four songs per column, up to 20, and never repeat a song from Jump back in. Each row has a ⋮ menu and a downloaded mark.
  - **Your mixes:** a Daily Mix around each of your top three artists and a Discover mix of artists you haven't played. They are built once a day and kept, so they show at once.
  - **Shelves with a reason:** "Because you listened to X" (other artists like them), "More from X" (only albums by exactly that artist), Forgotten favourites, Your favourites, and playlists from your music taste. Each artist gets one shelf, songs aren't repeated across shelves, and song shelves have Play all.
  - Section titles have a See all or Play all button and a ⋮ menu (History and Clear Speed dial moved there). Long titles wrap instead of running under the buttons.
  - Home ends with "Explore more music" instead of loading forever.
- The Speed dial and Quick Picks page and grid settings were removed, since Home no longer uses pages.
- **Explore in Search now comes from YouTube Music's own Explore, Charts and Moods & genres pages** instead of keyword searches.
  - In order: **Trending** (the top songs, numbered in columns of four, with Play all), four **Moods & moments** tiles, **New releases**, **Charts**, **Top artists**, then **Genres**.
  - **New releases** are real albums, singles and EPs, labelled like "Single · Artist".
  - **Charts:** the YouTube Charts playlists for your country, and **Top artists**.
  - **Moods & moments** (four tiles at first) and **Genres** (eight) as separate groups, each with Show all. Moods Home already has as pills come last. Each opens YouTube Music's own page of playlist rows.
  - The Refresh button is gone: pull down to refresh.
  - Explore opens at once from its last saved copy and reloads when it's a few hours old. If YouTube Music's pages can't be read, it falls back to searches and the built-in genres.
- Library's Downloads, Songs, Albums and Artists cards have brighter colours.
- Home's mood pills match the Play all button, with each mood's icon in its own colour. In the Liquid Glass theme they're glass, like the tab bar.
- **Album, artist and playlist pages open with the cover edge to edge**, from the top of the screen and fading into the page, like YouTube Music and Spotify. The title sits on the faded part. Back and Share stay readable in white over the cover; once it scrolls away the bar turns solid with the name. The fade uses each theme's own background colour.
- **Recent searches appear when you tap the search box**, as in YouTube Music, with Clear all and a remove button on each one. Back closes them. The Explore title and the History button above Explore are gone.
- Library's album and artist pages, All songs, Downloads and Liked songs open with the same edge-to-edge cover. All songs, Downloads and Liked songs use the first song's cover; the picture button at the top right lets you pick another song's cover or a photo from the gallery.
- **Settings › Greeting card** turns the greeting at the top of Home on or off (on by default). The mood pills stay either way.
- Section and page titles no longer have a small line above them ("Based on your listening", "Albums and singles", "COLLECTION", "ALBUM", "MOOD & GENRE", "REPLAY" and the like); the titles say enough. TalkBack still reads the kind of page.

### Fixed
- Tapping the media notification or the lock screen player now opens Whiplash.
- Next (in the app, the notification, a headset or the widget) moves to the next song with Repeat One on; Repeat One only replays a song that ends by itself. The End of queue sleep timer now works with Repeat One too.
- The Resume and Shuffle downloads shortcuts work when the app wasn't running (Resume used to open without playing, and Shuffle downloads could say there were no downloads).
- Swiping Whiplash away from Recents while a song was loading no longer stops it.
- A song whose connection dropped partway no longer ends early and skips to the next one; the rest is fetched again.
- Clear cache while a song plays no longer breaks that song.
- Restoring a full backup while signed in to sync no longer deletes songs, playlists and favorites from Drive and your other phones. An empty library after a reset is merged with Drive instead of wiping it.
- Restoring History keeps the higher Monthly Replay counts instead of lowering ones counted since the backup.
- Lyrics: skipping songs quickly no longer pauses LRCLIB as if it were down; Hindi, Korean, Arabic and other non-Latin titles find their lyrics; plain lyrics found while LRCLIB was unreachable are looked up again later instead of kept for 30 days.
- Search: infinite scroll keeps working after a failed first page, and starting a new search can't show errors from the old one. Searching your songs for "%" or "_" finds those characters instead of every song.
- Importing a playlist works with a whole shared message, not only a bare link. Spotify playlists cut at 100 songs say the import is partial.
- Shared YouTube links with a stray "%" open, and "watch?list=" links open the playlist.
- A mood on Home that returned the same playlist twice could crash.
- The widget keeps wide covers in shape, stays within the home screen's picture limit, and never shows an older song after a newer one.
- A dropped connection while downloading a cover no longer leaves a broken picture. Tapping Download right after launch no longer briefly freezes the app.
- A playlist's gallery cover that a backup couldn't carry falls back to its song covers after restore.
- Backups now carry the covers picked from the gallery for playlists and for All songs, Downloads and Liked songs, the lyrics picked in Search lyrics, and that onboarding was done. Songs from your phone are matched by name on restore, so favorites, history and playlists find them on a new phone instead of pointing at the wrong song.
- A damaged sync file on Drive no longer makes every sync fail: it's rebuilt from this phone's last sync.
- If Android won't let playback restart from the background, a "Tap to keep listening" notification appears.
- Start radio on an artist page (and on a song) builds a radio even with Autoplay off.
- When a source refuses a song (unavailable, sign-in), the other source is tried before giving up. When every source is cooling down after errors, they're tried anyway instead of a tap doing nothing. Searching or opening pages offline no longer counts against NewPipe for playback.
- Add to queue and Play next with nothing playing start the song instead of hiding it in an empty queue. Play next on several songs with shuffle on plays them in the order shown.
- Search: editing the text while the first search loads goes back to suggestions; a failed song search no longer hides albums, playlists and artists that loaded; a successful retry clears the old error; more results from an old search can't land in a new one.
- Album and playlist menus: Save to Playlists no longer sticks on "Saving…" when the songs can't load, Download offers a retry, and saving several already-saved albums at once doesn't make copies.
- Sign in with Google no longer sticks on "Signing in…" after leaving the screen, and Reset app recovers if Android refuses.
- The lyrics button with nothing playing no longer opens lyrics later by itself. Sharing a repeated chorus line picks the line you pressed.
- Onboarding: Skip, when reopened from Settings, keeps your saved picks; artist photos that can't load show the initial; an offline artist search says so instead of "No artists found".
- Download playlist on a playlist with nothing to download shows OK instead of a Download button that does nothing.
- Songs on your phone that can't be read aren't reopened on every library scan.
- With button navigation (or gesture navigation), an empty band sat between the tab bar and the system buttons: the navigation bar's height was added twice.
- "Albums by Chino" mixed Chino Pacas with Chino & Nacho: artists credited with "&" are kept whole and album shelves match the artist exactly.
- Replay's Play top songs starts at the song you tapped.
- A filter left on in a playlist that later shrank to one song no longer hides every song.
- A failed download no longer holds a download slot while it waits to clear its error.
- Reset recommendations during autoplay is no longer undone by the radio saving what it had learned.
- A failed read of play history no longer wipes what the radio learned.
- Quick picks refreshes no longer overlap and replace each other.
- The back and share buttons on album, playlist and Liked songs pages stay readable on bright covers: a darker shade at the top, and a soft dark circle behind each button while the cover shows.
- A playlist page shows a rename straight away, and closes if the playlist is deleted while open.
- An import that fails while saving no longer leaves an empty playlist behind.
- Startup now warms the same Quick picks searches Home runs, onboarding picks included.
- The ↖ arrow on a recent search or suggestion puts the cursor at the end of the text, not the start.

## [1.2.0] - 2026-12-04

### Highlights
- **Import from Spotify:** paste or share a public Spotify playlist or album link. No Spotify account is needed, and songs without an exact match get a list of close suggestions.
- **Share, reorder and open links:** share a playlist as a YouTube link or a song list, drag songs to reorder a playlist, and open YouTube, YouTube Music and Spotify links in Whiplash.
- **Better lyrics:** more songs find their lyrics, Search lyrics fixes wrong or missing ones, and downloaded songs keep their lyrics offline.
- **Covers for songs without art**, and covers that stay on Home after a break.
- **Faster and lighter on data**, with many fixes to songs on your phone, playback, downloads, backup and sync.

### Added
- **Import from Spotify.** Paste a link to a public Spotify playlist or album, or a `spotify.link` share link, in Playlists › Import. No Spotify account is needed. Each song is found on YouTube Music by its name and artists and saved as a normal playlist in Spotify's order.
  - Playlists longer than 100 songs come over in full.
  - Live, remix, acoustic, slowed and other versions are only matched to the same version, and a song by a different artist with the same name is never used.
  - A song that is only on YouTube Music as the artist's official video is still found.
  - Progress shows while songs are matched, and the import can be cancelled.
  - Afterwards, a summary lists the songs with no exact match. Each one shows up to three of the closest songs on YouTube Music, marked as a different version or a different artist, which you can add with one tap, or all at once. The list can also be copied.
  - Closing the summary keeps it. A banner on Playlists and on the playlist's page opens it again until you dismiss it.
- A new import sheet with the Spotify, YouTube Music and YouTube logos. It recognises the pasted link, fills in a link already on the clipboard, and says straight away whether the link can be imported.
  - A link that was already imported isn't filled in from the clipboard again. Pasting it says which playlist it became, and Import again makes a copy.
- **Share a playlist** from its page or its long-press menu:
  - a YouTube link that plays the songs for anyone, no app needed (the first 50 songs);
  - the song list, with a YouTube Music link for each song;
  - the original Spotify or YouTube link, for imported playlists.
- **Covers for songs without art.** A song on your phone with no cover gets a generated one: a soft colour gradient with a music note, the same for that song in lists, the player, its colours, and on the lock screen. It's drawn as the screen draws, with no waiting. A streamed song whose thumbnail can't load offline gets one too.
  - Settings › Appearance › Covers for songs without art: Vivid, Pastel, Moody or Plain, Shuffle colours for a new set, and Reset.
- **Search lyrics.** From the lyrics ⋯ menu, or when lyrics couldn't be found, edit the song name and artist and pick the right lyrics from LRCLIB. Synced results are listed first. The pick is kept for that song.
- **Try again** on "Couldn't load lyrics" and "Lyrics unavailable".
- **Use automatic lyrics** in the lyrics ⋯ menu, after picking lyrics in Search lyrics, goes back to the lyrics found automatically. Picked lyrics are kept apart from the cache, so Clear cache and the cache size limit no longer remove them.
- **Reorder a playlist.** On a playlist's page, the reorder button opens its songs with drag handles, like the queue. Each move is saved straight away and syncs like any other playlist change.
- **Open and share links in Whiplash.** Share a link from another app to Whiplash, or open one with it:
  - a YouTube or YouTube Music song plays (a song shared from inside a playlist plays that song);
  - a YouTube or YouTube Music playlist or album opens its page;
  - a YouTube channel opens the artist page;
  - a Spotify playlist or album opens Import with the link filled in.
  - Other links say what Whiplash can open. On Android 12 and newer, links tapped in a browser open in Whiplash only after you allow it in Android's Settings › Apps › Whiplash › Open by default.
- Lyrics are saved when a song finishes downloading, so they show offline. With Wi-Fi-only downloads on, this is skipped on mobile data.

### Changed
- Faster and lighter on data:
  - At startup, Quick Picks searches are run early only when Home is going to rebuild Quick Picks and the phone is on Wi-Fi. A saved list that's still fresh needs no searches, and on mobile data Home's own searches aren't doubled.
  - Search shows results from the last 24 hours straight away (before, 10 minutes) while it looks for new ones, including when you're offline.
  - The Playlists page reads each playlist's song count and four covers instead of loading every song in every playlist.
  - Importing or saving a playlist, and adding many songs at once, saves them in one step instead of one song at a time.
  - Rescanning the songs on your phone writes only what changed, and doesn't read the length of an unchanged file again.

### Fixed
- Songs on your phone:
  - Ogg, Opus and other files played with no length (0:00) and couldn't be seeked. They're now read directly from the phone instead of through the streaming path.
  - Every song in the same folder showed the first song's cover. Each song now shows its own.
  - In Favorites, History, playlists and Speed dial they always showed a blank tile.
  - Songs MediaStore lists with no duration now get one from the file.
  - "<unknown>" artists show as "Unknown artist".
  - Playing them no longer fills the audio cache meant for streamed songs.
  - If the phone's music list couldn't be read, the library was emptied. It now keeps the songs it had.
  - After you allow access to music in Android settings, the library refreshes when you come back.
  - A cover that failed to load once no longer stays blank until the app restarts.
  - Two albums with the same name showed the same cover in Albums. Each album now shows its own.
- Playback:
  - With crossfade on, seeking back or pausing during the fade at the end of a song left the rest of it quiet. The fade now follows the song's position, so the volume comes back as soon as you seek out of it.
  - The sleep timer now counts only while music plays. A pause no longer uses it up.
  - Streaming with the screen off keeps Wi-Fi awake, so a weak connection doesn't stutter. Released when paused.
  - Autoplay adds songs when two are left instead of one, and tries again after 5 and 15 seconds if the lookup fails, so the music doesn't stop on a weak connection.
  - The app could crash when it couldn't connect to the player after being closed in the background. It now tries again.
  - With no internet, tapping a song took about 75 seconds to show an error. It now takes about 15.
  - Autoplay stopped for good after one network error. It now tries again, and after three failures uses another source.
  - Getting a fresh stream link could hang. It now gives up after 30 seconds.
  - If the sleep timer's fade was interrupted, the volume stayed low.
  - Seeking in a song played from the audio cache could fail.
  - A broken YouTube link no longer makes the app switch stream source for every song.
- Queue:
  - A dragged song sometimes landed one place away from where it was dropped.
  - A menu opened on a queued song could move to the playing song when the song changed.
  - The playing song could be removed or moved from the queue.
- Lyrics:
  - Lyrics drifted out of time after the app was in the background.
  - When LRCLIB was busy, a song was saved as having no lyrics. It now tries again later.
  - Word-by-word highlighting ended words too early on some lines.
- The seek bar could stay stuck after the song changed while dragging.
- Google Drive sync:
  - A sync could reset your onboarding languages, genres and artists.
  - Changes made just after a sync were sometimes not uploaded.
  - Two phones signing in at the same time could each keep their own sync file. The newer file is now removed.
  - Playlist edits made on two phones are merged field by field, and the phone that reordered a playlist sets its order.
  - Replay counts and the dates songs were liked or pinned are merged correctly.
  - Sync no longer pauses when switching between Wi-Fi and mobile data.
- Backup and restore:
  - A full restore now checks the backup before using it, so a damaged or newer backup can't break your library.
  - Restoring the same backup twice no longer duplicates playlists and history.
  - Downloaded songs are left out of Android's cloud backup.
  - A copy of the database is kept before each database upgrade.
- Downloads:
  - Cancelling and restarting a download quickly could break it, or mark a cancelled song as downloaded.
  - Tags in downloaded files now follow the MP4 format exactly, so other players read them.
  - Removing a download also removed the song from Favorites and playlists. It now stays, and plays by streaming.
  - A song liked both as a download and streamed showed twice in Favorites. It now shows once, and its heart is filled either way.
- Import:
  - Long Spotify playlists could stop part way.
  - Matching no longer runs on the main thread, so the app doesn't stutter during an import.
  - Leaving the screen during an import could leave an empty playlist.
  - Leaving search or an import now stops its network requests straight away.
  - The list of songs to review after an import could lose entries when the app started.
- Clearing history now says it also clears Monthly Replay and what autoplay has learned.
- Reset recommendations could bring back some of what it had forgotten.
- Opening the app after a few hours showed empty Speed dial tiles until the covers downloaded again. Covers already seen now show straight away, even offline. They're kept in a 200 MB cache, and the oldest go first when it's full.
- YouTube Music search recovers by itself after a failed version lookup.
- Removing the last song from the queue while it was still loading started it anyway.
- After a relaunch, playing the restored song again from another list started at its saved position instead of the beginning.
- Quit could lose the last few seconds of the saved position and a queue change made just before.
- Songs waiting in an album or playlist download started on mobile data when Wi-Fi-only downloads was on and the phone had left Wi-Fi.
- A bulk download that included a song already downloaded deleted it and downloaded it again.
- Backup, restore and Drive sync now keep the custom accent colour, the stream source and the generated-cover style. Restoring used to reset the accent colour.
- Saving many songs to a playlist at once (imports, Save to Playlists) cleared details already saved for those songs, such as the explicit mark.
- Spotify import: songs whose search failed because the connection dropped are searched again instead of being listed as not on YouTube Music. When most searches fail, the import says so instead of saving a mostly empty playlist. A Cancel tapped while the playlist was being saved no longer loses its review.
- Deleting a playlist from an album menu or through sync now also forgets its import review and source link.
- Shared links: reopening Whiplash from Recents no longer plays the shared song again; text shared by some apps is now read; a malformed link can't crash the app; a link opened during onboarding waits until it closes.
- Lyrics lookups now have a 15-second limit and stop as soon as the song changes.
- Reorder songs works with TalkBack (Move up and Move down), and goes back to the saved order if a move couldn't be saved.
- Copying a very long playlist song list no longer crashes; it says to use Share instead.
- Deleting a playlist made with Save to Playlists left the album or playlist marked as saved. Its menu could still offer Remove from Playlists.
- Lyrics:
  - Songs whose YouTube title has extra text, such as "(feat. …)", "(Remix)" or "(Official Video)", or that credit several artists, often found no lyrics. The cleaned title and main artist are now tried, then an LRCLIB search whose results are checked against the song.
  - A downloaded song uses the lyrics already saved for it when it was streamed.

## [1.1.0] - 2026-10-04

The biggest update so far. Whiplash is now proprietary software (see License below).

### Highlights
- **Redesigned app:** new Now Playing screen with artwork colours, a modern navigation bar and mini player, and new Home, Search, Library, Favorites, Playlists and Settings pages.
- **Eight themes:** Dark, OLED Black, Light, Liquid Glass, Catppuccin Mocha, Nord, Rosé Pine Dawn and Custom, with accent colours and a colour picker.
- **Smarter autoplay:** YouTube Music radio for the song you play, ranked on the device by mood, genre, energy, era and language, learning from what you finish and skip.
- **Quick Picks** built from the radios of songs you finish; they show instantly and refresh only when needed.
- **Full-screen synced lyrics** with word-by-word highlighting, opened by swiping up on the player.
- **Monthly Replay**, **optional Google Drive sync**, **first-run onboarding**, and a **second stream source**.
- **A much more reliable playback engine**, built for slow and dropped connections.

### Added
- Now Playing: colours from the album art with a drifting backdrop, optional full-bleed cover, swipe the artwork to skip, drag down to close, Hairline seek bar style, audio output row, Stats for nerds.
- Lyrics: word-level timing, full-screen view, optional blur of other lines, per-song timing offset, the current line above the seek bar, lyrics.ovh as a fallback to LRCLIB, and a lyrics cache for offline use.
- Home: Speed dial in pages with grid or list view and page settings; Quick Picks grid with Play all; optional album and playlist shelves.
- Explore in Search: new releases, charts, and mood and genre pages; modern album, artist and playlist pages.
- Library start page with Downloads, Songs, Albums, Artists, History and Shuffle all; History as its own page.
- Playlists: custom covers with photo crop, pinning, grid or list view.
- Favorites: add or remove a whole album or playlist.
- Multi-select across song, album and playlist lists.
- Queue sheet with sections (played, now playing, from autoplay), drag to reorder, swipe to remove with undo, and shuffle up next.
- Monthly Replay: top songs, artists and listening time as a story, with a shareable poster.
- Themes, including Liquid Glass with adjustable tint and lens strength, a glass player and glass tab bar.
- First-run onboarding: pick languages, genres and artists so Home is personal from the start.
- Optional Google Drive sync of playlists, favorites, history, Speed dial and settings, with an account profile, per-category sync, and Privacy and Terms pages.
- Searchable Settings organised into sections, with a search button on each section page.
- Autoplay that learns: which artists go together, what energy you play at each time of day, skip and completion rates; Settings › Reset recommendations.
- Duplicate-upload detection: re-uploads, lyric videos and music videos of the same song are dropped, and the official audio is preferred.
- Second stream source: YouTube direct as an automatic fallback to NewPipe, chosen in Settings › Stream source.
- Save downloads to device, Download album/playlist, Reset app and Quit Whiplash.
- Fade between tracks, finer playback speed control, and Previous restarts the song after 3 seconds.

### Changed
- The queue, and where you were in the song, are kept after the app closes.
- Speed dial and Quick Picks appear instantly on launch from their last saved copy.
- Quick Picks refresh only when the list is a few hours old, on a new day, or when your listening has moved, and never change while you're using them.
- Song lookups are lighter, the likely next songs are looked up in advance, and a lighter stream is picked on a slow connection.
- Startup work moved off the main thread, plus a baseline profile, for a faster first screen.
- The app is portrait only.

### Fixed
- Play from the notification, lock screen or a headset always resumes, even after the app was closed or a connection dropped.
- A dropped connection is retried while the song keeps playing, instead of the song stopping.
- A song that failed to load could end up paused after it finally loaded.
- Removing the playing song while paused no longer starts the next one, and a skip during a fade no longer leaves the next song quiet.
- Synced lyrics keep pace at playback speeds other than 1x.
- An open playlist or Search page is kept when Android closes the app in the background.
- One "Don't allow" no longer stops the music-access prompt from appearing again.
- A failed lyrics lookup shows a plain message instead of a network error.
- Shuffle order, ranged downloads, queue removal, list keys, SQLite limits and settings corruption issues found in an audit.

### License
- **Whiplash is now proprietary software under the [Whiplash Proprietary License](LICENSE).** All rights reserved: the code may be read, but not copied, modified, rebuilt, renamed, redistributed or used for AI training. This covers earlier versions too: the MIT License they were once offered under was withdrawn on 4 October 2026.

### Also in this release
The changes below were made on `main` after 0.4.0 and ship for the first time in 1.1.0.

#### Added
- Pull Home down to refresh it. Both Speed dial and Quick Picks are refreshed together, and the spinner is held until the work genuinely finishes rather than released on a timer. The refresh button in the Quick Picks header is unchanged and still refreshes only Quick Picks, since that's the section it sits in — so a pull spins both the pull indicator and that button, while tapping the button spins only itself.
- The Queue sheet now opens scrolled to the track that's playing instead of back at the top. Once autoplay has extended a queue to a few hundred entries, the current song was far below the fold and had to be hunted for, even though the sheet already highlighted it.
- A one-tap Play all in the Quick Picks header, next to Refresh. Quick Picks rows could only be played one at a time — the shortcut Favorites and Playlists already had.
- Back from any tab other than Home now returns to Home rather than closing the app, which is the standard behaviour for a bottom-navigation app. Favorites also gains a matching back button, present whether or not you have any favorites yet.
- Separate audio quality ceilings for Wi-Fi and mobile data, so streaming can stay at the highest quality on Wi-Fi without spending mobile data at the same rate. Both fall back to the existing single Audio Quality value, so nothing changes until you set them.
- A Skip Silence toggle that removes silent stretches from playback, applied to the running player rather than only from the next track onward.
- Downloaded files now carry embedded title, artist, album and cover art in the file itself, so a downloaded track shows up correctly in other music players and file managers rather than as an untitled audio file.

#### Changed
- **Settings has been rebuilt to look like the rest of the app.** It was the only screen using grouping cards and divider lines, and had more borders than any other screen — Home draws none at all. The cards and all eleven dividers are gone, every setting now carries a leading icon in the same position other list rows put artwork, and sections are separated by clear space instead of boxes. The backup category chips now use the same chip component as the Search and Library tabs, rather than a private copy that made a multi-select filter look identical to a primary button.
- The Search and Library tab chips (Songs / Albums / Artists / Downloads) no longer fill and outline every chip. Only the selected one is filled, so there's an obvious answer to which tab you're on, and their tap targets went from roughly 28dp to a full 48dp.

#### Fixed
- The app title was indented 8dp further than the content beneath it on every screen, so "Whiplash" didn't line up with "Quick Picks", nor "Settings" with "Playback".
- The Wavy option in Progress Bar Style previewed as a flat line identical to Minimal. It was sampled at half-wavelength steps, which lands on a zero crossing every time, so the preview only ever showed the wave where it has no height. It now matches what the full player actually draws.
- Opening a playlist no longer animates. The list-to-detail transition was visibly jumping: opening a large imported playlist costs one long frame for its first composition, and because animations run on a clock rather than per frame, that lost frame skipped the animation up to 70% of the way through in a single step. Every animated property showed it — a slide jumped sideways, a fade flashed the background through. An instant swap has nothing to interpolate.
- Long playlist and artist names no longer wrap down the screen and shove the action buttons around; they clip with an ellipsis like every other title in the app.
- The Shuffle / Play all / Download icons in playlist and Favorites headers were 32dp apart instead of the standard 24dp, an accidental side effect of raising icon buttons to 48dp for accessibility.
- Scrolling a large playlist is smoother: the batch download button recomputed four derived lists on every recomposition, about 1,500 element visits per frame on a 250-track playlist.
- **The lockscreen's elapsed/remaining time and progress bar now update reliably** while the screen is off, instead of intermittently sitting blank and frozen until a pause/play or skip. The track duration was never published to the media session at all, so whenever playback began before the player had finished parsing the audio container, the lockscreen was handed a duration of -1 and had no scale to draw. Whether that happened varied with network speed and cached state, which is why it came and went and looked like a device-specific quirk. The duration is already known before playback starts and is now sent up front.
- **The lockscreen, notification and Bluetooth controls now switch to the new track the moment you skip**, instead of keeping the previous track's title and artwork for the three to four seconds it took to resolve the next stream — and reporting PAUSED while they did, so a skip looked like you had merely paused the current song.
- **A song YouTube has taken down no longer leaves a permanently dead Speed dial tile.** A play was recorded the instant a song was tapped, before anything knew whether it could actually play, so an unavailable track earned a tile it could never honour — and a song with two uploads on YouTube showed two tiles, one of which never worked.

- **Audio caching never saved anything at all.** The cache directory stayed empty no matter how much was played, so every replay of a song re-downloaded it in full and playback in airplane mode was impossible. Audio is now fetched in explicit byte ranges, which both fixes the caching and stops YouTube pacing the download to real-time playback speed — the reason a stalled buffer never recovered.
- **Music could stop dead in the middle of a session with no error, no retry and no skip.** Nothing in the app listened for player-level failures, so when a stream URL expired mid-playback ExoPlayer reported the failure into a void and simply went idle. A track now gets one automatic retry from where it stopped, which makes an expired URL recover on its own; anything else shows a real message instead of silence.
- **A partly-downloaded song could be saved with a completed checkmark.** The download was marked finished as soon as the data stopped arriving, which is indistinguishable from a connection dropping halfway. The file size is now checked against what the server said to expect, so a cut-off transfer retries instead of leaving an unplayable track behind a checkmark.
- **Downloading a whole album opened one connection per track simultaneously** — 50 tracks meant 50 parallel downloads, each holding a full copy of its file in memory to write metadata. Now capped at three at a time, with the rest queued and still cancellable.
- **The wrong song's lyrics could be displayed**, scrolling in sync with nothing to indicate they were wrong. Lyrics were taken from the first fuzzy search result without checking it was even the same song. A candidate now has to match on title, on artist, and on duration within five seconds, or lyrics are honestly reported as unavailable.
- **The first song played after a fresh install now appears in History and Speed dial immediately**, instead of staying invisible until a second song was played or the app was restarted.
- **The 200-entry History limit was only ever a display limit.** Nothing deleted old rows, so the table grew on every single play forever, getting slower the longer the app was used.
- **A failed search category looked identical to having no results.** If Albums, Playlists or Artists failed to load, the tab simply showed nothing, with no indication anything had gone wrong and no way to retry. Each tab now reports its own error and offers a retry, and "No results" is only shown when every category genuinely came back empty.
- **A restore that reported failure could still have overwritten half your library.** Restoring is now all-or-nothing, so a failure leaves everything exactly as it was. Backups from a newer version of the app are refused outright instead of being partly imported, and Skip Silence and the per-network quality settings are now included, having previously been lost silently on reinstall.
- **Restoring a backup could fill the Downloads tab with unplayable songs** — download records were recreated even though the audio files themselves aren't part of a backup. Downloads whose file isn't present are now skipped, and download records whose file has since been deleted are cleaned up on startup.
- **Duplicate results in a single search response could crash the results list.** YouTube legitimately returns the same video or playlist twice, and the first page of every search went on screen unchecked.
- **Tapping the GitHub link in Settings could kill the app** on a device or work profile with no browser installed. It now shows a message instead.
- Cancelling an in-flight download could delete a *different* download's file if the app happened to be starting up at the time.
- The on-device music library could be left inconsistent — songs removed while their albums still counted them — if a rescan was interrupted partway. It now applies as a single all-or-nothing update, and a permission revoked mid-scan reports a scan error instead of crashing.
- Turning off Audio Cache while a song was queued to play could leave that song unable to start.
- The search cache and the in-memory lyrics cache both grew without limit for the lifetime of the app, as did the queue when Autoplay was left running for hours.
- Icon buttons across the mini-player, queue and every song row were smaller than the 48dp minimum the app documents. The icons look the same; only the tappable area grew.
- Deleting a playlist now asks for confirmation first, matching every other irreversible action in the app.
- Adding a song to a playlist it's already in now says so, instead of claiming it was added.
- Tapping the Home, Search or Playlists tab while already on it now backs out of an open History, search detail or playlist, matching the back gesture.
- Shuffle and Repeat now confirm their new state, rather than only changing an icon tint — easy to miss on Repeat, where three states share one icon.

## [0.4.0] - 2026-09-03

### Added
- **Offline downloads** (Library > Downloads): download any YouTube track's audio for offline playback, with a dedicated Downloads tab (Play all / Shuffle / Clear all), an animated per-row progress/checkmark/failed badge everywhere a track appears (Search, Home, Library, full player), a one-tap Download action in every song-actions sheet and the full player's overflow menu, and bulk "Download album"/"Download playlist" entry points with a real batch progress state (Download → Downloading → Downloaded) on Album/Artist/Playlist detail pages. A separate Download Quality setting controls download bitrate independently from streaming Audio Quality.
- Playback Speed and "Add to playlist" are now directly reachable from the full player's overflow menu, not just Settings/other song-actions sheets.
- "Copy to other playlist" alongside the existing "Move to other playlist" and "Remove from playlist" — a playlist's own song-actions sheet now offers all three when viewing a song already inside that playlist, in place of the generic "Add to playlist". "Move" removes the song from the playlist you're viewing after adding it elsewhere; "Copy" adds it elsewhere without removing it from the one you're viewing.
- The Downloads tab is now first in Library and shown by default on entry — it's the only tab that never needs local-media permission, so it's usable immediately either way.
- A Share icon on search-result album/playlist detail pages that shares the real, resolvable YouTube playlist/album link — deliberately not added to manually-built/home Playlists, which have no single external link to share.
- Advanced Backup: Settings' "Local backup" now lets you choose exactly which categories to back up (Playlists, Favorites, History, Pinned, Downloads, Settings) via a chip picker, instead of only ever backing up everything. All categories are selected by default, so a single tap still backs up everything exactly as before. Restoring a selective backup merges it in immediately with no app restart; restoring an older full backup still works exactly as before.
- Smooth, directional transitions across the whole app: bottom-nav tab switches crossfade, drilling into a detail screen (Search → Album/Artist, Home → History, Playlists → playlist detail) slides in the correct direction depending on whether you're going deeper or back, and Album/Artist detail's loading state now crossfades into the loaded content instead of snapping.
- Redesigned app launcher icon (a single bold "W" mark, replacing the previous two-letter monogram).

### Fixed
- **Release builds are now properly signed with a real, dedicated release key.** Previously the release build type had no signing configuration at all, so the actual public APK on earlier GitHub releases had been built and shipped as an unsigned/debug build instead — signed with the shared, publicly-known Android debug key rather than a real one, and without release-build packing. From this release onward, `assembleRelease` produces a properly signed, genuine release build.
- A real crash: adding the same song to a playlist twice created duplicate rows, which crashed the track list the moment that playlist was opened. Duplicate inserts are now blocked, and an already-affected playlist is safe to view without needing a migration.
- Opening a playlist right after creating or importing a different one could show the wrong playlist's tracks under the wrong name, requiring a force-stop to fix.
- An already-downloaded song only showed a way to remove its download when viewed from the Downloads tab itself — every other screen (Search, Home, Favorites, Playlists) showed a dead-end "Downloaded" row with no removal option.
- Canceling an in-flight download could get stuck showing progress indefinitely instead of actually stopping; a download interrupted by the app being killed could also leave an orphaned partial file with no record of it, both now cleaned up correctly.
- The same song played from two different surfaces (e.g. streamed from Search vs. played from a download) could create duplicate History/Speed Dial entries or be pinned twice, since both are really the same underlying video; local on-device tracks no longer incorrectly show up in Speed Dial/History, which are meant to reflect online listening only.
- Moving a song to a playlist that already contained it deleted the song from the *source* playlist too, even though nothing was actually gained in the target — a "no-op" case now genuinely leaves the source untouched.
- Autoplay's recommendation filter now catches more mashup/compilation-style titles that were slipping through: mashups separated by the Unicode "×" character (not just the ASCII letter "x"), titles ending in a bare, unqualified "Mix", and compilation titles using "Hits <year>" or Spanish "Sin Anuncios" (ad-free) branding — found and verified via repeated real-world autoplay testing, not synthetic cases.
- The Home screen's Speed Dial grid now animates a tile smoothly to its new position when a play or a pin reorders it, instead of the whole grid snapping instantly; its row height is also now measured from the real screen width instead of a fixed guess, fixing song titles getting visually clipped against the Quick Picks section on some screens.
- The Back button on search-result Album and Artist detail screens no longer shows a visible border, matching the borderless style of every other icon button on those screens.
- **Gapless Playback's toggle in Settings did nothing at all** — the setting was stored and displayed but never actually consulted by playback, so turning it off had zero effect. It now genuinely gates the next-track prefetch that makes gapless transitions possible.
- **A real data-loss risk**: the local database previously fell back to destructively wiping all user data (playlists, favorites, history, downloads, settings) on any future schema change, since only a temporary fallback had ever been written. Real migrations now cover every version the app has ever shipped, verified against Room's own recorded schema history with a direct test proving existing data survives the upgrade.
- A rare but real crash/corruption risk in the download manager: two different threads could write to the same in-flight-downloads tracking data at once with no synchronization.
- Removing a single downloaded song deleted it instantly with no confirmation, unlike every other destructive download action (canceling an in-flight download, clearing all downloads) which already confirmed first.
- Tapping "New playlist" from an artist page's "Add to playlist" sheet silently did nothing; it now actually creates the playlist.
- Pressing Download again on a song that's already downloading now shows "Already downloading" instead of silently doing nothing.
- A few Settings and Album/Artist detail page titles were quietly falling back to a mismatched default text style because the app's own custom type scale was missing two sizes it referenced.

### Also included (shipped earlier, never documented in a release until now)
A rescan of the full commit history turned up real, substantial Search features that shipped before v0.3.0 but were missed from every release page since, including v0.3.0's own:
- YouTube-Music-style "Recent searches" on the idle Search screen (persisted separately from the short-lived result cache), with per-item removal and a "Clear all" confirmation.
- Live YouTube search suggestions while typing, filling what used to be a "No results found" flash during every keystroke's debounce window.
- Real trending-artist search suggestions (replacing hardcoded ones) and typing-only autocomplete behavior matching YouTube Music/Spotify, instead of autocompleting on every keystroke.
- Genuine cursor-based infinite scroll for Songs/Albums/Playlists/Artists search results (previously capped at the first ~20 results with no way to see more).
- App-wide toast feedback for actions that previously completed with zero confirmation: favoriting, pinning, creating/renaming/deleting a playlist, adding a song to a playlist, play next/add to queue, clearing the queue, removing from the queue, clearing history, removing from Speed Dial/Quick Picks, clearing recent searches, and clearing the audio cache.
- A per-item "Remove from history" action on the History screen (previously only removable by clearing the entire list).
- Several visual consistency fixes (removed heavy card borders on the Search error state and the Library permission prompt; smoothed the toast dismiss animation; removed a redundant empty-state label on Search).


## [0.3.0] - 2026-08-30

### Added
- Import a playlist by pasting a YouTube or YouTube Music playlist link — a new Link icon next to Playlists' existing "+" button resolves the URL via NewPipeExtractor and creates a real local playlist with all its tracks, which then behaves exactly like a manually-built one (rename/delete/play/reorder all work the same way).
- Full History screen (up to 200 recently played tracks), reachable from a new icon next to Speed dial's Clear button on Home.
- Autoplay on/off shortcut directly in the Queue sheet, kept in sync with the existing Settings toggle.
- Four full-player seek bar visual styles — Classic, Wavy, Waveform, Minimal — with live mini-previews in Settings.
- Local backup and restore: saves playlists, favorites, history, pinned songs, and settings to a file you choose, and can restore from it later.
- "Rename playlist" option in the playlist long-press/3-dot menu (the underlying rename logic already existed but had no UI).
- Home screen artwork and data now preload in the background, with real loading skeletons shown on a cold start instead of a blank or half-populated screen.
- A small GitHub link footer at the end of Settings, linking out to the developer's profile.
- Favorites now has the same Shuffle + Play-all action row as Playlist detail, in the same place and aligned the same way.

### Fixed
- Turning Autoplay off, then back on again while the same track was already playing and sitting at the end of the queue, did nothing — the queue never extended until the user manually skipped away and back. Autoplay now reacts immediately to being re-enabled mid-track.
- The Search results list could freeze when scrolling quickly during pagination (fast-fling stress-tested afterward with zero repeat failures).
- Search's "Search failed" / no-internet-connection state was wrapped in a bordered card instead of the plain, centered layout used elsewhere in the app (e.g. Library's permission prompt).
- Tracks played via the gapless-prefetch or already-cached-on-disk fast paths never got saved to the local library, so they could silently disappear from Speed dial, Favorites, and Playlists despite playing correctly.
- Clearing the queue (with Autoplay enabled) permanently stopped autoplay for the rest of that track instead of properly continuing.
- A stalled or hung network/extraction attempt could leave the mini-player stuck "buffering" indefinitely with no error ever shown; playback resolution is now time-bounded and always surfaces a real error.
- Search, Album detail, and Artist detail could show a raw technical error message (e.g. a DNS failure string) instead of a plain "No internet connection" a user can actually act on.
- The "Last backup" status text in Settings ran on the same line as the description above it instead of starting on its own line.
- Playlist rows used a heavier bordered card style inconsistent with the rest of the app; several icon buttons (Playlists' "+", the Queue sheet's controls, Speed dial's clear button) had unnecessarily heavy circular backgrounds — all flattened to match the app's established style, including a follow-up alignment fix between the Playlists header button and each row's own menu button.
- Search's selected result tab (Songs/Albums/Artists/Playlists) no longer resets to Songs after opening and returning from an album or artist detail page.
- Autoplay's related-track deduplication missed several real cases found through targeted on-device testing: generic compilation-style titles ("Gym Motivational Music | ... | Bollywood | English") were incorrectly treated as a single song rather than a long-form compilation; "All Best Songs"-style compilation titles weren't recognized by the existing keyword check; and near-duplicate uploads of the same song with different bracketed video-type tags (e.g. a "[Choreography]" performance video vs. the official music video of the same track) weren't being caught as duplicates.


## [0.2.0] - 2026-08-29

### Added
- Real on-disk audio cache: a resolved YouTube stream that's already been played starts instantly from disk on replay instead of hitting the network again, backed by Media3's own `SimpleCache` with LRU eviction (300MB default cap).
- New "Storage" section in Settings: a "Cache Songs" toggle (genuinely stops both reads and writes when off, not just new writes), a real current cache size display, and a "Clear cache" button.

### Fixed
- Search's Playlists and Albums tabs kept showing the first-opened item's tracks instead of the newly selected one.
- Album/playlist detail screens could get stuck non-scrollable with artwork appearing frozen, since the artwork header lived outside the scrollable track list.
- General app choppiness on high-refresh-rate displays: the app now explicitly requests the display's highest available refresh rate, and a Compose recomposition-scope issue (the whole tab content re-evaluating on every playback position tick) is fixed.
- "Clear cache" rendered the same faded gray regardless of whether there was anything to clear.

## [0.1.0] - 2026-08-28

Initial public release: background playback via a real Media3/ExoPlayer `MediaSessionService`, YouTube/YouTube Music search and streaming through NewPipeExtractor, a multi-provider fallback architecture, gapless playback, crossfade, sleep timer, persistent queue with YouTube-style autoplay, local/offline device music library, unified search, Album/Artist detail pages, History/Favorites/Playlists/Speed Dial, synchronized lyrics via LRCLIB, a custom frosted-glass design system with six selectable themes, and full haptic/accessibility support.
