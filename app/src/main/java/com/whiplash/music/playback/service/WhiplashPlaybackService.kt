// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
// Media3 caching/data-source/forwarding APIs used here are @UnstableApi;
// opting in file-wide records that this is a deliberate dependency.
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.whiplash.music.playback.service
// Developed by Shahid Ansari — github.com/shahidthisside (-SA)

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.playback.cache.ChunkedDataSourceFactory
import com.whiplash.music.playback.cache.TogglableCacheDataSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Owns the single [ExoPlayer] instance and [MediaSession] for the app.
 *
 * This is the only place ExoPlayer is constructed (section 12: the
 * Activity/Composable must never own the long-lived player lifecycle).
 * The service survives Activity recreation and keeps playing when the app
 * is backgrounded or the screen is off (section 13), as long as Android
 * allows the foreground service to keep running.
 */
class WhiplashPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    // Supervisor: one failing collector (a settings flow, say) mustn't stop the
    // others or the playback-resumption path with it.
    private val serviceScope = CoroutineScope(
        Dispatchers.Main.immediate + kotlinx.coroutines.SupervisorJob() +
            kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
                android.util.Log.w("WhiplashPlaybackService", "Background task failed", e)
            },
    )

    /**
     * Live-updating flag read by [TogglableCacheDataSourceFactory] on every
     * new data source request, kept in sync with the real Settings toggle
     * below (see the collector in [onCreate]) — not read once at startup,
     * since the user can flip the setting while a track is already
     * playing and the very next track (or the next chunk of the current
     * one, once ExoPlayer's internal loader opens a fresh DataSource)
     * should immediately reflect the change.
     */
    @Volatile
    private var audioCacheEnabled = true

    override fun onCreate() {
        super.onCreate()
        val app = application as WhiplashApplication

        val cachingFactory = TogglableCacheDataSourceFactory(
            cacheManager = app.audioCacheManager,
            // Chunked even with disk caching off (see ChunkedDataSource) —
            // the googlevideo throttling this avoids applies to the raw
            // network fetch regardless of whether the bytes are also being
            // written to disk.
            plainFactory = ChunkedDataSourceFactory(DefaultDataSource.Factory(this)),
            isCacheEnabled = { audioCacheEnabled },
            resolveFreshUri = { cacheKey ->
                // Narrow fallback only: fires when PlaybackController's
                // isFullyCached fast-path placeholder URI (see its
                // playIndex) turns out to no longer be backed by a full
                // cache entry by the time the actual read happens (e.g. a
                // concurrent Clear Cache) — not the normal per-track
                // resolve path, which stays entirely in PlaybackController.
                // Runs on a background loading thread; safe to block here,
                // the same way other open-source Media3-backed YouTube
                // clients' own ResolvingDataSource resolvers do (e.g.
                // ViMusic's PlayerService). cacheKey is the stable
                // "SOURCE:id" from PlayableItemMediaItemMapper.mediaIdOf —
                // strip the source prefix back to the bare video id
                // NewPipePlaybackProvider expects.
                val videoId = cacheKey.substringAfter(':', missingDelimiterValue = cacheKey)
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                  // Same cap as the normal resolve, so a stalled network can't
                  // hold the player's loading thread forever.
                  kotlinx.coroutines.withTimeoutOrNull(
                      30_000L, // PlaybackController.RESOLVE_STREAM_TIMEOUT_MS
                  ) {
                    val quality = app.settingsRepository.effectiveAudioQuality()
                    // Through PlaybackManager so the pinned format is kept (this
                    // song's bytes may be mid-read from the cache) and a
                    // still-valid URL is reused.
                    val item = com.whiplash.music.domain.model.PlayableItem.YoutubeTrack(
                        id = videoId, title = "", artist = "", album = null, artworkUri = null, durationMs = 0L,
                    )
                    (app.playbackManager.resolveStream(item, quality, keepAnyPinnedFormat = true)
                        as? com.whiplash.music.playback.provider.FallbackResult.Success)?.value?.streamUrl
                  }
                }
            },
        )

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Keeps the CPU and Wi-Fi awake while playing with the screen
            // off. LOCAL held only the CPU, so Wi-Fi could doze mid-stream
            // and a weak connection stuttered. Released when paused.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // Real on-disk streaming cache (section: audio caching) — a
            // resolved YouTube stream that was already played is served
            // from disk on a replay instead of re-fetching over the
            // network, the same behavior Spotify/YouTube Music's own
            // caches provide. Toggle lives in Settings and is respected
            // live via the collector below, not just at player-construction
            // time.
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(this)
                    // Phone files are read directly; only streams go through the cache.
                    .setDataSourceFactory(
                        com.whiplash.music.playback.cache.LocalFirstDataSourceFactory(
                            local = DefaultDataSource.Factory(this),
                            network = cachingFactory,
                        ),
                    )
                    .setLoadErrorHandlingPolicy(StreamLoadErrorPolicy()),
            )
            // Keeps up to 90 s of audio ahead (default 50 s) once loading is
            // going well, so a short drop in a weak signal plays from the
            // buffer instead of stopping. Starting still needs only 1 s.
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        /* minBufferMs = */ 50_000,
                        /* maxBufferMs = */ 90_000,
                        /* bufferForPlaybackMs = */ 1_000,
                        /* bufferForPlaybackAfterRebufferMs = */ 2_000,
                    )
                    .build(),
            )
            .build()

        // Playing again makes a "Tap to keep listening" notice out of date.
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) getSystemService(android.app.NotificationManager::class.java)?.cancel(RESUME_NOTIFICATION_ID)
            }
        })

        app.settingsRepository.audioCacheEnabled
            .onEach { audioCacheEnabled = it }
            .launchIn(serviceScope)

        // Skip Silence (adapted from BitChord's use of the same standard
        // Media3 API): ExoPlayer's own setSkipSilenceEnabled wires in
        // DefaultAudioSink's built-in SilenceSkippingAudioProcessor, no
        // custom DSP or renderer factory needed. Applied immediately here
        // and kept live for the whole player lifetime via this collector,
        // matching audioCacheEnabled's own pattern above — flipping the
        // Settings toggle mid-playback takes effect on the current track,
        // not just the next one, since this is a direct property on the
        // already-playing ExoPlayer instance rather than something baked
        // in at construction time.
        app.settingsRepository.skipSilenceEnabled
            .onEach { player.setSkipSilenceEnabled(it) }
            .launchIn(serviceScope)

        // Wrap the raw player so the system (notification/lock screen/
        // Bluetooth/OEM "island" surfaces) sees real Next/Previous
        // availability and routes those presses into the app's actual
        // queue-aware seek logic, instead of ExoPlayer's own single-item
        // timeline (which never has a "next" item — see
        // QueueAwareForwardingPlayer's doc for the full root cause).
        // Command overrides are re-evaluated by Media3 on every natural
        // player event (play/pause/track change/position tick), which
        // happens frequently during real playback, so the notification/
        // lock screen picks up Next/Previous availability without a
        // custom listener-wrapping scheme (an earlier attempt at that
        // broke notification posting entirely on-device, so it was
        // reverted in favor of this simpler, verified-working approach).
        val playbackController = app.playbackController
        val forwardingPlayer = QueueAwareForwardingPlayer(player, playbackController)

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setCallback(WhiplashSessionCallback(playbackController, serviceScope))
            // Tapping the notification or the lock screen player opens the app.
            .setSessionActivity(
                android.app.PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, com.whiplash.music.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            // Same cache Media3 uses by default, plus a generated cover for songs without one.
            .setBitmapLoader(
                androidx.media3.session.CacheBitmapLoader(
                    FallbackBitmapLoader(androidx.media3.datasource.DataSourceBitmapLoader(this)),
                ),
            )
            .build()

        // Show the notification while a resumed song is still loading (the
        // player is idle then), so a Play that restarted the service always
        // gets its notification in time; see PlaybackController.sessionResumeItem.
        setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_ALWAYS)

        // Android 12+ can refuse to bring playback back to the foreground
        // from the background (for example a song that started loading while
        // the screen was off). Then a tap is needed: offer one.
        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() = showTapToResume()
        })
    }

    private fun showTapToResume() {
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) return
            val manager = getSystemService(android.app.NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                android.app.NotificationChannel(RESUME_CHANNEL, "Resume playback", android.app.NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = android.app.PendingIntent.getActivity(
                this,
                1,
                Intent(this, com.whiplash.music.MainActivity::class.java)
                    .setAction(com.whiplash.music.AppShortcut.RESUME.action)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val title = (application as WhiplashApplication).playbackController.state.value.currentItem?.title
            val notification = androidx.core.app.NotificationCompat.Builder(this, RESUME_CHANNEL)
                .setSmallIcon(com.whiplash.music.R.drawable.ic_widget_play)
                .setContentTitle(title ?: "Whiplash")
                .setContentText("Tap to keep listening")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(RESUME_NOTIFICATION_ID, notification)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * Per Media3 guidance: if there is no ongoing playback when the user
     * removes the app from recents, stop the service instead of lingering
     * in the background with nothing to do.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        // A song that is still loading has playWhenReady off (see PlaybackController.playIndex),
        // so it counts as playing here.
        val loading = (application as WhiplashApplication).playbackController.state.value.isResolvingStream
        if (player == null || (!player.playWhenReady && !loading) || player.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.coroutineContext[Job]?.cancel()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private companion object {
        const val RESUME_CHANNEL = "resume_playback"
        const val RESUME_NOTIFICATION_ID = 4107
    }
}
