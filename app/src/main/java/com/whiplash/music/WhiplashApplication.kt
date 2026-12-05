// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music

import android.app.Application
import com.whiplash.music.data.local.WhiplashDatabase
import com.whiplash.music.data.repository.LibraryRepository
import com.whiplash.music.data.repository.SettingsRepository
import com.whiplash.music.data.repository.YoutubeSearchRepository
import com.whiplash.music.playback.controller.PlaybackController
import com.whiplash.music.playback.provider.PlaybackManager
import com.whiplash.music.playback.provider.ProviderHealthTracker
import com.whiplash.music.playback.provider.newpipe.NewPipePlaybackProvider
import com.whiplash.music.playback.provider.newpipe.OkHttpNewPipeDownloader
import com.whiplash.music.playback.provider.newpipe.YoutubeSearchProvider
import com.whiplash.music.playback.provider.lrclib.LrcLibProvider
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlinx.coroutines.flow.first
import org.schabi.newpipe.extractor.NewPipe
import java.util.concurrent.TimeUnit

/**
 * Application entry point.
 *
 * Owns the singleton Room database instance (section 35), the single
 * [PlaybackController] used across the app (section 12), and initializes
 * NewPipeExtractor (Provider A for YouTube/YouTube Music, section 7).
 * Dependency injection framework and other cross-cutting systems are
 * introduced in later phases as those systems are built.
 */
class WhiplashApplication : Application(), coil.ImageLoaderFactory {

