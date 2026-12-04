// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

import java.text.Normalizer

/**
 * 4.1: which shelves the Home feed shows, worked out from the listener's own
 * history. Each shelf has a reason ("Because you listened to X", "Forgotten
 * favourites"), every artist gets at most one shelf, and album shelves only
 * keep albums by that exact artist. Pure Kotlin, unit-tested.
 */
enum class ShelfKind { ALBUMS, PLAYLISTS, SONGS }

/** Where a shelf's items come from. Explore only uses [SEARCH]. */
enum class ShelfSource {
    /** A search for [ShelfSpec.query]. */
    SEARCH,
    /** YouTube Music's "You might also like" for [ShelfSpec.seedId], other artists only. */
    RELATED,
    /** Songs finished often a while ago and not played lately. */
    FORGOTTEN,
    /** The listener's own favourites. */
    FAVORITES,
}

data class ShelfSpec(
    val kind: ShelfKind,
    val title: String,
    val query: String,
    /** The reason line under the title, if any. */
    val subtitle: String? = null,
    /** Album shelves: only albums by this exact artist are kept. */
    val artist: String? = null,
    /** [ShelfSource.RELATED]: the song whose "You might also like" fills the shelf. */
    val seedId: String? = null,
    val source: ShelfSource = ShelfSource.SEARCH,
) {
    /** Stable key for lists and caching. */
    val key: String get() = "${source.name}:${kind.name}:$query:${seedId.orEmpty()}"
}

/** First credited artist only ("A, B & C feat. D" → "A"), trimmed; blank stays blank. */
fun primaryArtistName(raw: String): String = raw
    .split(',', '&', '/', ';')
    .first()
    .replace(FEATURING_TAIL, "")
    .replace(TOPIC_SUFFIX, "")
    .trim()

/**
 * The artist a shelf is about. Unlike [primaryArtistName] it keeps "&",
 * because duos are usually credited that way ("Chino & Nacho", "Simon &
 * Garfunkel"); cutting at "&" turned them into a different artist ("Chino").
 */
fun shelfArtistName(raw: String): String = raw
    .split(',', '/', ';')
    .first()
    .replace(FEATURING_TAIL, "")
    .replace(X_COLLAB_TAIL, "")
    .replace(TOPIC_SUFFIX, "")
    .trim()

/** Lower case, accents and punctuation removed, a leading "The" dropped: for comparing artist names. */
fun artistMatchKey(name: String): String {
    val plain = Normalizer.normalize(name, Normalizer.Form.NFD).replace(COMBINING_MARKS, "")
    return plain.lowercase().replace(NON_ALNUM, " ").trim().removePrefix("the ").replace(" ", "")
}

/** True when [credited] (an album's artist) is exactly [artist], allowing for accents, case and "- Topic". */
fun isSameArtist(credited: String?, artist: String): Boolean {
    if (credited.isNullOrBlank() || artist.isBlank()) return false
    val want = artistMatchKey(artist)
    return want.isNotEmpty() && (artistMatchKey(shelfArtistName(credited)) == want || artistMatchKey(credited) == want)
}

