// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.recommend.UploadKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyMatcherTest {

    private fun c(id: String, title: String, artist: String, kind: UploadKind = UploadKind.AUDIO, album: String? = null) =
        MatchCandidate(PlayableItem.YoutubeTrack(id, title, artist, album, null, 0L), kind)

    private fun sp(title: String, vararg artists: String, album: String? = null) = SpotifyTrack(title, artists.toList(), album)

    private fun pick(target: SpotifyTrack, vararg candidates: MatchCandidate) = SpotifyMatcher.best(target, candidates.toList())?.candidate?.track?.id

    // Real top results of YouTube Music's Songs search (3 Nov 2026).
    @Test fun `official song wins over live, karaoke and other artists`() {
        val results = arrayOf(
            c("live", "Training Season (Live from the Royal Albert Hall)", "Dua Lipa"),
            c("karaoke", "Training Season (Originally Performed by Dua Lipa) (Karaoke Version)", "karaoke SESH"),
            c("real", "Training Season", "Dua Lipa", album = "Radical Optimism"),
            c("other", "TRAINING SEASON", "FAST BASSTON & BASSTON"),
        )
        assertEquals("real", pick(sp("Training Season", "Dua Lipa"), *results))
        assertEquals("live", pick(sp("Training Season - Live from the Royal Albert Hall", "Dua Lipa"), *results))
    }

    @Test fun `featured artist in the title is packaging`() {
        assertEquals(
            "a",
            pick(
                sp("Beauty And A Beat", "Justin Bieber", "Nicki Minaj"),
                c("a", "Beauty And A Beat (feat. Nicki Minaj)", "Justin Bieber"),
                c("b", "Beauty And A Beat (Shortened) [Originally Performed by Justin Bieber & Nicki Minaj] (Piano Karaoke Version)", "Sing2Piano"),
                c("c", "Beauty And A Beat - TECHNO", "DAXTX"),
            ),
        )
        assertEquals("x", pick(sp("Global Warming (feat. Sensato)", "Pitbull", "Sensato"), c("x", "Global Warming", "Pitbull")))
    }

    @Test fun `film name, remaster and radio edit don't change the song`() {
        assertEquals("k", pick(sp("Kesariya (From \"Brahmastra\")", "Pritam", "Arijit Singh", "Amitabh Bhattacharya"), c("k", "Kesariya (From \"Brahmastra\")", "Arijit Singh")))
        assertEquals("k", pick(sp("Kesariya", "Arijit Singh"), c("k", "Kesariya (From \"Brahmastra\")", "Arijit Singh & Pritam")))
        assertEquals("h", pick(sp("Here Comes The Sun - Remastered 2009", "The Beatles"), c("h", "Here Comes The Sun (2019 Mix)", "The Beatles")))
        assertEquals("r", pick(sp("Levitating - Radio Edit", "Dua Lipa"), c("r", "Levitating", "Dua Lipa")))
    }

    @Test fun `different versions never match each other`() {
        listOf("Song (Remix)", "Song - Acoustic", "Song (Slowed + Reverb)", "Song (Sped Up)", "Song (Lofi)", "Song (Instrumental)", "Song (Hindi Version)", "Song (Unplugged)")
            .forEach { assertNull(it, pick(sp("Song", "Artist"), c("v", it, "Artist"))) }
        assertNull(pick(sp("Song - Acoustic", "Artist"), c("o", "Song", "Artist")))
        assertEquals("rm", pick(sp("Song - Remix", "Artist"), c("o", "Song", "Artist"), c("rm", "Song (Remix)", "Artist")))
    }

    @Test fun `a word like live inside the name is not a version`() {
        assertEquals("l", pick(sp("Live Your Life", "T.I.", "Rihanna"), c("l", "Live Your Life (feat. Rihanna)", "T.I.")))
    }

    @Test fun `similar names that are different songs are refused`() {
        assertNull(pick(sp("Lover", "Taylor Swift"), c("x", "Lovers", "Taylor Swift")))
        assertNull(pick(sp("Closer", "The Chainsmokers"), c("x", "Closer To You", "The Chainsmokers")))
    }

    @Test fun `small spelling differences still match`() {
        assertEquals("m", pick(sp("Pehle Bhi Main", "Vishal Mishra"), c("m", "Pehle Bhi Mein", "Vishal Mishra")))
        assertEquals("s", pick(sp("Shayad", "Arijit Singh"), c("s", "Shayad", "Arijit Singh")))
        assertEquals("b", pick(sp("Beyoncé", "Artist"), c("b", "Beyonce", "Artist")))
        assertEquals("d", pick(sp("Don't Start Now", "Dua Lipa"), c("d", "Dont Start Now", "Dua Lipa")))
    }

    @Test fun `artist must be shared, with hyphen and ampersand spellings`() {
        assertEquals("s", pick(sp("Breathless", "Shankar-Ehsaan-Loy"), c("s", "Breathless", "Shankar Ehsaan Loy")))
        assertEquals("a", pick(sp("Apna Bana Le", "Sachin-Jigar", "Arijit Singh"), c("a", "Apna Bana Le", "Arijit Singh & Sachin-Jigar")))
        assertEquals("x", pick(sp("Hello", "Adele"), c("y", "Hello", "Lionel Richie", UploadKind.OFFICIAL_VIDEO), c("x", "Hello", "Adele")))
    }

    @Test fun `same name by someone else is a cover, even as official audio`() {
        // Live check, 3 Nov 2026: these were the top answers for Drake's songs.
        assertNull(pick(sp("Hotline Bling", "Drake"), c("cover", "Hotline Bling", "Hamid Sefat")))
        assertNull(pick(sp("One Dance", "Drake", "Wizkid", "Kyla"), c("cover", "one dance", "Axleh & Shiloh Dynasty")))
        assertEquals("real", pick(sp("One Dance", "Drake", "Wizkid", "Kyla"), c("cover", "one dance", "Axleh"), c("real", "One Dance (feat. Wizkid & Kyla)", "Drake")))
    }

    @Test fun `official audio beats the video and the album breaks ties`() {
        assertEquals("audio", pick(sp("Song", "Artist"), c("video", "Song", "Artist", UploadKind.OFFICIAL_VIDEO), c("audio", "Song", "Artist")))
        assertEquals(
            "b",
            pick(sp("Song", "Artist", album = "Second"), c("a", "Song", "Artist", album = "First"), c("b", "Song", "Artist", album = "Second")),
        )
    }

    @Test fun `non latin titles are kept intact`() {
        assertEquals("h", pick(sp("तुम ही हो", "Arijit Singh"), c("h", "तुम ही हो", "Arijit Singh")))
        assertTrue(SpotifyMatcher.normalize("तुम ही हो").isNotBlank())
        assertEquals("तुम ही हो", SpotifyMatcher.normalize("तुम ही हो"))
    }

    @Test fun `queries drop packaging but keep the version`() {
        assertEquals("Kesariya Pritam", SpotifyMatcher.query(sp("Kesariya (From \"Brahmastra\")", "Pritam", "Arijit Singh")))
        assertEquals("Song live Artist", SpotifyMatcher.query(sp("Song - Live at Wembley", "Artist")))
        assertEquals("Global Warming Pitbull", SpotifyMatcher.query(sp("Global Warming (feat. Sensato)", "Pitbull")))
        assertEquals("Song remix", SpotifyMatcher.titleQuery(sp("Song (Remix)", "Artist")))
    }

    // Real misses from the live check, 3 Nov 2026: the remix isn't on YouTube Music, the original is.
    @Test fun `closest alternatives are the other version, then same name by another artist`() {
        val target = sp("Rain Over Me (feat. Marc Anthony) - Benny Benassi Remix", "Pitbull", "Marc Anthony", "Benny Benassi")
        val results = listOf(
            c("orig", "Rain Over Me (feat. Marc Anthony)", "Pitbull"),
            c("karaoke", "Rain Over Me (Made Popular By Pitbull ft. Marc Anthony) [Vocal Version]", "Party Tyme Karaoke"),
            c("night", "Rain Over Me (Nightcore)", "Nightcore Baby"),
            c("cover", "Rain Over Me", "The Kingston"),
            c("other", "Time of Our Lives", "Pitbull & Ne-Yo"),
        )
        assertNull(SpotifyMatcher.best(target, results))
        val alts = SpotifyMatcher.alternatives(target, results)
        assertEquals("orig", alts.first().track.id)
        assertEquals(SpotifyMatcher.Difference.VERSION, alts.first().difference)
        assertTrue(alts.none { it.track.id == "karaoke" || it.track.id == "other" })
        assertTrue(alts.size <= 3)
    }

    @Test fun `a cover is offered as an alternative, marked as another artist`() {
        val alts = SpotifyMatcher.alternatives(sp("Hotline Bling", "Drake"), listOf(c("cover", "Hotline Bling", "Hamid Sefat")))
        assertEquals(SpotifyMatcher.Difference.ARTIST, alts.single().difference)
        assertTrue(SpotifyMatcher.alternatives(sp("Hotline Bling", "Drake"), listOf(c("x", "Totally Different", "Someone"))).isEmpty())
    }

    @Test fun `nothing to choose from is no match`() {
        assertNull(SpotifyMatcher.best(sp("Song", "Artist"), emptyList()))
        assertNull(SpotifyMatcher.best(sp("   ", "Artist"), listOf(c("x", "Song", "Artist"))))
    }
}