    /**
     * The one image loader the whole app uses for covers.
     *
     * YouTube's thumbnail server marks covers as stale after 2 hours
     * (`Cache-Control: max-age=7200`), and Coil's default obeys that. So
     * after a longer break every Speed dial cover was fetched again before
     * it was drawn, and Home opened with empty tiles until the network
     * answered. A cover's link never points to a different picture (a new
     * cover gets a new link), so a saved copy is always right to show:
     * covers are kept until the cache is full, not until the server's date.
     *
     * Same folder as Coil's default, so covers already saved are kept.
     * Each size is a separate link and a separate file, so the full
     * player's large cover is never replaced by a list thumbnail.
     */
    override fun newImageLoader(): coil.ImageLoader =
        coil.ImageLoader.Builder(this)
            .respectCacheHeaders(false)
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(IMAGE_CACHE_BYTES)
                    .build()
            }
            .build()

    val database: WhiplashDatabase by lazy { WhiplashDatabase.getInstance(this) }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /**
     * A completely separate [OkHttpClient] instance (own connection pool +
     * dispatcher) for [com.whiplash.music.data.download.DownloadManager].
     *
     * Real, reported bug root cause: [okHttpClient] above is shared by
     * [OkHttpNewPipeDownloader] (NewPipeExtractor's metadata + stream-URL
     * resolution — small, fast requests that playback depends on for
     * *every* track) and, before this fix, by the download manager's own
     * large audio-byte GET requests (megabytes, held open for tens of
     * seconds to minutes on a slow connection). OkHttp's default
     * [okhttp3.Dispatcher] caps concurrent requests per host
     * (maxRequestsPerHost=5) and reuses a bounded connection pool — a
     * long-lived download to googlevideo.com could starve a *different*
     * song's stream-resolution or metadata call queued behind it on the
     * same shared client, which is exactly the reported symptom ("after
     * this none of the songs in app is playing, just loading loading").
     * A dedicated client for downloads means a slow/large download can
     * never block or starve anything playback needs, regardless of how
     * long it takes or how many are running.
     *
     * Also uses a longer read timeout (large files legitimately have
     * longer gaps between reads on a slow/throttled connection than a
     * small metadata request ever would) and no call timeout, since a
     * multi-minute download is expected and should not be treated as
     * "stuck" purely by wall-clock duration the way a metadata call
     * should be.
     */
    private val downloadOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }

    val audioCacheManager: com.whiplash.music.playback.cache.AudioCacheManager by lazy {
        com.whiplash.music.playback.cache.AudioCacheManager(this)
    }

    val backupManager: com.whiplash.music.data.backup.BackupManager by lazy {
        com.whiplash.music.data.backup.BackupManager(this, database, settingsRepository, lyricOffsetStore, radioLearnedStore)
    }

    val libraryRepository: LibraryRepository by lazy {
        LibraryRepository(
            historyDao = database.historyDao(),
            favoriteDao = database.favoriteDao(),
            playlistDao = database.playlistDao(),
            songDao = database.songDao(),
            localSongDao = database.localSongDao(),
            pinnedDao = database.pinnedDao(),
            downloadDao = database.downloadDao(),
            replayTallyDao = database.replayTallyDao(),
            playEventDao = database.playEventDao(),
            forgetRadioLearning = {
                radioLearnedStore.clear()
                quickPicksSnapshot.clear()
                speedDialSnapshot.clear()
            },
            onPlaylistDeleted = { id ->
                com.whiplash.music.data.repository.SavedCollectionStore.get(this@WhiplashApplication).forgetPlaylist(id)
                runCatching { importReviewStore.remove(id) }
                runCatching { playlistSourceStore.forget(id) }
            },
        )
    }

    val providerHealthTracker: ProviderHealthTracker by lazy {
        ProviderHealthTracker(database.providerHealthDao())
    }

    /** What the radio learned about this listener; wiped with listening history. */
    val radioLearnedStore by lazy { com.whiplash.music.recommend.FileLearnedStore(java.io.File(filesDir, "radio_learned.json")) }

    /** The last Quick Picks, shown instantly on the next launch; wiped with history. */
    /** The last Speed dial, shown instantly on the next launch; wiped with history. */
    val speedDialSnapshot by lazy {
        com.whiplash.music.data.repository.SpeedDialSnapshot(java.io.File(filesDir, "speed_dial.json"))
    }

    val quickPicksSnapshot by lazy {
        com.whiplash.music.data.repository.QuickPicksSnapshot(java.io.File(filesDir, "quick_picks.json"))
    }

    private val innerTube by lazy {
        com.whiplash.music.innertube.InnerTubeClient(
            okHttpClient,
            com.whiplash.music.innertube.SharedPrefsVersionStore(getSharedPreferences("innertube", MODE_PRIVATE)),
        )
    }

    /** Explore's new releases, charts and moods, from YouTube Music's own pages. */
    val exploreFeedRepository: com.whiplash.music.data.repository.ExploreFeedRepository by lazy {
        com.whiplash.music.data.repository.ExploreFeedRepository(
            explore = { innerTube.explore() },
            charts = { innerTube.charts() },
            moodsAndGenres = { innerTube.moodsAndGenres() },
            moodCategory = { params -> innerTube.moodCategory(params) },
            cacheFile = java.io.File(filesDir, "explore_feed.json"),
        )
    }

    /** Radio and "related" songs: YouTube Music's own API, NewPipe as the fallback. */
    val musicSources: com.whiplash.music.recommend.MusicSources by lazy {
        com.whiplash.music.recommend.MusicSources(
            innerRadio = { id, cursor -> innerTube.radio(id, cursor) },
            innerRelated = { id -> innerTube.related(id) },
            fallbackRadio = { id, cursor -> newPipePlaybackProvider.getRadioPage(id, cursor) },
            fallbackRelated = { id -> newPipePlaybackProvider.getRelatedTracks(id) },
        )
    }

    /** Turns a shared YouTube link's video id into a song to play. */
    val sharedSongResolver: SharedSongResolver by lazy {
        SharedSongResolver(
            saved = { id ->
                database.songDao().getById(id)?.let {
                    com.whiplash.music.domain.model.PlayableItem.YoutubeTrack(it.id, it.title, it.artist, it.album, it.artworkUrl, it.durationMs)
                }
            },
            fromRadio = { id -> musicSources.radioPage(id, null).items },
            fromVideoPage = { id ->
                newPipePlaybackProvider.getPlayerInfo(id).let {
                    com.whiplash.music.domain.model.PlayableItem.YoutubeTrack(
                        id = id,
                        title = it.title,
                        artist = it.artist.orEmpty().removeSuffix(" - Topic"),
                        album = it.album,
                        artworkUri = it.artworkUrl,
                        durationMs = it.durationMs ?: 0L,
                    )
                }
            },
        )
    }

    val newPipePlaybackProvider: NewPipePlaybackProvider by lazy {
        NewPipePlaybackProvider(providerHealthTracker)
    }

    val youtubeSearchProvider: YoutubeSearchProvider by lazy {
        YoutubeSearchProvider(providerHealthTracker)
    }

    val youtubeDetailProvider: com.whiplash.music.playback.provider.newpipe.YoutubeDetailProvider by lazy {
        com.whiplash.music.playback.provider.newpipe.YoutubeDetailProvider(providerHealthTracker, youtubeSearchProvider)
    }

    val youtubeSearchRepository: YoutubeSearchRepository by lazy {
        YoutubeSearchRepository(
            youtubeSearchProvider,
            database.searchCacheDao(),
            database.searchHistoryDao(),
            musicSuggestions = { q -> innerTube.searchSuggestions(q) },
        )
    }

    val lrcLibProvider: LrcLibProvider by lazy { LrcLibProvider(okHttpClient) }

    /** The link each imported playlist came from (for sharing, and to spot repeat imports). */
    val playlistSourceStore: com.whiplash.music.data.repository.PlaylistSourceStore by lazy {
        com.whiplash.music.data.repository.PlaylistSourceStore(getSharedPreferences("playlist_sources", MODE_PRIVATE))
    }

    /** Songs a Spotify import couldn't match exactly, with alternatives, kept until reviewed. */
    val importReviewStore: com.whiplash.music.data.spotify.ImportReviewStore by lazy {
        com.whiplash.music.data.spotify.ImportReviewStore(java.io.File(filesDir, "import_reviews.json")) { id, track ->
            libraryRepository.addToPlaylist(id, track)
        }
    }

    /** Spotify playlist and album links, read without an account and matched to YouTube Music. */
    val spotifyImporter: com.whiplash.music.data.spotify.SpotifyImporter by lazy {
        com.whiplash.music.data.spotify.SpotifyImporter(
            reader = com.whiplash.music.data.spotify.SpotifyReader(com.whiplash.music.data.spotify.OkHttpSpotifyHttp(okHttpClient)),
            searchSongs = { q -> innerTube.searchSongs(q).map { com.whiplash.music.data.spotify.MatchCandidate(it.track, it.kind) } },
            fallbackSearch = { q -> youtubeSearchProvider.search(q).map { com.whiplash.music.data.spotify.MatchCandidate(it) } },
            searchVideos = { q -> innerTube.searchVideos(q).map { com.whiplash.music.data.spotify.MatchCandidate(it.track, it.kind) } },
        )
    }

    /** Lyrics providers in fallback order, with health tracking (Settings → Lyrics source). */
    val lyricsProviderChain: com.whiplash.music.data.lyrics.LyricsProviderChain by lazy {
        com.whiplash.music.data.lyrics.LyricsProviderChain(
            listOf(lrcLibProvider, com.whiplash.music.data.lyrics.LyricsOvhProvider(okHttpClient)),
        )
    }

    /** Memory + GZIP disk cache for fetched lyrics (cleared by Settings → Clear cache). */
    val lyricsCache: com.whiplash.music.data.lyrics.LyricsCache by lazy {
        com.whiplash.music.data.lyrics.LyricsCache(java.io.File(cacheDir, "lyrics"))
    }

    /**
     * Lyrics picked in Search lyrics, in app storage rather than the cache:
     * Clear cache, the size limit and expiry leave them alone.
     */
    val lyricsPicks: com.whiplash.music.data.lyrics.LyricsCache by lazy {
        com.whiplash.music.data.lyrics.LyricsCache(
            java.io.File(filesDir, "lyrics_picks"),
            maxDiskBytes = 32L * 1024 * 1024,
            foundTtlMs = 100L * 365 * 24 * 60 * 60 * 1000,
        )
    }

    /** Saves a song's lyrics when it finishes downloading (respects Wi-Fi-only downloads). */
    val lyricsPrefetcher: com.whiplash.music.data.lyrics.LyricsPrefetcher by lazy {
        com.whiplash.music.data.lyrics.LyricsPrefetcher(
            chain = lyricsProviderChain,
            cache = lyricsCache,
            picks = lyricsPicks,
            preference = { settingsRepository.lyricsSource.first() },
            wifiOnly = { settingsRepository.downloadWifiOnly.first() },
            isMetered = { settingsRepository.isActiveNetworkMetered() },
        )
    }

    val lyricOffsetStore: com.whiplash.music.data.repository.LyricOffsetStore by lazy {
        com.whiplash.music.data.repository.LyricOffsetStore(this)
    }

    /**
     * Stream sources for automatic fallback (section 7/8): NewPipe, then
     * YouTube direct. Settings → Stream source can narrow this to one.
     */
    /** Second stream source: YouTube's player API asked directly (see YoutubeDirectProvider). */
    val youtubeDirectProvider: com.whiplash.music.playback.provider.direct.YoutubeDirectProvider by lazy {
        com.whiplash.music.playback.provider.direct.YoutubeDirectProvider(okHttpClient, providerHealthTracker)
    }

    val playbackManager: PlaybackManager by lazy {
        PlaybackManager(
            providers = listOf(newPipePlaybackProvider, youtubeDirectProvider),
            streamChoices = com.whiplash.music.playback.provider.StreamChoiceStore.sharedPrefs(this),
            // Same key as PlayableItemMediaItemMapper.mediaIdOf for a YouTube track.
            onFormatChanged = { videoId, knownChange ->
                val key = "YOUTUBE:$videoId"
                // A complete cached copy is one consistent file, so keep it
                // unless the format is known to have changed.
                if (knownChange || !audioCacheManager.isFullyCached(key)) audioCacheManager.removeResource(key)
            },
            chooseProviders = { all -> settingsRepository.streamSource.first().order(all) },
        )
    }

    val playbackController: PlaybackController by lazy {
        PlaybackController(this, playbackManager, settingsRepository, libraryRepository, newPipePlaybackProvider, audioCacheManager, database.playEventDao(), radioLearnedStore, musicSources,
            com.whiplash.music.playback.controller.FileQueueStore(java.io.File(filesDir, "queue.json")),
        )
    }

    val downloadManager: com.whiplash.music.data.download.DownloadManager by lazy {
        com.whiplash.music.data.download.DownloadManager(
            this, playbackManager, database.downloadDao(), downloadOkHttpClient, settingsRepository,
            rememberSong = { libraryRepository.rememberDownloadedSong(it) },
            prefetchLyrics = { lyricsPrefetcher.prefetch(it.id, it.title, it.artist, it.durationMs) },
        )
    }

    /** Saves downloaded songs to the phone's Download/Whiplash folder. */
    val deviceExporter: com.whiplash.music.data.download.DeviceExporter by lazy {
        com.whiplash.music.data.download.DeviceExporter(this, database.downloadDao())
    }

    /** Optional Google Drive sync (Settings > Account & sync). */
    val cloudSyncManager: com.whiplash.music.data.sync.CloudSyncManager by lazy {
        com.whiplash.music.data.sync.CloudSyncManager(
            context = this,
            settingsRepository = settingsRepository,
            database = database,
            lyricOffsetStore = lyricOffsetStore,
            localStore = com.whiplash.music.data.sync.LocalSyncStore(database, backupManager, lyricOffsetStore, profileStore) { id ->
                libraryRepository.deletePlaylist(id)
            },
            drive = com.whiplash.music.data.sync.DriveAppDataClient(okHttpClient),
            auth = com.whiplash.music.data.sync.GoogleDriveAuth(this),
            profileStore = profileStore,
        )
    }

    private val profileStore: com.whiplash.music.data.sync.ProfileStore by lazy {
        com.whiplash.music.data.sync.ProfileStore(this)
    }

    override fun onCreate() {
        super.onCreate()
        android.util.Log.i("Whiplash", com.whiplash.music.domain.model.AppIdentity.credit() + " " + BuildConfig.VERSION_NAME)
        NewPipe.init(OkHttpNewPipeDownloader(okHttpClient))
        // A small file; read now so Home opens with Speed dial already filled in.
        speedDialSnapshot.warm(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO), this)
        // Opens the audio cache (its index is read from disk) off the main
        // thread, so the first replay of a cached song doesn't wait on it.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch { runCatching { audioCacheManager.currentCacheSizeBytes() } }
        // YouTube asks for cookie consent before serving radio (Mix)
        // playlists in some regions; accepting it is what NewPipe's own
        // "accept YouTube cookies" setting does. Needed for song radio.
        org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.setConsentAccepted(true)
        playbackController.connect()
        // Keeps a home screen widget (if one is placed) in step with the player.
        com.whiplash.music.widget.PlayerWidget.start(this)
        // Generated covers for songs without art follow Settings › Appearance, live.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default).launch {
            settingsRepository.generatedCoverConfig.collect { com.whiplash.music.artwork.GeneratedCover.config.value = it }
        }
        // Does nothing until the user turns on Account & sync and signs in.
        cloudSyncManager.start()

        // Clean up any download left in an inconsistent state by a
        // process death mid-download (section: offline downloads) —
        // otherwise a half-written file with no matching COMPLETED row
        // would silently linger in app-private storage forever.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching { downloadManager.cleanUpIncompleteDownloads() }
        }

        // Apply the persisted Appearance theme (section 59) as early as
        // possible — at the true application entry point, not lazily via
        // whichever screen happens to first create SettingsViewModel. The
        // previous approach meant the app rendered with the default
        // Classic Graphite theme on every cold start until the user
        // happened to open Settings, silently reverting their choice for
        // the rest of the session's first minutes — a real, user-visible
        // bug, not just a cosmetic delay. WhiplashColors is a global
        // mutable object (see Color.kt), so this single collector keeps
        // it in sync regardless of which screens are ever opened.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate).launch {
            kotlinx.coroutines.flow.combine(
                settingsRepository.appTheme,
                settingsRepository.themeVariant,
                settingsRepository.customThemeColors,
                settingsRepository.glassOpacity,
            ) { theme, accent, custom, opacity ->
                com.whiplash.music.ui.theme.WhiplashColors.applyTheme(theme, accent, custom, opacity)
            }.collect { }
        }
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate).launch {
            settingsRepository.glassLens.collect { com.whiplash.music.ui.theme.WhiplashColors.glassLens = it }
        }

        // Warm Home's Speed dial artwork and Quick Picks (both data and
        // artwork) in the background as early as possible in app startup
        // — see AppStartupPreloader doc for why this matters: without it,
        // opening the app after a while shows a real loading spinner and
        // black artwork boxes on Home rather than everything already
        // being ready by the time the user gets there. Runs on a plain
        // IO-dispatcher scope (not viewModelScope, since there's no
        // ViewModel yet at this point in the app's life) and is entirely
        // best-effort — HomeViewModel's own loading logic is completely
        // unaffected and still runs normally if this hasn't finished (or
        // failed) by the time Home actually opens.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                AppStartupPreloader(
                    this@WhiplashApplication,
                    libraryRepository,
                    youtubeSearchRepository,
                    quickPicksSnapshot = quickPicksSnapshot,
                    finishedSince = { database.playEventDao().completedSince(it) },
                    network = {
                        when {
                            !cloudSyncManager.isOnline() -> com.whiplash.music.ui.home.QuickPicksRefreshPolicy.Network.OFFLINE
                            cloudSyncManager.isMetered() -> com.whiplash.music.ui.home.QuickPicksRefreshPolicy.Network.METERED
                            else -> com.whiplash.music.ui.home.QuickPicksRefreshPolicy.Network.UNMETERED
                        }
                    },
                    tasteQueries = {
                        com.whiplash.music.ui.home.QuickPicksQueries.fromTaste(
                            settingsRepository.tasteLanguages.first(),
                            settingsRepository.tasteGenres.first(),
                            settingsRepository.tasteArtists.first(),
                        )
                    },
                ).preload()
            }
        }
    }

    private companion object {
        /** About 1,500 played songs (small + large cover); oldest unused covers go first when full. */
        const val IMAGE_CACHE_BYTES = 200L * 1024 * 1024
    }
}