// Compiled once: this runs for every played song on Home and in Replay.
private val FEATURING_TAIL = Regex("""\s+[(\[]?(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
private val X_COLLAB_TAIL = Regex("""\s+x\s+.*$""", RegexOption.IGNORE_CASE)
private val TOPIC_SUFFIX = Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE)
private val COMBINING_MARKS = Regex("""\p{Mn}+""")
private val NON_ALNUM = Regex("""[^\p{L}\p{N}]+""")

/**
 * Artists ranked by how often they appear in [playedArtists] (most-recent
 * first), ties going to whoever was played more recently. Case-insensitive,
 * using each artist's name from [name]; returns at most [max].
 */
fun rankArtists(playedArtists: List<String>, max: Int, name: (String) -> String = ::primaryArtistName): List<String> {
    data class Tally(val name: String, var count: Int, val firstIndex: Int)
    val tallies = LinkedHashMap<String, Tally>()
    playedArtists.forEachIndexed { index, raw ->
        val shown = name(raw)
        if (shown.isEmpty()) return@forEachIndexed
        val key = shown.lowercase()
        val t = tallies.getOrPut(key) { Tally(shown, 0, index) }
        t.count++
    }
    return tallies.values
        .sortedWith(compareByDescending<Tally> { it.count }.thenBy { it.firstIndex })
        .take(max)
        .map { it.name }
}

/** Shelves for a listener with no history yet (or when every personal shelf came back empty). */
val STARTER_SHELVES = listOf(
    ShelfSpec(ShelfKind.ALBUMS, "New albums", "new album 2026", subtitle = "Recent releases"),
    ShelfSpec(ShelfKind.PLAYLISTS, "Top hits playlists", "top hits 2026", subtitle = "Popular right now"),
    ShelfSpec(ShelfKind.SONGS, "Popular songs", "popular songs 2026", subtitle = "Popular right now"),
)

/** One of the listener's top artists, with a song of theirs they finished (for "Because you listened to"). */
data class ShelfArtist(val name: String, val seedTrackId: String? = null)

/** A taste shelf from onboarding: its title and the playlist search behind it. */
data class TasteShelf(val title: String, val query: String)

/**
 * The feed, in order:
 * - Forgotten favourites first (only when there is history).
 * - Then one shelf per top artist, alternating "Because you listened to X"
 *   (other artists like them) and "More from X" (their own albums), so no
 *   artist fills two shelves and no two shelves of the same kind sit together.
 * - Your favourites after the first artist, taste playlists after the third.
 * - The starter shelves last, so the feed never ends after a few artists.
 */
fun planHomeShelves(
    artists: List<ShelfArtist>,
    taste: List<TasteShelf> = emptyList(),
    hasFavorites: Boolean = false,
): List<ShelfSpec> {
    val out = mutableListOf<ShelfSpec>()
    if (artists.isNotEmpty()) {
        out += ShelfSpec(ShelfKind.SONGS, "Forgotten favourites", "forgotten", subtitle = "Songs you loved a while ago", source = ShelfSource.FORGOTTEN)
    }
    val tasteLeft = taste.toMutableList()
    var relatedNext = true
    artists.forEachIndexed { index, artist ->
        val seed = artist.seedTrackId
        out += if (relatedNext && seed != null) {
            ShelfSpec(ShelfKind.SONGS, "Because you listened to ${artist.name}", artist.name, subtitle = "Artists like ${artist.name}", seedId = seed, source = ShelfSource.RELATED)
        } else {
            ShelfSpec(ShelfKind.ALBUMS, "More from ${artist.name}", artist.name, subtitle = "Albums by ${artist.name}", artist = artist.name)
        }
        relatedNext = !relatedNext
        if (index == 0 && hasFavorites) {
            out += ShelfSpec(ShelfKind.SONGS, "Your favourites", "favorites", subtitle = "Songs you liked", source = ShelfSource.FAVORITES)
        }
        if (index == 2 && tasteLeft.isNotEmpty()) out += tasteLeft.removeAt(0).toSpec()
    }
    if (artists.isEmpty() && hasFavorites) {
        out += ShelfSpec(ShelfKind.SONGS, "Your favourites", "favorites", subtitle = "Songs you liked", source = ShelfSource.FAVORITES)
    }
    out += tasteLeft.map { it.toSpec() }
    out += STARTER_SHELVES
    return out.distinctBy { it.key }
}

private fun TasteShelf.toSpec() = ShelfSpec(ShelfKind.PLAYLISTS, title, query, subtitle = "From your music taste")

// sig: irasnA dihahS
/** How many shelves one "load more" fetches. */
const val SHELVES_PER_PAGE = 2
