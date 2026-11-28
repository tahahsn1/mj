// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.text_mode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextModeTextPresenceTest {

    @Test
    fun aDocumentWithoutCharactersHasNoText() {
        val asked = ArrayList<Int>()
        assertEquals(false, TextModeTextPresence.hasText(40) { pageNumber -> asked.add(pageNumber); 0 })
        assertEquals(DocumentTextProfileBuilder.SAMPLE_PAGE_LIMIT, asked.size)
        assertEquals(1, asked.first())
        assertEquals(40, asked.last())
    }

    @Test
    fun theFirstPageWithCharactersEndsTheCheck() {
        val asked = ArrayList<Int>()
        assertEquals(true, TextModeTextPresence.hasText(500) { pageNumber -> asked.add(pageNumber); if (asked.size == 3) 12 else 0 })
        assertEquals(3, asked.size)
    }

    @Test
    fun aShortDocumentChecksEveryPage() {
        val asked = ArrayList<Int>()
        assertEquals(true, TextModeTextPresence.hasText(5) { pageNumber -> asked.add(pageNumber); if (pageNumber == 5) 1 else 0 })
        assertEquals(listOf(1, 2, 3, 4, 5), asked)
    }

    @Test
    fun anUnreadablePageWithoutTextElsewhereLeavesTheAnswerOpen() {
        assertNull(TextModeTextPresence.hasText(3) { pageNumber -> if (pageNumber == 2) null else 0 })
        assertEquals(true, TextModeTextPresence.hasText(3) { pageNumber -> if (pageNumber == 2) null else 4 })
    }

    @Test
    fun anEmptyDocumentLeavesTheAnswerOpen() {
        assertNull(TextModeTextPresence.hasText(0) { 0 })
    }
}
