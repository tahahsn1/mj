// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.actions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintPageCheckTest {

    @Test
    fun everyPageIsOpenedWhenTheyAllOpenInTime() {
        val opened = mutableListOf<Int>()
        assertTrue(pagesOpen(5, 1500, { 0L }) { opened += it })
        assertEquals(listOf(0, 1, 2, 3, 4), opened)
    }

    @Test
    fun aBrokenLaterPageMakesTheFileUnprintable() {
        assertFalse(pagesOpen(5, 1500, { 0L }) { if (it == 3) error("broken page") })
    }

    @Test
    fun aBrokenFirstPageMakesTheFileUnprintable() {
        assertFalse(pagesOpen(5, 1500, { 0L }) { if (it == 0) error("broken page") })
    }

    @Test
    fun aDocumentWithoutPagesIsUnprintable() {
        assertFalse(pagesOpen(0, 1500, { 0L }) { })
    }

    @Test
    fun theCheckStopsAtTheTimeLimitAndLetsTheFilePrint() {
        var clock = 0L
        val opened = mutableListOf<Int>()
        val printable = pagesOpen(1000, 1500, { clock }) { index ->
            opened += index
            clock += 500
        }
        assertTrue(printable)
        assertEquals(listOf(0, 1, 2), opened)
    }

    @Test
    fun theFirstPageIsAlwaysCheckedEvenWhenTheLimitIsAlreadyUsedUp() {
        val opened = mutableListOf<Int>()
        assertTrue(pagesOpen(3, 0, { 0L }) { opened += it })
        assertEquals(listOf(0), opened)
    }
}
