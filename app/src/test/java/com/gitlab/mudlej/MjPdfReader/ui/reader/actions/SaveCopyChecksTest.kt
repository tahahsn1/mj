// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class SaveCopyChecksTest {

    @Test
    fun aFailedCopyRemovesOnlyADestinationThatWasEmptyBeforeTheWrite() {
        assertTrue(shouldRemoveFailedCopy(0L))
        assertFalse(shouldRemoveFailedCopy(1_024L))
        assertFalse(shouldRemoveFailedCopy(null))
    }

    @Test
    fun aCopyIsCompleteOnlyWhenTheWrittenSizeIsKnownAndMatches() {
        assertTrue(isCompleteCopy(2_048L, 2_048L))
        assertFalse(isCompleteCopy(2_048L, 1_024L))
        assertFalse(isCompleteCopy(2_048L, null))
    }

    @Test
    fun countingBytesReadsTheWholeStreamPastOneBuffer() {
        val size = DEFAULT_BUFFER_SIZE * 3 + 17
        assertEquals(size.toLong(), countBytes(ByteArrayInputStream(ByteArray(size))))
        assertEquals(0L, countBytes(ByteArrayInputStream(ByteArray(0))))
    }
}
