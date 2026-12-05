// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.innertube

import com.whiplash.music.data.net.executeCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import androidx.core.content.edit
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * A minimal client for YouTube Music's own web API (the WEB_REMIX client
 * music.youtube.com uses), for the parts NewPipe doesn't expose: the real
 * YT Music radio with per-track upload kinds, and "You might also like".
 * Anonymous only; every caller falls back to NewPipe when this fails.
 */
class InnerTubeClient(
    private val http: OkHttpClient,
    private val versionStore: VersionStore? = null,
    private val now: () -> Long = System::currentTimeMillis,
) {

    @Volatile private var visitorData: String? = null
    @Volatile private var clientVersion: String? = null
    // One lookup at a time: the first calls of a session arrive together,
    // and each used to download the music.youtube.com page on its own.
    private val versionLock = Mutex()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val relatedIds = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Kept small: it's a shortcut, and a long session meets thousands of songs. */
    private fun rememberRelated(videoId: String, browseId: String) {
        if (relatedIds.size >= MAX_RELATED_IDS) relatedIds.clear()
        relatedIds[videoId] = browseId
    }

    /** One page of the song radio for [seedId]; [cursor] is the previous page's `next`. */
    suspend fun radio(seedId: String, cursor: InnerTubeCursor?): InnerTubePage {
        val body = JSONObject()
            .put("playlistId", cursor?.playlistId ?: "RDAMVM$seedId")
            .put("params", RADIO_PARAMS)
            .put("isAudioOnly", true)
        if (cursor == null) body.put("videoId", seedId) else body.put("continuation", cursor.token)
        val json = post("next", body)
        val page = InnerTubeParser.radioPage(json)
        if (cursor == null) InnerTubeParser.relatedBrowseId(json)?.let { rememberRelated(seedId, it) }
        return page
    }

    /** YT Music's "You might also like" songs and similar artists for [videoId]. */
    suspend fun related(videoId: String): InnerTubeRelated {
        val browseId = relatedIds[videoId]
            ?: InnerTubeParser.relatedBrowseId(post("next", JSONObject().put("videoId", videoId).put("isAudioOnly", true)))
                ?.also { rememberRelated(videoId, it) }
            ?: return InnerTubeRelated(emptyList(), emptyList())
        return InnerTubeParser.related(post("browse", JSONObject().put("browseId", browseId)))
    }

    /** YouTube Music's Songs search for [query]: official audio tracks first, as the app shows them. */
    suspend fun searchSongs(query: String): List<InnerTubeTrack> =
        InnerTubeParser.songSearch(post("search", JSONObject().put("query", query).put("params", SONGS_PARAMS)))

    /** YouTube Music's Videos search for [query]; same rows as [searchSongs], with each upload's kind. */
    suspend fun searchVideos(query: String): List<InnerTubeTrack> =
        InnerTubeParser.songSearch(post("search", JSONObject().put("query", query).put("params", VIDEOS_PARAMS)))

    /** What YouTube Music suggests while [input] is typed: phrases, songs, artists and playlists. */
    suspend fun searchSuggestions(input: String): com.whiplash.music.domain.model.SearchSuggestions =
        InnerTubeSuggestionParser.parse(post("music/get_search_suggestions", JSONObject().put("input", input)))

    /** YouTube Music's Explore page: new albums & singles and the Trending songs. */
    suspend fun explore(): InnerTubeExplore = InnerTubeExploreParser.explore(browse("FEmusic_explore"))

    /** The chart playlists and top artists for the phone's country. */
    suspend fun charts(): InnerTubeCharts = InnerTubeExploreParser.charts(browse("FEmusic_charts"))

    suspend fun moodsAndGenres(): List<ExploreCategoryGroup> = InnerTubeExploreParser.moodsAndGenres(browse("FEmusic_moods_and_genres"))

    /** A mood or genre page's playlist rows; [params] comes from [ExploreCategory.params]. */
    suspend fun moodCategory(params: String): List<ExploreShelf> =
        InnerTubeExploreParser.category(browse("FEmusic_moods_and_genres_category", params))

    private suspend fun browse(browseId: String, params: String? = null): JSONObject =
        post("browse", JSONObject().put("browseId", browseId).apply { params?.let { put("params", it) } })

    private suspend fun post(endpoint: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val version = version()
        val client = JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", version)
            .put("hl", "en")
            .put("gl", region())
        visitorData?.let { client.put("visitorData", it) }
        body.put("context", JSONObject().put("client", client))
        val request = Request.Builder()
            .url("$BASE/$endpoint?prettyPrint=false")
            .post(body.toString().toRequestBody(JSON))
            .header("User-Agent", USER_AGENT)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", version)
            .apply { visitorData?.let { header("X-Goog-Visitor-Id", it) } }
            .build()
        // A whole-call limit: the read timeout only covers gaps between bytes,
        // so a response trickling in could otherwise hold up autoplay for minutes.
        val call = http.newCall(request).apply { timeout().timeout(CALL_TIMEOUT_S, TimeUnit.SECONDS) }
        call.executeCancellable { response ->
            if (!response.isSuccessful) throw IOException("InnerTube $endpoint: HTTP ${response.code}")
            val json = JSONObject(response.body.string())
            json.optJSONObject("responseContext")?.optString("visitorData")?.takeIf { it.isNotEmpty() }?.let { visitorData = it }
            json
        }
    }

    @Volatile private var lastScrapeFailMs = Long.MIN_VALUE / 2

    /**
     * The version music.youtube.com currently serves. Looked up once and
     * remembered between launches; a remembered one older than a day is
     * still used straight away while a fresh one is fetched in the
     * background. A known-good version stands in when the page can't be read.
     */
    internal suspend fun version(): String {
        clientVersion?.let { return it }
        return versionLock.withLock {
            clientVersion?.let { return@withLock it }
            val stored = runCatching { versionStore?.read() }.getOrNull()
            if (stored != null && now() - stored.savedAtMs in 0 until VERSION_MAX_AGE_MS) {
                clientVersion = stored.version
                if (now() - stored.savedAtMs >= VERSION_REFRESH_AGE_MS) {
                    background.launch { scrapeVersion()?.let { clientVersion = it } }
                }
                return@withLock stored.version
            }
            if (now() - lastScrapeFailMs in 0 until SCRAPE_RETRY_MS) return@withLock stored?.version ?: FALLBACK_VERSION
            val scraped = scrapeVersion()
            if (scraped != null) return@withLock scraped.also { clientVersion = it }
            lastScrapeFailMs = now()
            // Couldn't read the page (often offline). Use a stand-in for now
            // but don't keep it, so the next request tries the page again.
            stored?.version ?: FALLBACK_VERSION
        }
    }

    private fun scrapeVersion(): String? = runCatching {
        val request = Request.Builder().url(ORIGIN).header("User-Agent", USER_AGENT).header("Cookie", "SOCS=CAI").build()
        val call = http.newCall(request)
        // A slow page shouldn't hold up every request waiting on it.
        call.timeout().timeout(SCRAPE_TIMEOUT_S, TimeUnit.SECONDS)
        call.execute().use { r -> VERSION_RX.find(r.body.string())?.groupValues?.get(1) }
    }.getOrNull()?.also { v -> runCatching { versionStore?.write(StoredVersion(v, now())) } }

    private fun region(): String = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"

    private companion object {
        const val MAX_RELATED_IDS = 500
        /** After a failed page read, how long to use the stand-in before trying again. */
        const val SCRAPE_RETRY_MS = 60_000L
        const val ORIGIN = "https://music.youtube.com"
        const val BASE = "$ORIGIN/youtubei/v1"
        const val FALLBACK_VERSION = "1.20250122.01.00"
        const val SCRAPE_TIMEOUT_S = 5L
        const val CALL_TIMEOUT_S = 20L
        const val VERSION_REFRESH_AGE_MS = 24 * 3_600_000L
        const val VERSION_MAX_AGE_MS = 30 * 24 * 3_600_000L
        const val RADIO_PARAMS = "wAEB"
        // The Songs chip of a search (as music.youtube.com sends it, already URL-encoded).
        const val SONGS_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        const val VIDEOS_PARAMS = "EgWKAQIQAWoKEAkQBRAKEAMQBA%3D%3D"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        val JSON = "application/json".toMediaType()
        val VERSION_RX = Regex("\"INNERTUBE_CLIENT_VERSION\":\"(1\\.\\d{8}\\.\\d{2}\\.\\d{2})\"")
    }
}

/** A remembered client version and when it was read. */
data class StoredVersion(val version: String, val savedAtMs: Long)

/** Where [InnerTubeClient] keeps the client version between launches. */
interface VersionStore {
    fun read(): StoredVersion?
    fun write(value: StoredVersion)
}

// SA-WHIPLASH-2026: proprietary, see LICENSE section 2.
class SharedPrefsVersionStore(private val prefs: android.content.SharedPreferences) : VersionStore {
    override fun read(): StoredVersion? {
        val v = prefs.getString(KEY_VERSION, null) ?: return null
        return StoredVersion(v, prefs.getLong(KEY_SAVED_AT, 0L))
    }

    override fun write(value: StoredVersion) {
        prefs.edit {
            putString(KEY_VERSION, value.version)
            putLong(KEY_SAVED_AT, value.savedAtMs)
        }
    }

    private companion object {
        const val KEY_VERSION = "client_version"
        const val KEY_SAVED_AT = "client_version_saved_at"
    }
}
