// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

/** What a pasted Spotify link points at. */
sealed interface SpotifyLink {
    /** A playlist or album, by its 22-character id. */
    data class Collection(val kind: Kind, val id: String) : SpotifyLink {
        val uri: String get() = "spotify:${kind.path}:$id"
    }

    /** A `spotify.link` share link, which has to be followed to find what it points at. */
    data class Short(val url: String) : SpotifyLink

    enum class Kind(val path: String) { PLAYLIST("playlist"), ALBUM("album") }

    companion object {
        private val ID = Regex("[A-Za-z0-9]{22}")
        private val URI = Regex("""spotify:(playlist|album):([A-Za-z0-9]{22})""")
        private val WEB = Regex("""(?:https?://)?(?:open|play)\.spotify\.com/(?:[a-z]{2}(?:-[a-zA-Z]{2,4})?/|intl-[a-zA-Z-]+/)?(?:embed/)?(playlist|album)/([A-Za-z0-9]{22})""")
        private val SHORT = Regex("""(?:https?://)?(?:spotify\.link|spotify\.app\.link)/[A-Za-z0-9_-]+""")

        /**
         * Finds a Spotify playlist or album link anywhere in [text], so text
         * pasted from the Share sheet ("Listen to X on Spotify: https://…")
         * works as well as a bare link. Null when there is none.
         */
        fun parse(text: String): SpotifyLink? {
            val input = text.trim()
            URI.find(input)?.let { return Collection(kindOf(it.groupValues[1]), it.groupValues[2]) }
            WEB.find(input)?.let { return Collection(kindOf(it.groupValues[1]), it.groupValues[2]) }
            SHORT.find(input)?.let { m ->
                val url = m.value
                return Short(if (url.startsWith("http")) url else "https://$url")
            }
            return null
        }

        /** Whether [text] is meant for Spotify at all, even if it isn't a link this can import. */
        fun looksLikeSpotify(text: String): Boolean {
            val t = text.lowercase()
            return "spotify.com" in t || "spotify.link" in t || "spotify.app.link" in t || t.trimStart().startsWith("spotify:")
        }

        internal fun isId(id: String) = ID.matches(id)

        private fun kindOf(path: String) = if (path == "album") Kind.ALBUM else Kind.PLAYLIST
    }
}
