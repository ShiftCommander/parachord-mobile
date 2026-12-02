package com.parachord.shared

import com.parachord.shared.model.Track
import com.parachord.shared.playback.PlaybackContext
import com.parachord.shared.playback.QueueManager
import kotlin.test.*
import org.junit.Test

// These are user journeys against the real queue and its observable snapshots.
class QueueBehaviorTest {
    private val tracks = listOf("a", "b", "c", "d").map { Track(it, "Song $it", "Artist") }

    @Test fun startingAnAlbumSeparatesCurrentTrackFromUpcomingTracks() {
        val queue = QueueManager()
        val context = PlaybackContext("album", "Album", "album-1")
        assertEquals(tracks[1], queue.setQueue(tracks, 1, context))
        assertEquals(tracks.drop(2), queue.snapshot.value.upNext)
        assertEquals(context, queue.snapshot.value.playbackContext)
    }

    @Test fun nextAndPreviousPreserveHistoryAndResumeOrder() {
        val queue = QueueManager()
        val first = queue.setQueue(tracks, 0)
        val second = queue.skipNext(first)
        assertEquals(tracks[1], second)
        assertEquals(tracks[0], queue.skipPrevious(second))
        assertEquals(tracks.drop(1), queue.snapshot.value.upNext)
        assertTrue(queue.history.isEmpty())
    }

    @Test fun playNextAndAppendHaveDistinctPositions() {
        val queue = QueueManager()
        queue.setQueue(tracks.take(2), 0)
        queue.addToQueue(listOf(tracks[3]))
        queue.insertNext(listOf(tracks[2]))
        assertEquals(listOf(tracks[2], tracks[1], tracks[3]), queue.snapshot.value.upNext)
    }

    @Test fun tappingAQueuedTrackConsumesThePrecedingQueueEntries() {
        val queue = QueueManager()
        queue.setQueue(tracks, 0)
        assertEquals(tracks[2], queue.playFromQueue(1, tracks[0]))
        assertEquals(listOf(tracks[3]), queue.snapshot.value.upNext)
        assertEquals(listOf(tracks[0]), queue.history)
    }

    @Test fun draggingAndRemovingChangePlaybackOrderWithoutMutatingOldSnapshots() {
        val queue = QueueManager()
        queue.setQueue(tracks, 0)
        val before = queue.snapshot.value
        queue.moveInQueue(2, 0)
        queue.removeFromQueue(1)
        assertEquals(listOf(tracks[3], tracks[2]), queue.snapshot.value.upNext)
        assertEquals(tracks.drop(1), before.upNext)
    }

    @Test fun invalidGesturesLeaveTheQueueAndHistoryIntact() {
        val queue = QueueManager()
        queue.setQueue(tracks, 0)
        val before = queue.snapshot.value
        assertNull(queue.playFromQueue(99, tracks[0]))
        assertNull(queue.setQueue(emptyList(), 0))
        queue.moveInQueue(-1, 1)
        queue.removeFromQueue(99)
        assertEquals(before, queue.snapshot.value)
        assertTrue(queue.history.isEmpty())
    }

    @Test fun disablingShuffleRestoresOnlyTheTracksStillUpcoming() {
        val queue = QueueManager()
        queue.setQueue(tracks, 0)
        assertTrue(queue.toggleShuffle())
        val played = queue.skipNext(tracks[0])
        assertFalse(queue.toggleShuffle())
        assertEquals(tracks.drop(1).filter { it != played }, queue.snapshot.value.upNext)
    }

    @Test fun restorationRebuildsContextHistoryAndShuffleState() {
        val queue = QueueManager()
        val context = PlaybackContext("playlist", "Saved", "p-1")
        queue.restoreState(tracks.drop(2), tracks.take(1), tracks.drop(1), context, true)
        assertEquals(tracks.drop(2), queue.snapshot.value.upNext)
        assertEquals(tracks.take(1), queue.history)
        assertEquals(context, queue.playbackContext)
        assertTrue(queue.snapshot.value.shuffleEnabled)
        assertEquals(tracks[0], queue.skipPrevious(tracks[1]))
        assertEquals(tracks.drop(1), queue.snapshot.value.upNext)
    }

    @Test fun clearingUpcomingTracksKeepsPreviousTrackNavigationAvailable() {
        val queue = QueueManager()
        queue.setQueue(tracks, 0)
        queue.skipNext(tracks[0])
        queue.clearQueue()
        assertTrue(queue.snapshot.value.upNext.isEmpty())
        assertNull(queue.snapshot.value.playbackContext)
        assertEquals(tracks[0], queue.skipPrevious(tracks[1]))
    }

    @Test fun reachingTheEndDoesNotInventAnotherHistoryEntry() {
        val queue = QueueManager()
        queue.setQueue(tracks.take(1), 0)
        assertNull(queue.skipNext(tracks[0]))
        assertNull(queue.skipPrevious(tracks[0]))
        assertTrue(queue.history.isEmpty())
    }
}
