// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.recommend.UploadKind
import java.text.Normalizer

/** A YouTube Music search result being considered for a Spotify song. */
data class MatchCandidate(val track: PlayableItem.YoutubeTrack, val kind: UploadKind = UploadKind.AUDIO)

/**
 * Decides which YouTube Music song is the same recording as a Spotify song,
 * from the title and artists alone (no length: Spotify and YouTube Music
 * often differ by seconds, and a matching length says nothing about a cover).
 *
 * A title is read as three parts:
 * - the **name** ("Kesariya"), which must agree;
 * - **version words** ("Live", "Acoustic", "Remix", "Slowed"…), which must
 *   agree exactly both ways, so "Song (Live)" is never "Song";
 * - everything else in brackets or after " - " ("From \"Brahmastra\"",
 *   "feat. X", "2015 Remaster", "Official Audio"), which is packaging and is
 *   ignored.
 *
 * Then at least one credited artist must be shared. A song with the same
 * name by someone else is a cover, even when YouTube Music files it as
 * official audio (live check: "Hotline Bling" by Drake was answered with a
 * cover by another artist), so it is reported as not found rather than
 * guessed.
 */
object SpotifyMatcher {

    /** A title taken apart; see the class comment. */
    data class Title(val name: String, val versions: Set<String>)

    data class Match(val candidate: MatchCandidate, val score: Double)

    /** Why a near miss isn't the exact song, shown next to it. */
    enum class Difference(val label: String) {
        VERSION("Different version"),
        ARTIST("Different artist"),
        TITLE("Similar title"),
    }

    data class Alternative(val track: PlayableItem.YoutubeTrack, val difference: Difference, val score: Double)

    /**
     * The closest songs to [target] when there's no exact match: same name in
     * another version, the same name by another artist, or a near title by
     * the same artist. Best first, at most [limit]. Karaoke uploads are left
     * out; they're never what anyone wants instead.
     */
    fun alternatives(target: SpotifyTrack, candidates: List<MatchCandidate>, limit: Int = 3): List<Alternative> {
        val want = parseTitle(target.title)
        if (want.name.isEmpty()) return emptyList()
        val wantArtists = target.artists.flatMap(::artistNames).toSet() + featuredIn(target.title)
        return candidates.asSequence().distinctBy { it.track.id }.mapIndexedNotNull { rank, c ->
            val got = parseTitle(c.track.title)
            val karaoke = "karaoke" in got.versions || "karaoke" in normalize(c.track.artist)
            if (karaoke && "karaoke" !in want.versions) return@mapIndexedNotNull null
            val similarity = titleSimilarity(want.name, got.name)
            val artist = artistAgreement(wantArtists, artistNames(c.track.artist) + featuredIn(c.track.title))
            val sameVersion = got.versions == want.versions
            val difference = when {
                similarity >= MIN_TITLE_SIMILARITY && !sameVersion -> Difference.VERSION
                similarity >= MIN_TITLE_SIMILARITY && artist == 0.0 -> Difference.ARTIST
                similarity >= 0.5 && artist > 0 -> Difference.TITLE
                else -> return@mapIndexedNotNull null
            }
            val kindBonus = when (c.kind) { UploadKind.AUDIO -> 0.3; UploadKind.OFFICIAL_VIDEO -> 0.2; UploadKind.USER_VIDEO -> 0.0 }
            val score = similarity * 2 + artist * 1.5 + (if (sameVersion) 0.5 else 0.0) + kindBonus - rank * 0.02
            Alternative(c.track, difference, score)
        }.sortedByDescending { it.score }.take(limit).toList()
    }

