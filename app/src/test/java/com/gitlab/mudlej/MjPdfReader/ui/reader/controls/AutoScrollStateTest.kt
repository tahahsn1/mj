// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.reader.controls

import org.junit.Assert.*
import org.junit.Test

class AutoScrollStateTest {
    @Test fun minimumSpeedCannotDecrease() {
        val state = state()
        state.setScrollBy(state.changedSpeed(false))
        assertEquals(1, state.speed)
        assertEquals(-0.1, state.scrollBy, 0.0)
    }

    @Test fun tenIncreasesDisplayElevenDespiteFloatingPointDrift() {
        val state = state()
        repeat(10) { state.setScrollBy(state.changedSpeed(true)) }
        assertEquals(11, state.speed)
        assertEquals(-1.1, state.scrollBy, 0.00000001)
    }

    @Test fun reversingDirectionKeepsTheSpeed() {
        val state = state()
        state.setScrollBy(-0.7)
        state.reverse()
        assertEquals(7, state.speed)
        assertEquals(0.7, state.scrollBy, 0.0)
    }

    @Test fun documentBoundariesStopOnlyTheMatchingDirection() {
        val state = state()
        assertFalse(state.shouldContinue(1f))
        assertTrue(state.shouldContinue(0f))
        assertTrue(state.shouldContinue(0.999f))
        state.reverse()
        assertFalse(state.shouldContinue(0f))
        assertTrue(state.shouldContinue(1f))
        assertTrue(state.shouldContinue(0.001f))
    }

    @Test fun secondPointerKeepsScrollingPausedUntilTheLastPointerLeaves() {
        val state = state()
        assertTrue(state.pointerDown(1, true))
        assertTrue(state.pausedByInteraction)
        assertTrue(state.pointerDown(2, true))
        assertFalse(state.pointerUp(1, true))
        assertTrue(state.pausedByInteraction)
        assertTrue(state.pointerUp(0, true))
        assertFalse(state.pausedByInteraction)
        assertFalse(state.pointerUp(0, true))
    }

    @Test fun stoppingDuringInteractionPreventsResuming() {
        val state = state()
        state.pointerDown(1, true)
        state.stop()
        assertFalse(state.pointerUp(0, false))
        assertFalse(state.pausedByInteraction)
        assertFalse(state.pointerDown(1, false))
    }

    @Test fun twoSecondFrameGapIsCappedAtOneTenthOfASecond() {
        var now = 1_000_000_000L
        val state = AutoScrollState { now }
        state.setScrollBy(-0.1)
        assertNull(state.frameDistance())
        now += 2_000_000_000L
        assertEquals(-0.5f, state.frameDistance()!!, 0.000001f)
        now += 20_000_000L
        assertEquals(-0.1f, state.frameDistance()!!, 0.000001f)
        state.resetFrame()
        now += 2_000_000_000L
        assertNull(state.frameDistance())
    }

    @Test fun aPageWithRoomToScrollKeepsScrolling() {
        val paged = PagedAutoScroll()
        repeat(50) {
            assertEquals(PagedAutoScroll.Step.SCROLL, paged.advance(-30f, canScroll = true, viewLength = 100, shortestRest = 10))
        }
    }

    @Test fun aPageThatFitsTheViewRestsForOneViewLengthThenTurns() {
        val paged = PagedAutoScroll()
        assertEquals(PagedAutoScroll.Step.WAIT, paged.advance(-40f, canScroll = false, viewLength = 100, shortestRest = 10))
        assertEquals(PagedAutoScroll.Step.WAIT, paged.advance(-40f, canScroll = false, viewLength = 100, shortestRest = 10))
        assertEquals(PagedAutoScroll.Step.TURN, paged.advance(-40f, canScroll = false, viewLength = 100, shortestRest = 10))
        assertEquals(
            "the next page starts its own rest",
            PagedAutoScroll.Step.WAIT, paged.advance(-40f, canScroll = false, viewLength = 100, shortestRest = 10),
        )
    }

