package com.parachord.shared

import com.parachord.shared.sync.*
import kotlin.test.*
import org.junit.Test

// Mirror the Desktop input/output contracts through real Kotlin identity and
// merge code. Inputs describe remote/local edits, not implementation details.
class SyncBehaviorTest {
    @Test fun concurrentAddsComposeAndDeliberateDeletionWins() {
        assertEquals(listOf("a", "d", "c"), PlaylistMerge.merge(listOf("a", "b"), listOf(
            PlaylistMergeCopy("desktop", listOf("a", "c"), 1),
            PlaylistMergeCopy("android", listOf("b", "a", "d"), 2))))
    }

    @Test fun unchangedCopiesPreserveTheBaseline() {
        assertEquals(listOf("a", "b"), PlaylistMerge.merge(listOf("a", "b"), listOf(
            PlaylistMergeCopy("remote", listOf("a", "b"), 99))))
    }

    @Test fun equalTimestampsKeepTheFirstEditedOrderAndDeduplicateAdds() {
        assertEquals(listOf("b", "a", "c", "d"), PlaylistMerge.merge(listOf("a", "b"), listOf(
            PlaylistMergeCopy("first", listOf("b", "a", "c", "c"), 1),
            PlaylistMergeCopy("second", listOf("a", "b", "d"), 1))))
    }

    @Test fun enrichmentAcrossProvidersDoesNotBecomeAFalseDeletion() {
        val raw = trackKeysOf(null, null, "Artist", "Song")
        val (base, spotify, local) = unifyTrackKeys(listOf(listOf(raw),
            listOf(trackKeysOf("USAAA0000001", null, "Artist", "Song")),
            listOf(raw, trackKeysOf(null, null, "Other", "New"))))
        assertEquals(listOf("isrc-USAAA0000001", "norm-other|new"), PlaylistMerge.merge(base, listOf(
            PlaylistMergeCopy("spotify", spotify, 1), PlaylistMergeCopy("local", local, 2))))
    }

    @Test fun distinctRecordingsWithTheSameTitleDoNotCollapseViaNorm() {
        val lists = listOf(listOf(trackKeysOf("USAAA0000001", null, "Artist", "Song")),
            listOf(trackKeysOf("USAAA0000002", null, "Artist", "Song")),
            listOf(trackKeysOf(null, null, "Artist", "Song")))
        assertEquals(listOf(listOf("isrc-USAAA0000001"), listOf("isrc-USAAA0000002"), listOf("norm-artist|song")), unifyTrackKeys(lists))
    }

    @Test fun remastersUnifyWhileLiveRecordingsStaySeparate() {
        assertEquals("song", normalizeTitleForKey("Song (2011 Remastered)"))
        assertEquals("song (live)", normalizeTitleForKey("Song (Live)"))
        assertEquals(TrackKeys("USAAA0000001", "id", "artist|song"),
            trackKeysOf(" usaaa0000001 ", " ID ", " Artist ", " Song "))
    }
}