    /** Best match for [target] among [candidates] (in search order), or null when none is the same song. */
    fun best(target: SpotifyTrack, candidates: List<MatchCandidate>): Match? {
        val want = parseTitle(target.title)
        if (want.name.isEmpty()) return null
        val wantArtists = target.artists.flatMap(::artistNames).toSet() + featuredIn(target.title)
        val wantAlbum = target.album?.let(::normalize)

        var best: Match? = null
        candidates.forEachIndexed { rank, c ->
            val got = parseTitle(c.track.title)
            if (got.versions != want.versions) return@forEachIndexed
            val similarity = titleSimilarity(want.name, got.name)
            if (similarity < MIN_TITLE_SIMILARITY) return@forEachIndexed
            val gotArtists = artistNames(c.track.artist) + featuredIn(c.track.title)
            val artist = artistAgreement(wantArtists, gotArtists)
            val kindBonus = when (c.kind) { UploadKind.AUDIO -> 0.3; UploadKind.OFFICIAL_VIDEO -> 0.1; UploadKind.USER_VIDEO -> 0.0 }
            val albumBonus = if (wantAlbum != null && wantAlbum.isNotEmpty() && c.track.album?.let(::normalize) == wantAlbum) 0.2 else 0.0
            val score = similarity * 2 + artist + kindBonus + albumBonus - rank * 0.02
            if (artist > 0 && (best == null || score > best!!.score)) best = Match(c, score)
        }
        return best
    }

    /** What to search YouTube Music for: the name and the main artist, without packaging. */
    fun query(target: SpotifyTrack): String {
        val raw = cutPackaging(target.title)
        val versions = parseTitle(target.title).versions.filterNot { it.startsWith("lang:") }
        val artist = target.artists.firstOrNull().orEmpty()
        return listOf(raw.first, versions.joinToString(" "), artist).filter { it.isNotBlank() }.joinToString(" ")
    }

    /** A second, wider query for when the first finds nothing: the name alone, with any version words. */
    fun titleQuery(target: SpotifyTrack): String {
        val raw = cutPackaging(target.title)
        val versions = parseTitle(target.title).versions.filterNot { it.startsWith("lang:") }
        return listOf(raw.first, versions.joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ")
    }

    fun parseTitle(title: String): Title {
        val (name, extras) = cutPackaging(title)
        val versions = HashSet<String>()
        for (extra in extras) {
            val e = " ${normalize(extra)} "
            for ((tag, rx) in VERSION_TAGS) if (rx.containsMatchIn(e)) versions += tag
            LANGUAGE_VERSION.find(e)?.let { versions += "lang:" + it.groupValues[1] }
        }
        // "Originally performed by" is how karaoke and cover uploads name the real artist.
        if (versions.contains("karaoke")) versions.remove("cover")
        return Title(normalize(name), versions)
    }

    /** The title's name, and the bracketed or " - " parts cut from it. */
    private fun cutPackaging(title: String): Pair<String, List<String>> {
        val extras = mutableListOf<String>()
        var t = BRACKETED.replace(title) { m -> extras += m.value.drop(1).dropLast(1); " " }
        // "Song - Live", "Song - From \"Film\"", "Song - 2015 Remaster".
        val dash = DASH_SUFFIX.find(t)
        if (dash != null && dash.range.first > 0) {
            extras += t.substring(dash.range.last + 1)
            t = t.substring(0, dash.range.first)
        }
        FEAT_INLINE.find(t)?.let { m -> extras += m.value; t = t.removeRange(m.range) }
        return t.replace(SPACES, " ").trim() to extras
    }

    /** Names credited with "feat." or "with" in a title. */
    private fun featuredIn(title: String): Set<String> =
        FEATURED.findAll(title).flatMap { artistNames(it.groupValues[1]) }.toSet()

    /** Normalised artist names in a credit line, whole and split ("A & B" gives "a and b", "a", "b"). */
    internal fun artistNames(line: String): Set<String> {
        val whole = normalize(line)
        if (whole.isEmpty()) return emptySet()
        val parts = line.split(ARTIST_SPLIT).map(::normalize).filter { it.isNotEmpty() }
        return (parts + whole).toSet()
    }

    /** 1 when a credit is shared, 0.6 when one is a close spelling of the other, 0 otherwise. */
    internal fun artistAgreement(want: Set<String>, got: Set<String>): Double {
        if (want.isEmpty() || got.isEmpty()) return 0.0
        var best = 0.0
        for (w in want) for (g in got) {
            val wc = w.replace(" ", "")
            val gc = g.replace(" ", "")
            when {
                w == g || wc == gc -> return 1.0
                minOf(wc.length, gc.length) >= 5 && editRatio(wc, gc) >= 0.85 -> best = maxOf(best, 0.6)
            }
        }
        return best
    }

    /** 1 for the same name; otherwise how close two names are (word overlap or spelling). */
    internal fun titleSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val ac = a.replace(" ", "")
        val bc = b.replace(" ", "")
        if (ac == bc) return 1.0
        val aw = a.split(' ').toSet()
        val bw = b.split(' ').toSet()
        val dice = 2.0 * (aw intersect bw).size / (aw.size + bw.size)
        val spelling = if (minOf(ac.length, bc.length) >= 4) editRatio(ac, bc) else 0.0
        return maxOf(dice, spelling).coerceAtMost(0.99)
    }

