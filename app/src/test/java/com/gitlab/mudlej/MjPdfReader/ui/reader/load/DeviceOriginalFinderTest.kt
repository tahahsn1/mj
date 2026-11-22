// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.load

import com.gitlab.mudlej.MjPdfReader.core.io.DocumentIdentities
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DeviceOriginalFinderTest {
    @get:Rule val folder = TemporaryFolder()

    private val identities = mutableMapOf<String, String>()
    private val copies = mutableSetOf<String>()
    private val asked = mutableListOf<Long>()
    private var indexed = listOf<String>()

    private val finder = DeviceOriginalFinder(
        pdfPathsOfSize = { size -> asked += size; indexed },
        isCopy = { it.path in copies },
        identityOf = { file -> identities[file.path]?.let { DocumentIdentities(it, "legacy-$it") } },
    )

    @Test
    fun findsTheIndexedFileWithTheSameSizeAndContent() {
        val original = file("book.pdf", 40, hash = "h2-book")
        indexed = listOf(original.path)

        assertEquals(original, finder.find("h2-book", 40))
        assertEquals(listOf(40L), asked)
    }

    @Test
    fun matchesTheLegacyIdentityToo() {
        val original = file("book.pdf", 40, hash = "h2-book")
        indexed = listOf(original.path)

        assertEquals(original, finder.find("legacy-h2-book", 40))
    }

    @Test
    fun skipsAFileOfTheSameSizeWithOtherContent() {
        val other = file("other.pdf", 40, hash = "h2-other")
        val original = file("book.pdf", 40, hash = "h2-book")
        indexed = listOf(other.path, original.path)

        assertEquals(original, finder.find("h2-book", 40))
    }

    @Test
    fun findsNothingWhenOnlyOtherContentHasThatSize() {
        indexed = listOf(file("other.pdf", 40, hash = "h2-other").path)

        assertNull(finder.find("h2-book", 40))
    }

    @Test
    fun skipsTheAppsOwnCopies() {
        val copy = file("copy.pdf", 40, hash = "h2-book")
        copies += copy.path
        indexed = listOf(copy.path)

        assertNull(finder.find("h2-book", 40))
    }

    @Test
    fun skipsAnIndexedFileThatIsGoneOrChangedSize() {
        val grown = file("grown.pdf", 55, hash = "h2-book")
        indexed = listOf(File(folder.root, "gone.pdf").path, grown.path)

        assertNull(finder.find("h2-book", 40))
    }

    @Test
    fun doesNotSearchWithoutAKnownSize() {
        indexed = listOf(file("book.pdf", 40, hash = "h2-book").path)

        assertNull(finder.find("h2-book", null))
        assertNull(finder.find("h2-book", 0))
        assertEquals(emptyList<Long>(), asked)
    }

    private fun file(name: String, size: Int, hash: String): File =
        folder.newFile(name).also {
            it.writeBytes(ByteArray(size))
            identities[it.path] = hash
        }
}
