// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

/**
 * The parts of the Home layout that are decisions rather than drawing: the
 * greeting, mood chips, mixes and how Quick Picks avoids repeating Jump back
 * in. Pure Kotlin, unit-tested.
 */

/** "Good morning" 5–11, "Good afternoon" 12–16, "Good evening" 17–21, otherwise "Good night". */
fun homeGreeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Good night"
}

/** The line under the greeting, matched to the time of day like [homeGreeting]. */
fun homeGreetingLine(hour: Int): String = when (hour) {
    in 5..11 -> "Start your day with something good"
    in 12..16 -> "Keep the afternoon going"
    in 17..21 -> "Wind down with your favourites"
    else -> "Late-night listening"
}

/** A mood chip at the top of Home, and the searches behind it. */
data class HomeMood(val label: String, val songQuery: String, val playlistQuery: String)

val HOME_MOODS = listOf(
    HomeMood("Energize", "energetic upbeat songs", "energy boost playlist"),
    HomeMood("Relax", "relaxing chill songs", "chill relax playlist"),
    HomeMood("Workout", "workout gym songs", "workout playlist"),
    HomeMood("Focus", "focus study music", "focus study playlist"),
    HomeMood("Party", "party dance songs", "party hits playlist"),
    HomeMood("Romance", "romantic love songs", "love songs playlist"),
    HomeMood("Sad", "sad emotional songs", "sad songs playlist"),
    HomeMood("Commute", "road trip driving songs", "road trip playlist"),
)

/** [query] in the listener's first picked language, if they picked one ("hindi party dance songs"). */
fun moodQuery(query: String, languages: List<String>): String {
    val lang = languages.firstOrNull()?.trim()?.lowercase().orEmpty()
    return if (lang.isEmpty() || lang == "english") query else "$lang $query"
}

/** Jump back in shows this many tiles in two columns; the rest are behind See all. */
const val JUMP_BACK_IN_COUNT = 8

/** Quick Picks on Home: at most this many songs, in columns of [QUICK_PICKS_COLUMN_ROWS]. */
const val QUICK_PICKS_HOME_MAX = 20
const val QUICK_PICKS_COLUMN_ROWS = 4

/** Quick Picks without the songs already shown in Jump back in, capped at [max]. */
fun <T : PlayableItem> quickPicksForHome(quickPicks: List<T>, shownIds: Set<String>, max: Int = QUICK_PICKS_HOME_MAX): List<T> =
    quickPicks.filter { it.id !in shownIds }.take(max)

/** A seed for one Daily Mix: one song of a distinct top artist. */
data class MixSeed(val trackId: String, val artist: String)

/**
 * Up to [max] Daily Mix seeds, one per artist, from the listener's most
 * finished songs (best first), so each mix is built around a different artist.
 */
fun planDailyMixes(top: List<MixSeed>, max: Int = 3, artistKey: (String) -> String = { artistMatchKey(shelfArtistName(it)) }): List<MixSeed> {
    val seen = HashSet<String>()
    return top.filter { it.artist.isNotBlank() && seen.add(artistKey(it.artist)) }.take(max)
}

/**
 * "Coldplay, Keane and more": the seed artist first, then the artists that
 * appear most in the mix.
 */
fun mixSubtitle(seedArtist: String, artistsInMix: List<String>, shown: Int = 3): String {
    val names = LinkedHashMap<String, String>()
    names[artistMatchKey(shelfArtistName(seedArtist))] = shelfArtistName(seedArtist)
    artistsInMix.map { shelfArtistName(it) }.filter { it.isNotBlank() }
        .groupingBy { it }.eachCount().entries
        .sortedByDescending { it.value }
        .forEach { (name, _) -> names.putIfAbsent(artistMatchKey(name), name) }
    val list = names.values.filter { it.isNotBlank() }.take(shown)
    return when {
        list.isEmpty() -> "A mix for you"
        else -> list.joinToString(", ") + " and more"
    }
}

/**
 * Discover mix: songs by artists the listener hasn't played, taken in turn
 * from each source list, at most [perArtist] per artist and [max] in all.
 */
fun <T : PlayableItem> discoverMix(sources: List<List<T>>, knownArtistKeys: Set<String>, max: Int = 30, perArtist: Int = 2): List<T> {
    val out = mutableListOf<T>()
    val ids = HashSet<String>()
    val perArtistCount = HashMap<String, Int>()
    val longest = sources.maxOfOrNull { it.size } ?: 0
    for (i in 0 until longest) {
        for (list in sources) {
            if (out.size >= max) return out
            val track = list.getOrNull(i) ?: continue
            val key = artistMatchKey(shelfArtistName(track.artist))
            if (key.isEmpty() || key in knownArtistKeys || !ids.add(track.id)) continue
            val n = perArtistCount.getOrDefault(key, 0)
            if (n >= perArtist) continue
            perArtistCount[key] = n + 1
            out += track
        }
    }
    return out
}
