// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

/**
 * What sharing a Whiplash playlist sends. Playlists live only on this phone,
 * so a share is something anyone can open without Whiplash: a YouTube link
 * that plays the songs, the song list as text, or the link it was imported from.
 */
object PlaylistShare {

    /** YouTube makes a temporary playlist from at most this many videos in one link. */
    const val LINK_LIMIT = 50

    /**
     * A youtube.com link that opens the first [LINK_LIMIT] online songs as a
     * playlist (YouTube's own `watch_videos`), or null when there are none.
     * Songs on this phone only (local files) have no link and are skipped.
     */
    fun youtubeLink(tracks: List<PlayableItem>): String? {
        val ids = onlineIds(tracks).take(LINK_LIMIT)
        if (ids.isEmpty()) return null
        return "https://www.youtube.com/watch_videos?video_ids=" + ids.joinToString(",")
    }

    /** How many online songs the [youtubeLink] leaves out. */
    fun leftOutOfLink(tracks: List<PlayableItem>): Int = (onlineIds(tracks).size - LINK_LIMIT).coerceAtLeast(0)

    /** The playlist as numbered lines, each with a YouTube Music link when the song has one. */
    fun songList(name: String, tracks: List<PlayableItem>, sourceUrl: String? = null): String = buildString {
        append(name).append(" · ").append(if (tracks.size == 1) "1 song" else "${tracks.size} songs").append('\n')
        sourceUrl?.let { append("Original: ").append(it).append('\n') }
        append('\n')
        tracks.forEachIndexed { i, t ->
            append(i + 1).append(". ").append(t.title)
            if (t.artist.isNotBlank()) append(" — ").append(t.artist)
            onlineId(t)?.let { append("\n   https://music.youtube.com/watch?v=").append(it) }
            append('\n')
        }
        append("\nShared from Whiplash")
    }

    /** The short message sent with the YouTube link. */
    fun linkMessage(name: String, link: String) = "$name, on YouTube: $link"

    private fun onlineIds(tracks: List<PlayableItem>) = tracks.mapNotNull(::onlineId).distinct()

    private fun onlineId(t: PlayableItem): String? = when (t) {
        is PlayableItem.YoutubeTrack, is PlayableItem.DownloadedTrack -> t.id
        else -> null
    }
}
