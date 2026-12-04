// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.home

import com.whiplash.music.data.local.dao.PlayEventDao
import com.whiplash.music.data.repository.YoutubeTrackJson
import com.whiplash.music.domain.model.MixSeed
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.artistMatchKey
import com.whiplash.music.domain.model.discoverMix
import com.whiplash.music.domain.model.mixSubtitle
import com.whiplash.music.domain.model.planDailyMixes
import com.whiplash.music.domain.model.shelfArtistName
import com.whiplash.music.recommend.withoutNearDuplicates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What Home's mixes and reason-based shelves read besides search. */
class HomeFeedSources(
    val dao: PlayEventDao?,
    /** YT Music's "You might also like" for a song. */
    val related: suspend (seedId: String) -> List<PlayableItem.YoutubeTrack>,
    val mixes: HomeMixes?,
)

/** One mix card on Home: a ready-made queue. */
data class HomeMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<PlayableItem.YoutubeTrack>,
)

/**
 * Home's "Your mixes": a Daily Mix around each of the listener's top three
 * artists (the radio of a song of theirs they finished), and a Discover mix
 * of artists they haven't played. Built once a day and kept on disk, so the
 * cards show at once and only cost data the first time each day.
 */
class HomeMixes(
    private val dao: PlayEventDao?,
    private val radio: suspend (seedId: String) -> List<PlayableItem.YoutubeTrack>,
    private val related: suspend (seedId: String) -> List<PlayableItem.YoutubeTrack>,
    private val file: File?,
    private val today: () -> String = { java.time.LocalDate.now().toString() },
) {
    /** The mixes on disk and the day they were built, or null when there are none. */
    suspend fun saved(): Pair<String, List<HomeMix>>? = withContext(Dispatchers.IO) {
        val f = file ?: return@withContext null
        runCatching { if (f.exists()) decode(f.readText()) else null }.getOrNull()
    }

    /** Today's mixes: the saved ones when built today (unless [force]), otherwise new ones. */
    suspend fun load(force: Boolean): List<HomeMix> {
        val saved = saved()
        if (!force && saved != null && saved.first == today()) return saved.second
        val built = build()
        // A failed build (offline) keeps yesterday's mixes rather than nothing.
        if (built.isEmpty()) return saved?.second.orEmpty()
        write(built)
        return built
    }

    private suspend fun build(): List<HomeMix> {
        val dao = dao ?: return emptyList()
        val since = System.currentTimeMillis() - 60L * DAY
        val top = runCatching { dao.topCompleted(since, 40) }.getOrNull().orEmpty()
        val seeds = planDailyMixes(top.map { MixSeed(it.trackId, it.artist) })
        if (seeds.isEmpty()) return emptyList()
        val radios = coroutineScope {
            seeds.map { seed ->
                async { runCatching { withTimeoutOrNull(TIMEOUT_MS) { radio(seed.trackId) } }.getOrNull().orEmpty() }
            }.awaitAll()
        }
        val daily = seeds.zip(radios).filter { it.second.size >= MIN_TRACKS }.mapIndexed { i, (seed, tracks) ->
            val clean = withContext(Dispatchers.Default) { tracks.withoutNearDuplicates() }.take(MAX_TRACKS)
            HomeMix("daily:${i + 1}", "Daily Mix ${i + 1}", mixSubtitle(seed.artist, clean.map { it.artist }), clean)
        }
        if (daily.isEmpty()) return emptyList()
        val known = runCatching { dao.playedArtists() }.getOrNull().orEmpty()
            .mapTo(HashSet()) { artistMatchKey(shelfArtistName(it)) }
        val relatedSongs = runCatching { withTimeoutOrNull(TIMEOUT_MS) { related(seeds.first().trackId) } }.getOrNull().orEmpty()
        val discover = discoverMix(listOf(relatedSongs) + radios, known)
        val discoverMix = if (discover.size >= MIN_TRACKS) {
            listOf(HomeMix("discover", "Discover mix", "New artists picked for you", discover))
        } else {
            emptyList()
        }
        return daily + discoverMix
    }

    private suspend fun write(mixes: List<HomeMix>) = withContext(Dispatchers.IO) {
        val f = file ?: return@withContext
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, "${f.name}.tmp")
            tmp.writeText(encode(today(), mixes))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    fun clear() {
        file?.delete()
    }

    companion object {
        private const val DAY = 24 * 3_600_000L
        private const val TIMEOUT_MS = 10_000L
        private const val MIN_TRACKS = 8
        private const val MAX_TRACKS = 40

        fun encode(day: String, mixes: List<HomeMix>): String = JSONObject().apply {
            put("day", day)
            put("mixes", JSONArray().apply {
                mixes.forEach { mix ->
                    put(JSONObject().apply {
                        put("id", mix.id)
                        put("title", mix.title)
                        put("subtitle", mix.subtitle)
                        put("tracks", JSONArray(YoutubeTrackJson.encode(mix.tracks)))
                    })
                }
            })
        }.toString()

        fun decode(json: String): Pair<String, List<HomeMix>> {
            val obj = JSONObject(json)
            val array = obj.getJSONArray("mixes")
            val mixes = (0 until array.length()).map { i ->
                val m = array.getJSONObject(i)
                HomeMix(
                    m.getString("id"),
                    m.getString("title"),
                    m.getString("subtitle"),
                    YoutubeTrackJson.decode(m.getJSONArray("tracks").toString()),
                )
            }
            return obj.getString("day") to mixes
        }
    }
}
