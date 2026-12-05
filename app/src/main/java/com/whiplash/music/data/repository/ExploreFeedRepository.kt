// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import com.whiplash.music.domain.model.ExploreFeed
import com.whiplash.music.domain.model.ExploreGenre
import com.whiplash.music.domain.model.ExploreShelfResult
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.YoutubeArtistResult
import com.whiplash.music.domain.model.YoutubePlaylistResult
import com.whiplash.music.domain.model.remoteExploreGenre
import com.whiplash.music.innertube.ExploreArtist
import com.whiplash.music.innertube.ExploreCategoryGroup
import com.whiplash.music.innertube.ExploreCollection
import com.whiplash.music.innertube.ExploreShelf
import com.whiplash.music.innertube.InnerTubeCharts
import com.whiplash.music.innertube.InnerTubeExplore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Explore's content from YouTube Music's own pages, with the last copy kept
 * in [cacheFile] so Explore opens instantly. Each page loads on its own: one
 * that fails keeps its previous copy instead of emptying its section.
 */
class ExploreFeedRepository(
    private val explore: suspend () -> InnerTubeExplore,
    private val charts: suspend () -> InnerTubeCharts,
    private val moodsAndGenres: suspend () -> List<ExploreCategoryGroup>,
    private val moodCategory: suspend (String) -> List<ExploreShelf>,
    private val cacheFile: File?,
    private val now: () -> Long = System::currentTimeMillis,
) {

    /** The saved copy, or null if there's none or it can't be read. */
    suspend fun cached(): ExploreFeed? = withContext(Dispatchers.IO) {
        runCatching { cacheFile?.takeIf { it.exists() }?.readText()?.let(::decode) }.getOrNull()?.takeIf { !it.isEmpty }
    }

    /** True when [feed] is old enough to reload when Explore opens. */
    fun isStale(feed: ExploreFeed): Boolean = now() - feed.savedAtMs !in 0 until STALE_AFTER_MS

    /**
     * Reads all three pages at once. Sections whose page failed keep
     * [previous]'s copy. Null when nothing could be read and there's no
     * previous copy, so the caller can fall back to searches.
     */
    suspend fun load(previous: ExploreFeed?): ExploreFeed? = coroutineScope {
        val e = async { runCatching { explore() }.getOrNull() }
        val c = async { runCatching { charts() }.getOrNull() }
        val m = async { runCatching { moodsAndGenres() }.getOrNull() }
        val loaded = merge(e.await(), c.await(), m.await(), previous, now())
        if (loaded == null || loaded.isEmpty) return@coroutineScope previous
        if (loaded.savedAtMs != previous?.savedAtMs) {
            withContext(Dispatchers.IO) {
                runCatching {
                    cacheFile?.let { f ->
                        val tmp = File(f.parentFile, f.name + ".tmp")
                        tmp.writeText(encode(loaded))
                        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
                    }
                }
            }
        }
        loaded
    }

    /** A mood or genre page's rows of playlists. */
    suspend fun category(params: String): List<ExploreShelfResult> =
        moodCategory(params).mapNotNull { shelf ->
            val items = shelf.items.map(::toResult).distinctBy { it.url }
            if (items.isEmpty()) null else ExploreShelfResult(shelf.title, items)
        }

    companion object {
        const val STALE_AFTER_MS = 3 * 3_600_000L

        /** Home's mood pills already cover these, so on Explore they come last. */
        private val HOME_MOODS = setOf("energize", "relax", "workout", "focus", "party", "romance", "sad", "commute")

        internal fun merge(
            explore: InnerTubeExplore?,
            charts: InnerTubeCharts?,
            groups: List<ExploreCategoryGroup>?,
            previous: ExploreFeed?,
            nowMs: Long,
        ): ExploreFeed? {
            if (explore == null && charts == null && groups == null) return previous
            val (moods, genres) = groups?.let(::splitGroups) ?: (emptyList<ExploreGenre>() to emptyList())
            val fresh = ExploreFeed(
                newReleases = explore?.newReleases.orEmpty().map(::toResult).distinctBy { it.url },
                trending = explore?.trending.orEmpty().map { it.track }.distinctBy { it.id },
                charts = charts?.charts.orEmpty().map(::toResult).distinctBy { it.url },
                topArtists = charts?.topArtists.orEmpty().map(::toArtist).distinctBy { it.channelUrl },
                moods = moods,
                genres = genres,
                savedAtMs = nowMs,
            )
            if (fresh.isEmpty) return previous
            return fresh.copy(
                newReleases = fresh.newReleases.ifEmpty { previous?.newReleases.orEmpty() },
                trending = fresh.trending.ifEmpty { previous?.trending.orEmpty() },
                charts = fresh.charts.ifEmpty { previous?.charts.orEmpty() },
                topArtists = fresh.topArtists.ifEmpty { previous?.topArtists.orEmpty() },
                moods = fresh.moods.ifEmpty { previous?.moods.orEmpty() },
                genres = fresh.genres.ifEmpty { previous?.genres.orEmpty() },
            )
        }

        /**
         * Moods are the group titled "Moods…" (or the first group); every
         * other group is genres. Moods Home already has as pills go last.
         */
        internal fun splitGroups(groups: List<ExploreCategoryGroup>): Pair<List<ExploreGenre>, List<ExploreGenre>> {
            if (groups.isEmpty()) return emptyList<ExploreGenre>() to emptyList()
            val moodGroup = groups.firstOrNull { it.title.contains("mood", ignoreCase = true) } ?: groups.first()
            val moods = moodGroup.categories
                .map { remoteExploreGenre(it.title, it.params, it.color) }
                .sortedBy { it.title.lowercase() in HOME_MOODS }
            val genres = groups.filter { it !== moodGroup }.flatMap { it.categories }
                .map { remoteExploreGenre(it.title, it.params, it.color) }
            return moods.distinctBy { it.id } to genres.distinctBy { it.id }
        }

        internal fun toResult(c: ExploreCollection) = YoutubePlaylistResult(
            url = playlistUrl(c.playlistId),
            title = c.title,
            uploaderName = c.artist,
            artworkUrl = c.artworkUrl,
            trackCount = null,
            isAlbum = c.isAlbum,
            subtitle = c.subtitle.ifBlank { null },
        )

        private fun toArtist(a: ExploreArtist) = YoutubeArtistResult(
            channelUrl = "https://www.youtube.com/channel/${a.channelId}",
            name = a.name,
            artworkUrl = a.artworkUrl,
            subscriberCount = null,
        )

        private fun playlistUrl(id: String) = "https://www.youtube.com/playlist?list=$id"

        internal fun encode(feed: ExploreFeed): String = JSONObject().apply {
            put("v", 1)
            put("savedAt", feed.savedAtMs)
            put("newReleases", JSONArray(feed.newReleases.map(::encodeCollection)))
            put("trending", JSONArray(feed.trending.map(::encodeTrack)))
            put("charts", JSONArray(feed.charts.map(::encodeCollection)))
            put("artists", JSONArray(feed.topArtists.map { JSONObject().put("url", it.channelUrl).put("name", it.name).put("art", it.artworkUrl ?: JSONObject.NULL) }))
            put("moods", JSONArray(feed.moods.map { it.id }))
            put("genres", JSONArray(feed.genres.map { it.id }))
        }.toString()

        internal fun decode(json: String): ExploreFeed? {
            val o = JSONObject(json)
            if (o.optInt("v") != 1) return null
            fun arr(key: String) = o.optJSONArray(key) ?: JSONArray()
            fun objects(key: String) = arr(key).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
            fun strings(key: String) = arr(key).let { a -> (0 until a.length()).mapNotNull { a.optString(it).ifEmpty { null } } }
            return ExploreFeed(
                newReleases = objects("newReleases").mapNotNull(::decodeCollection),
                trending = objects("trending").mapNotNull(::decodeTrack),
                charts = objects("charts").mapNotNull(::decodeCollection),
                topArtists = objects("artists").mapNotNull { a ->
                    val url = a.optString("url").ifEmpty { return@mapNotNull null }
                    YoutubeArtistResult(url, a.optString("name"), a.nullableString("art"), null)
                },
                moods = strings("moods").mapNotNull { com.whiplash.music.domain.model.exploreGenre(it) },
                genres = strings("genres").mapNotNull { com.whiplash.music.domain.model.exploreGenre(it) },
                savedAtMs = o.optLong("savedAt"),
            )
        }

        private fun encodeCollection(c: YoutubePlaylistResult) = JSONObject()
            .put("url", c.url).put("title", c.title)
            .put("by", c.uploaderName ?: JSONObject.NULL)
            .put("art", c.artworkUrl ?: JSONObject.NULL)
            .put("album", c.isAlbum)
            .put("sub", c.subtitle ?: JSONObject.NULL)

        private fun decodeCollection(o: JSONObject): YoutubePlaylistResult? {
            val url = o.optString("url").ifEmpty { return null }
            return YoutubePlaylistResult(url, o.optString("title"), o.nullableString("by"), o.nullableString("art"), null, o.optBoolean("album"), o.nullableString("sub"))
        }

        private fun encodeTrack(t: PlayableItem.YoutubeTrack) = JSONObject()
            .put("id", t.id).put("title", t.title).put("artist", t.artist)
            .put("album", t.album ?: JSONObject.NULL)
            .put("art", t.artworkUri ?: JSONObject.NULL)
            .put("ms", t.durationMs)

        private fun decodeTrack(o: JSONObject): PlayableItem.YoutubeTrack? {
            val id = o.optString("id").ifEmpty { return null }
            return PlayableItem.YoutubeTrack(id, o.optString("title"), o.optString("artist"), o.nullableString("album"), o.nullableString("art"), o.optLong("ms"))
        }

        private fun JSONObject.nullableString(key: String): String? =
            if (isNull(key)) null else optString(key).ifEmpty { null }
    }
}