    @Test fun aPageScrolledToItsEndRestsOnlyBriefly() {
        val paged = PagedAutoScroll()
        repeat(5) { paged.advance(-30f, canScroll = true, viewLength = 100, shortestRest = 10) }
        assertEquals(
            "after scrolling more than a view length, only the shortest rest is left",
            PagedAutoScroll.Step.WAIT, paged.advance(-6f, canScroll = false, viewLength = 100, shortestRest = 10),
        )
        assertEquals(PagedAutoScroll.Step.TURN, paged.advance(-6f, canScroll = false, viewLength = 100, shortestRest = 10))
    }

    @Test fun aShortScrollLeavesTheRestOfTheViewLengthToRest() {
        val paged = PagedAutoScroll()
        paged.advance(-30f, canScroll = true, viewLength = 100, shortestRest = 10)
        assertEquals(PagedAutoScroll.Step.WAIT, paged.advance(-40f, canScroll = false, viewLength = 100, shortestRest = 10))
        assertEquals(PagedAutoScroll.Step.TURN, paged.advance(-40f, canScroll = false, viewLength = 100, shortestRest = 10))
    }

    @Test fun reverseTravelCountsTowardsTheRest() {
        val paged = PagedAutoScroll()
        assertEquals(PagedAutoScroll.Step.WAIT, paged.advance(60f, canScroll = false, viewLength = 100, shortestRest = 10))
        assertEquals(PagedAutoScroll.Step.TURN, paged.advance(60f, canScroll = false, viewLength = 100, shortestRest = 10))
    }

    @Test fun aTallPageScrollsFromItsTopToItsBottom() {
        val range = PageScrollRange.of(pageStart = 0f, pageLength = 2000f, viewLength = 800f, contentLength = 2000f)
        assertEquals(0f, range.start, 0f)
        assertEquals(1200f, range.end, 0f)
        assertTrue(range.canScroll(position = 600f, forward = true))
        assertFalse("the page bottom is reached", range.canScroll(position = 1200f, forward = true))
        assertFalse("the page top is reached", range.canScroll(position = 0f, forward = false))
        assertEquals("a step must stop at the page bottom", 1200f, range.advance(position = 1190f, distance = -30f), 0f)
        assertEquals("a reverse step must stop at the page top", 0f, range.advance(position = 10f, distance = 30f), 0f)
    }

    @Test fun aShortPageAmongTallerOnesStaysCenteredAndDoesNotScroll() {
        val range = PageScrollRange.of(pageStart = 750f, pageLength = 500f, viewLength = 800f, contentLength = 2000f)
        assertEquals("the short page must sit in the middle of the view", 600f, range.start, 0f)
        assertEquals(600f, range.end, 0f)
        assertFalse(range.canScroll(position = 600f, forward = true))
        assertFalse(range.canScroll(position = 600f, forward = false))
        assertTrue("a view left above the page must scroll down to it", range.canScroll(position = 0f, forward = true))
    }

    @Test fun aMediumPageAmongTallerOnesScrollsOnlyThroughItself() {
        val range = PageScrollRange.of(pageStart = 500f, pageLength = 1000f, viewLength = 800f, contentLength = 2000f)
        assertEquals(500f, range.start, 0f)
        assertEquals(700f, range.end, 0f)
    }

    @Test fun contentThatFitsTheViewNeverScrolls() {
        val range = PageScrollRange.of(pageStart = 0f, pageLength = 600f, viewLength = 800f, contentLength = 600f)
        assertFalse(range.canScroll(position = -100f, forward = false))
        assertFalse("a centered page sits at a negative position and must still not scroll", range.canScroll(position = -100f, forward = true))
        assertFalse(range.canScroll(position = 0f, forward = true))
    }

    private fun state() = AutoScrollState { 1L }.apply { setScrollBy(-0.1) }
}
