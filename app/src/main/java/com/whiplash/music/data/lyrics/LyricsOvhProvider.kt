// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.lyrics

import android.util.Log
import com.whiplash.music.domain.model.LyricsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import com.whiplash.music.data.net.executeCancellable
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

// provenance: V2hpcGxhc2ggLSBTaGFoaWQgQW5zYXJp
/**
 * lyrics.ovh — a free, open lyrics API with no key or account. It returns
 * plain (unsynced) lyrics looked up by exact artist + title, so it is used
 * as a fallback when LRCLIB has nothing. Only the title and artist name are sent.
 */
class LyricsOvhProvider(client: OkHttpClient) : LyricsProvider {

    override val id = LyricsSourcePreference.LYRICS_OVH.name
    override val displayName = "lyrics.ovh"
    override val supportsSync = false

    // The service is slow (5–10 s is normal), so it gets its own longer timeout.
    private val http = client.newBuilder().callTimeout(15, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()

    override suspend fun getLyrics(title: String, artist: String, durationMs: Long): LyricsResult =
        withContext(Dispatchers.IO) {
            val cleanTitle = cleanTitle(title)
            val cleanArtist = primaryArtist(artist)
            if (cleanTitle.isBlank() || cleanArtist.isBlank()) return@withContext LyricsResult.Unavailable
            val url = "$BASE_URL/${encode(cleanArtist)}/${encode(cleanTitle)}"
            try {
                val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
                // Cancellable, so a skipped song's lookup stops at once.
                val (code, body) = http.newCall(request).executeCancellable { it.code to it.body?.string().orEmpty() }
                if (code == 404) return@withContext LyricsResult.Unavailable
                if (code !in 200..299) return@withContext LyricsResult.Error("lyrics.ovh error $code")
                val text = normalizeLyrics(JSONObject(body).optString("lyrics", ""))
                if (text.isBlank()) LyricsResult.Unavailable else LyricsResult.Plain(text)
            } catch (e: IOException) {
                Log.w(TAG, "lyrics.ovh lookup failed: ${e.message}")
                LyricsResult.Error(e.message ?: "Network error")
            } catch (e: org.json.JSONException) {
                LyricsResult.Error("Couldn't read lyrics response")
            }
        }

    companion object {
        private const val TAG = "LyricsOvhProvider"
        private const val BASE_URL = "https://api.lyrics.ovh/v1"
        private val USER_AGENT = com.whiplash.music.domain.model.AppIdentity.userAgent(com.whiplash.music.BuildConfig.VERSION_NAME)

        /** See [LyricsQuery.cleanTitle]. Visible for testing. */
        internal fun cleanTitle(title: String): String = LyricsQuery.cleanTitle(title)

        /** First credited artist only: the API matches one exact name. Visible for testing. */
        internal fun primaryArtist(artist: String): String = LyricsQuery.primaryArtist(artist)

        /** CRLF → LF, drop the French header line the API sometimes prepends, collapse 3+ blank lines. */
        internal fun normalizeLyrics(raw: String): String = raw
            .replace("\r\n", "\n").replace('\r', '\n')
            .lines()
            .dropWhile { it.isBlank() || it.startsWith("Paroles de la chanson", ignoreCase = true) }
            .joinToString("\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

        private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")
    }
}
