// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

/**
 * 4.3: the Explore catalogue. NewPipeExtractor has no working charts or
 * mood feed (YouTube removed its public Trending/Charts page), so every
 * Explore surface is an honest, labelled search: "Charts" are chart
 * playlists found by search, a mood page is playlists and songs searched for
 * that mood. Explore is a fixed set; it does not page.
 */
data class ExploreGenre(
    val id: String,
    val title: String,
    /** Search used for this genre's playlists. */
    val playlistQuery: String,
    /** Search used for this genre's songs. */
    val songQuery: String,
    /** Index into the UI's tile palette. */
    val colorIndex: Int,
    /** YouTube Music's own page for this mood or genre, when it came from there. */
    val browseParams: String? = null,
    /** YouTube Music's colour for it (ARGB), shown as the tile's stripe. */
    val stripeColor: Long? = null,
)

// Original work of Shahid Ansari (-SA). Not licensed for reuse.
val EXPLORE_GENRES: List<ExploreGenre> = listOf(
    genre("chill", "Chill", 0),
    genre("workout", "Workout", 1),
    genre("focus", "Focus", 2),
    genre("party", "Party", 3),
    genre("romance", "Romance", 4),
    genre("sleep", "Sleep", 5),
    genre("commute", "Commute", 6),
    genre("feel-good", "Feel good", 7),
    genre("pop", "Pop", 8),
    genre("hip-hop", "Hip-hop", 9),
    genre("rock", "Rock", 10),
    genre("bollywood", "Bollywood", 11),
    genre("punjabi", "Punjabi", 0),
    genre("lofi", "Lo-fi", 1),
    genre("edm", "Dance & EDM", 2),
    genre("rnb", "R&B & Soul", 3),
    genre("indie", "Indie", 4),
    genre("jazz", "Jazz", 5),
    genre("classical", "Classical", 6),
    genre("kpop", "K-pop", 7),
)

private fun genre(id: String, title: String, colorIndex: Int) = ExploreGenre(
    id = id,
    title = title,
    playlistQuery = "$title playlist",
    songQuery = "$title songs",
    colorIndex = colorIndex,
)

fun exploreGenre(id: String): ExploreGenre? =
    if (id.startsWith(REMOTE_PREFIX)) decodeRemoteGenre(id) else EXPLORE_GENRES.firstOrNull { it.id == id }

/**
 * A mood or genre from YouTube Music's own list. Everything needed to open
 * its page is kept in the id, so a page left open survives the app being
 * recreated without the list having to load first.
 */
fun remoteExploreGenre(title: String, params: String, color: Long): ExploreGenre = ExploreGenre(
    id = listOf(REMOTE_PREFIX.trimEnd(SEP), params, color.toString(), title).joinToString(SEP.toString()),
    title = title,
    playlistQuery = "$title playlist",
    songQuery = "$title songs",
    colorIndex = Math.floorMod(title.hashCode(), 12),
    browseParams = params,
    stripeColor = color,
)

private fun decodeRemoteGenre(id: String): ExploreGenre? {
    val parts = id.split(SEP, limit = 4)
    if (parts.size != 4 || parts[1].isEmpty() || parts[3].isEmpty()) return null
    return remoteExploreGenre(parts[3], parts[1], parts[2].toLongOrNull() ?: 0L)
}

private const val SEP = '\u001F'
private const val REMOTE_PREFIX = "ytm\u001F"

/** Explore's two fixed shelves (albums, then chart playlists), used when YouTube Music's own pages can't be read. */
val EXPLORE_NEW_RELEASES = ShelfSpec(ShelfKind.ALBUMS, "New releases", "new album 2026")
val EXPLORE_CHARTS = ShelfSpec(ShelfKind.PLAYLISTS, "Charts", "top 100 songs chart 2026")