    /** Lower case letters and digits in any script, accents dropped, "&" read as "and". */
    internal fun normalize(s: String): String {
        var t = Normalizer.normalize(s, Normalizer.Form.NFKD).replace(MARKS, "")
        t = t.lowercase().replace("&", " and ").replace(APOSTROPHES, "")
        return t.replace(NON_WORD, " ").replace(SPACES, " ").trim()
    }

    private fun editRatio(a: String, b: String): Double {
        val n = maxOf(a.length, b.length)
        if (n == 0) return 1.0
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return 1.0 - prev[b.length].toDouble() / n
    }

    private const val MIN_TITLE_SIMILARITY = 0.85

    private fun word(vararg forms: String) = Regex(" (?:" + forms.joinToString("|") + ") ")

    /** Words that mean a different recording. Checked on the normalised packaging only. */
    private val VERSION_TAGS: List<Pair<String, Regex>> = listOf(
        "remix" to word("remix", "remixed", "rmx", "bootleg", "flip", "vip mix", "club mix", "dub mix", "mashup", "medley"),
        "live" to word("live", "live at", "live from", "en vivo", "concert", "session", "sessions"),
        "acoustic" to word("acoustic", "acoustic version", "stripped"),
        "unplugged" to word("unplugged"),
        "instrumental" to word("instrumental", "karaoke instrumental", "backing track"),
        "karaoke" to word("karaoke", "originally performed", "in the style of", "made popular by", "made famous by"),
        "cover" to word("cover", "covered by", "tribute"),
        "slowed" to word("slowed", "slowed and reverb", "reverb", "slowed reverb"),
        "sped up" to word("sped up", "speed up", "nightcore"),
        "8d" to word("8d", "8d audio"),
        "lofi" to word("lofi", "lo fi"),
        "extended" to word("extended", "extended mix", "extended version"),
        "demo" to word("demo"),
        "reprise" to word("reprise"),
        "piano" to word("piano version", "piano"),
        "orchestral" to word("orchestral", "symphonic"),
        "a cappella" to word("a cappella", "acapella", "acappella"),
        "female" to word("female version", "female"),
        "unreleased" to word("unreleased"),
    )

    private val LANGUAGE_VERSION = Regex(" (hindi|tamil|telugu|kannada|malayalam|punjabi|bengali|marathi|gujarati|english|spanish|korean|japanese) version ")

    // Every bracket escaped: Android's regex engine (ICU) rejects a bare "}" or "]" that the JVM accepts.
    private val BRACKETED = Regex("""\([^()]*\)|\[[^\[\]]*\]|\{[^{}]*\}""")
    private val DASH_SUFFIX = Regex("""\s[-–—]\s""")
    private val FEAT_INLINE = Regex("""\s(?:feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
    // "with" only opening a bracket ("(with Justin Bieber)"), never inside a name like "Dancing With A Stranger".
    private val FEATURED = Regex("""(?:\bfeat\.?|\bft\.?|\bfeaturing|(?<=[(\[])with)\s+([^()\[\]–—]+)""", RegexOption.IGNORE_CASE)
    private val ARTIST_SPLIT = Regex("""\s*(?:,|&|\band\b|\bx\b|×|/|;|\bfeat\.?|\bft\.?|\bwith\b)\s*""", RegexOption.IGNORE_CASE)
    // Latin accents only: Indic vowel signs are combining marks too, and are part of the word.
    private val MARKS = Regex("""[\u0300-\u036f]+""")
    private val APOSTROPHES = Regex("""['’‘`]""")
    private val NON_WORD = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val SPACES = Regex("""\s+""")
}
