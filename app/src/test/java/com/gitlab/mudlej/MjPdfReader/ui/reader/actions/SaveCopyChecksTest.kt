// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files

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
    fun aWriteThatFailsPartwayPutsBackTheFileItReplaced() {
        val folder = Files.createTempDirectory("save-copy").toFile()
        try {
            val destination = File(folder, "destination.pdf").apply { writeBytes(ByteArray(3_000) { 7 }) }
            val previous = File(folder, "previous.pdf").apply { writeBytes(destination.readBytes()) }
            val content = File(folder, "content.pdf").apply { writeBytes(ByteArray(DEFAULT_BUFFER_SIZE * 2) { 1 }) }
            var opens = 0

            val saved = rewriteRestoringOnFailure(
                content = content,
                previous = previous,
                openOutput = {
                    opens++
                    if (opens == 1) FailingAfter(destination, DEFAULT_BUFFER_SIZE) else FileOutputStream(destination)
                },
                isComplete = { true },
            )

            assertFalse(saved)
            assertArrayEquals(previous.readBytes(), destination.readBytes())
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun anIncompleteWriteWithNothingToPutBackReportsFailure() {
        val folder = Files.createTempDirectory("save-copy").toFile()
        try {
            val destination = File(folder, "destination.pdf")
            val content = File(folder, "content.pdf").apply { writeBytes(ByteArray(64) { 1 }) }

            val saved = rewriteRestoringOnFailure(
                content = content,
                previous = null,
                openOutput = { FileOutputStream(destination) },
                isComplete = { false },
            )

            assertFalse(saved)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun aCompleteWriteKeepsTheNewContents() {
        val folder = Files.createTempDirectory("save-copy").toFile()
        try {
            val destination = File(folder, "destination.pdf").apply { writeBytes(ByteArray(10) { 7 }) }
            val previous = File(folder, "previous.pdf").apply { writeBytes(destination.readBytes()) }
            val content = File(folder, "content.pdf").apply { writeBytes(ByteArray(64) { 1 }) }

            val saved = rewriteRestoringOnFailure(
                content = content,
                previous = previous,
                openOutput = { FileOutputStream(destination) },
                isComplete = { destination.length() == content.length() },
            )

            assertTrue(saved)
            assertArrayEquals(content.readBytes(), destination.readBytes())
        } finally {
            folder.deleteRecursively()
        }
    }

    private class FailingAfter(file: File, private val limit: Int) : FileOutputStream(file) {
        private var written = 0

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (written + len > limit) {
                throw IOException("The storage provider stopped accepting data")
            }
            super.write(b, off, len)
            written += len
        }
    }

    @Test
    fun countingBytesReadsTheWholeStreamPastOneBuffer() {
        val size = DEFAULT_BUFFER_SIZE * 3 + 17
        assertEquals(size.toLong(), countBytes(ByteArrayInputStream(ByteArray(size))))
        assertEquals(0L, countBytes(ByteArrayInputStream(ByteArray(0))))
    }
}
