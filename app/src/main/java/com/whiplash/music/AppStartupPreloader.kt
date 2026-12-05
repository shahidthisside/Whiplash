// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music

import android.content.Context
import android.util.Log
import coil.Coil
import coil.request.ImageRequest
import com.whiplash.music.data.repository.LibraryRepository
import com.whiplash.music.data.repository.QuickPicksSnapshot
import com.whiplash.music.data.repository.YoutubeSearchRepository
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.ui.home.QuickPicksRefreshPolicy
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// Written for Whiplash by its author, Shahid Ansari; copies are infringing.
/**
 * Warms Home screen data and artwork in the background at app startup,
 * before the user ever taps into the Home tab.
 *
 * Opening the app after a while can show black boxes where Speed dial and
 * Quick Picks covers should be, and a spinner while Quick Picks searches.
 * This starts that work alongside the rest of startup instead of waiting
 * for [com.whiplash.music.ui.home.HomeScreen] to compose.
 *
 * The searches are only run when they help: when Home is going to rebuild
 * Quick Picks anyway (the same [QuickPicksRefreshPolicy] Home uses), on
 * Wi-Fi, and for queries with no results cached in the last few minutes.
 * Otherwise Home shows its saved list, and only covers are warmed.
 */
class AppStartupPreloader(
    private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val youtubeSearchRepository: YoutubeSearchRepository,
    private val quickPicksSnapshot: QuickPicksSnapshot? = null,
    private val finishedSince: suspend (Long) -> Int = { 0 },
    private val network: () -> QuickPicksRefreshPolicy.Network = { QuickPicksRefreshPolicy.Network.UNMETERED },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Onboarding picks as searches ([com.whiplash.music.ui.home.QuickPicksQueries.fromTaste]). */
    private val tasteQueries: suspend () -> List<String> = { emptyList() },
) {

    suspend fun preload() = kotlinx.coroutines.coroutineScope {
        // Speed dial covers: which songs is known on the device; only the
        // images themselves may need the network.
        val recentlyPlayed = withTimeoutOrNull(HISTORY_TIMEOUT_MS) {
            libraryRepository.observeRecentlyPlayed(limit = HISTORY_LIMIT).first()
        } ?: emptyList()
        val pinned = withTimeoutOrNull(HISTORY_TIMEOUT_MS) {
            libraryRepository.observePinned().first()
        } ?: emptyList()
        val speedDialArtwork = (pinned + recentlyPlayed).take(SPEED_DIAL_TILES).mapNotNull { it.artworkUri }

        // Counted by main artist, like Home, so the searches are the ones Home runs.
        val topArtists = com.whiplash.music.domain.model.rankArtists(recentlyPlayed.map { it.artist }, MAX_BLEND_ARTISTS)
        val taste = withTimeoutOrNull(HISTORY_TIMEOUT_MS) { runCatching { tasteQueries() }.getOrNull() }.orEmpty()
        val queries = com.whiplash.music.ui.home.QuickPicksQueries.blend(topArtists, taste)

        val saved = runCatching { quickPicksSnapshot?.readSaved() }.getOrNull()
        val net = runCatching { network() }.getOrDefault(QuickPicksRefreshPolicy.Network.UNMETERED)
        val decision = QuickPicksRefreshPolicy.decide(
            QuickPicksRefreshPolicy.Inputs(
                nowMs = clock(),
                builtAtMs = saved?.meta?.builtAtMs,
                hasList = saved?.tracks?.isNotEmpty() == true,
                finishedSinceBuild = saved?.meta?.let { runCatching { finishedSince(it.builtAtMs) }.getOrDefault(0) } ?: 0,
                topArtistsAtBuild = saved?.meta?.topArtists.orEmpty(),
                topArtistsNow = topArtists,
                network = net,
            ),
        )

        val artworkPreloads = (speedDialArtwork + saved?.tracks.orEmpty().take(SAVED_QUICK_PICKS_ARTWORK).mapNotNull { it.artworkUri })
            .distinct()
            .map { url -> async { preloadImage(url) } }
        val searchWarmups = if (StartupWarmup.warmSearches(net, decision)) {
            queries.map { query ->
                async {
                    // Searched in the last few minutes: reuse it, no network.
                    val results = youtubeSearchRepository.cachedResults(query, YoutubeSearchRepository.FRESH_MAX_AGE_MS)
                        ?: runCatching { youtubeSearchRepository.search(query) }.getOrDefault(emptyList())
                    // Warm the covers too, so Home doesn't fetch each one cold.
                    results.take(MAX_ARTWORK_PER_QUERY).mapNotNull { it.artworkUri }.forEach { preloadImage(it) }
                }
            }
        } else {
            Log.d(TAG, "Skipping Quick Picks searches: network=$net, quickPicks=$decision")
            emptyList()
        }

        runCatching { (artworkPreloads + searchWarmups).awaitAll() }
            .onFailure { Log.w(TAG, "Startup preload did not fully complete", it) }
    }

    private fun preloadImage(url: String) {
        val loader = Coil.imageLoader(context)
        val request = ImageRequest.Builder(context).data(url).build()
        loader.enqueue(request)
    }

    private companion object {
        const val TAG = "AppStartupPreloader"
        const val HISTORY_TIMEOUT_MS = 5_000L
        /** Same history window Home ranks its top artists from. */
        const val HISTORY_LIMIT = 25
        const val SPEED_DIAL_TILES = 9
        const val SAVED_QUICK_PICKS_ARTWORK = 12
        const val MAX_BLEND_ARTISTS = 5
        const val MAX_ARTWORK_PER_QUERY = 6
    }
}

/** Whether startup should run Quick Picks searches ahead of Home. */
internal object StartupWarmup {
    /**
     * Only when Home will rebuild Quick Picks anyway and the network isn't
     * metered: on mobile data Home does its own searches, so running them
     * twice would only spend data, and a kept list needs no searches at all.
     */
    fun warmSearches(network: QuickPicksRefreshPolicy.Network, quickPicks: QuickPicksRefreshPolicy.Decision): Boolean =
        network == QuickPicksRefreshPolicy.Network.UNMETERED && quickPicks == QuickPicksRefreshPolicy.Decision.REFRESH
}
