package com.parachord.shared

import com.parachord.shared.resolver.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*
import org.junit.Test

// Feed real match scoring into source selection, including the wrong-artist
// regression that otherwise selects the higher-priority service's wrong song.
class ResolverBehaviorTest {
    private fun source(id: String, confidence: Double?) =
        ResolvedSource(url = "https://music.example/$id", sourceType = "stream", resolver = id, confidence = confidence)

    @Test fun wrongArtistIsFilteredBeforeResolverPriority() = runBlocking {
        val scoring = ResolverScoring({ listOf("applemusic", "localfiles") }, { emptyList() })
        val wrong = source("applemusic", scoreConfidence("Song", "Artist", "Song", "Other"))
        val correct = source("localfiles", scoreConfidence("Song", "Artist", "Song", "Artist"))
        assertEquals(correct, scoring.selectBest(listOf(wrong, correct)))
    }

    @Test fun resolverPriorityWinsOverConfidenceAfterTheFloor() = runBlocking {
        val scoring = ResolverScoring({ listOf("spotify", "soundcloud") }, { emptyList() })
        val preferred = source("spotify", 0.7)
        assertEquals(preferred, scoring.selectBest(listOf(source("soundcloud", 0.99), preferred)))
    }

    @Test fun disabledAndBelowFloorSourcesCannotWinEvenWhenPreferred() = runBlocking {
        val scoring = ResolverScoring({ listOf("spotify", "applemusic", "localfiles") }, { listOf("applemusic", "localfiles") })
        val valid = source("localfiles", 0.6)
        assertEquals(listOf(valid), scoring.selectRanked(listOf(source("spotify", 1.0), source("applemusic", 0.59), valid), "applemusic"))
    }

    @Test fun confidenceBreaksTiesAndAnActivePreferenceOverridesOrder() = runBlocking {
        val scoring = ResolverScoring({ listOf("spotify", "localfiles") }, { emptyList() })
        val best = source("spotify", 0.99)
        val local = source("localfiles", 0.8)
        assertEquals(listOf(local, best, source("spotify", 0.8)),
            scoring.selectRanked(listOf(source("spotify", 0.8), local, best), "localfiles"))
    }

    @Test fun unresolvedAndEmptyResultsStayUnresolved() = runBlocking {
        val scoring = ResolverScoring({ emptyList() }, { emptyList() })
        assertNull(scoring.selectBest(emptyList()))
        assertNull(scoring.selectBest(listOf(source("spotify", null), source("localfiles", 0.5))))
        assertEquals(0.5, scoreConfidence("", "", "", ""))
    }

    @Test fun recordingIdentitySkipsInvalidAndExplicitlyUnmatchedSources() {
        val sources = listOf(source("spotify", 0.9).copy(isrc = "bad"),
            source("applemusic", 0.5).copy(isrc = "USAAA0000001", noMatch = true),
            source("localfiles", 0.9).copy(isrc = " usaaa0000002 "))
        assertEquals("USAAA0000002", pickTrackIsrc(null, sources))
        assertEquals("USAAA0000003", pickTrackIsrc("usaaa0000003", sources))
    }
}
