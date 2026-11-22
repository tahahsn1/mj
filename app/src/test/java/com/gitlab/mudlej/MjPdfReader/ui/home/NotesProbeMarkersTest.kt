// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NotesProbeMarkersTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun aProbeStillMarkedIsReportedToTheNextProcess() {
        val directory = files.newFolder("markers")
        val first = NotesProbeMarkers(directory)
        first.enter(0, "file:///books/a%20b.pdf", FileStamp(40, 9_000))
        first.enter(1, "file:///books/done.pdf", FileStamp(7, 1_000))
        first.exit(1)
        first.enter(1, "file:///books/second.pdf", FileStamp(3, 2_000))

        val killed = NotesProbeMarkers(directory).killed()

        assertEquals(
            setOf("file:///books/a%20b.pdf" to FileStamp(40, 9_000), "file:///books/second.pdf" to FileStamp(3, 2_000)),
            killed.toSet(),
        )
    }

    @Test fun closedMarksKeepWhatIsStillRunningAndCanBeUsedAgain() {
        val directory = files.newFolder("markers")
        val markers = NotesProbeMarkers(directory)
        markers.enter(0, "file:///books/done.pdf", FileStamp(1, 1))
        markers.exit(0)
        markers.enter(1, "file:///books/running.pdf", FileStamp(2, 2))

        markers.close()
        markers.exit(1)
        markers.close()
        markers.enter(0, "file:///books/next.pdf", FileStamp(3, 3))

        assertEquals(
            setOf("file:///books/running.pdf" to FileStamp(2, 2), "file:///books/next.pdf" to FileStamp(3, 3)),
            NotesProbeMarkers(directory).killed().toSet(),
        )
    }

    @Test fun finishedProbesAndAReadReportLeaveNothingBehind() {
        val directory = files.newFolder("markers")
        val markers = NotesProbeMarkers(directory)
        markers.enter(0, "file:///books/long-name-first.pdf", FileStamp(1, 1))
        markers.enter(0, "file:///b.pdf", FileStamp(2, 2))
        assertEquals(listOf("file:///b.pdf" to FileStamp(2, 2)), NotesProbeMarkers(directory).killed())
        assertTrue(NotesProbeMarkers(directory).killed().isEmpty())

        markers.exit(0)
        val again = NotesProbeMarkers(directory)
        again.enter(0, "file:///c.pdf", FileStamp(3, 3))
        again.exit(0)
        assertTrue(NotesProbeMarkers(directory).killed().isEmpty())
        assertTrue(NotesProbeMarkers(files.root.resolve("absent")).killed().isEmpty())
    }
}
