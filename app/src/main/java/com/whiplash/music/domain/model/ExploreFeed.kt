// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

/** What Explore shows, read from YouTube Music's own Explore, Charts and Moods & genres pages. */
data class ExploreFeed(
    val newReleases: List<YoutubePlaylistResult> = emptyList(),
    val trending: List<PlayableItem.YoutubeTrack> = emptyList(),
    val charts: List<YoutubePlaylistResult> = emptyList(),
    val topArtists: List<YoutubeArtistResult> = emptyList(),
    val moods: List<ExploreGenre> = emptyList(),
    val genres: List<ExploreGenre> = emptyList(),
    /** When this copy was read from YouTube Music. */
    val savedAtMs: Long = 0L,
) {
    val isEmpty: Boolean
        get() = newReleases.isEmpty() && trending.isEmpty() && charts.isEmpty() &&
            topArtists.isEmpty() && moods.isEmpty() && genres.isEmpty()
}

/** A titled row of playlists on a mood or genre page. */
data class ExploreShelfResult(val title: String, val items: List<YoutubePlaylistResult>)
