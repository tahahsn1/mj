// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotionSettleTest {

    private static final long FRAME = 16L;

    private static float still(MotionSettle settle, float y, long fromMillis, long forMillis) {
        float fraction = settle.fraction();
        for (long now = fromMillis; now <= fromMillis + forMillis; now += FRAME) {
            fraction = settle.update(y, 1f, now);
        }
        return fraction;
    }

    @Test
    public void theFirstDrawIsAtRest() {
        MotionSettle settle = new MotionSettle();

        assertEquals(1f, settle.update(-100f, 1f, 5_000L), 0f);
        assertTrue(settle.settled());
    }

    @Test
    public void aMovingPageReleasesTheSnapOverAFewFramesNotAtOnce() {
        MotionSettle settle = new MotionSettle();
        settle.update(-100f, 1f, 5_000L);

        float first = settle.update(-101.3f, 1f, 9_000L);
        assertTrue(first < 1f);
        assertTrue(first > 0.5f);
        assertFalse(settle.settled());

        float fraction = first;
        float y = -101.3f;
        for (long now = 9_000L + FRAME; now <= 9_000L + 2 * MotionSettle.RELEASE_MILLIS; now += FRAME) {
            y -= 1.3f;
            float next = settle.update(y, 1f, now);
            assertTrue(next <= fraction);
            fraction = next;
        }
        assertEquals(0f, fraction, 0f);
    }

    @Test
    public void aStoppedPageWaitsThenEasesToRestWithoutAJump() {
        MotionSettle settle = new MotionSettle();
        settle.update(0f, 1f, 1_000L);
        float y = 0f;
        for (long now = 1_016L; now <= 1_400L; now += FRAME) {
            y -= 2f;
            settle.update(y, 1f, now);
        }
        assertEquals(0f, settle.fraction(), 0f);

        assertEquals(0f, still(settle, y, 1_416L, MotionSettle.STILL_MILLIS - FRAME), 0f);

        float previous = 0f;
        float largestStep = 0f;
        for (long now = 1_416L + MotionSettle.STILL_MILLIS; now <= 1_416L + 400L; now += FRAME) {
            float next = settle.update(y, 1f, now);
            assertTrue(next >= previous);
            largestStep = Math.max(largestStep, next - previous);
            previous = next;
        }
        assertEquals(1f, previous, 0f);
        assertTrue(settle.settled());
        assertTrue(largestStep < 0.25f);
    }

    @Test
    public void aZoomChangeCountsAsMotion() {
        MotionSettle settle = new MotionSettle();
        settle.update(-100f, 1f, 1_000L);

        assertTrue(settle.update(-100f, 1.02f, 2_000L) < 1f);
    }

    @Test
    public void aMoveDuringTheEaseTurnsItBack() {
        MotionSettle settle = new MotionSettle();
        settle.update(0f, 1f, 1_000L);
        for (long now = 1_016L; now <= 1_200L; now += FRAME) {
            settle.update(-now, 1f, now);
        }
        float y = -1_200f;
        float easing = still(settle, y, 1_216L, MotionSettle.STILL_MILLIS + 48L);
        assertTrue(easing > 0f);
        assertTrue(easing < 1f);

        long resume = 1_216L + MotionSettle.STILL_MILLIS + 48L + FRAME;
        assertTrue(settle.update(y - 1f, 1f, resume) < easing);
    }

    @Test
    public void theSnapGrowsWithTheSettleFraction() {
        assertEquals(0f, MotionSettle.pixelSnap(-10.4f, 0f), 0f);
        assertEquals(0.2f, MotionSettle.pixelSnap(-10.4f, 0.5f), 0.0001f);
        assertEquals(0.4f, MotionSettle.pixelSnap(-10.4f, 1f), 0.0001f);
    }

    @Test
    public void theTwoTapsOfAMovingTileAverageToItsExactPlaceAtEveryPhase() {
        for (float translation = -12.5f; translation <= -11.5f; translation += 0.05f) {
            float whole = Math.round(translation);
            float first = translation + MotionSettle.firstTap(translation, 0f, false, 1f) - whole;
            float second = translation + MotionSettle.secondTap(translation, 0f, false, 1f) - whole;

            assertTrue(first <= 0.0001f && first >= -1f);
            assertTrue(second >= -0.0001f && second <= 1f);
            assertEquals(translation - whole, (first + second) / 2f, 0.0001f);
            assertTrue(second - first >= 0.63f);
        }
    }

    @Test
    public void steadyMotionUsesNarrowerTapsThatStillAverageToTheExactPlace() {
        for (float translation = -12.5f; translation <= -11.5f; translation += 0.05f) {
            float whole = Math.round(translation);
            float first = translation + MotionSettle.firstTap(translation, 0f, true, 1f) - whole;
            float second = translation + MotionSettle.secondTap(translation, 0f, true, 1f) - whole;
            float plainFirst = translation + MotionSettle.firstTap(translation, 0f, false, 1f) - whole;
            float plainSecond = translation + MotionSettle.secondTap(translation, 0f, false, 1f) - whole;
            float mean = (first + second) / 2f;
            float spread = (second - first) / 2f - mean * mean;

            assertTrue(first <= 0.0001f && first >= -1f);
            assertTrue(second >= -0.0001f && second <= 1f);
            assertEquals(translation - whole, mean, 0.0001f);
            assertEquals(0.25f, spread, 0.0001f);
            assertTrue(second - first <= plainSecond - plainFirst + 0.0001f);
        }
    }

    @Test
    public void whileTheZoomChangesTheTwoTapsCollapseOntoTheExactPlace() {
        assertEquals(0f, MotionSettle.firstTap(-10.4f, 0f, false, 0f), 0f);
        assertEquals(0f, MotionSettle.secondTap(-10.4f, 0f, false, 0f), 0f);
        float halfSpread = MotionSettle.secondTap(-10.4f, 0f, false, 0.5f) - MotionSettle.firstTap(-10.4f, 0f, false, 0.5f);
        float fullSpread = MotionSettle.secondTap(-10.4f, 0f, false, 1f) - MotionSettle.firstTap(-10.4f, 0f, false, 1f);
        assertEquals(fullSpread / 2f, halfSpread, 0.0001f);
    }

    @Test
    public void halfwayBetweenPixelsTheTwoTapsAreTheTwoNeighbours() {
        float first = -11.5f + MotionSettle.firstTap(-11.5f, 0f, false, 1f);
        float second = -11.5f + MotionSettle.secondTap(-11.5f, 0f, false, 1f);

        assertEquals(1f, second - first, 0.0001f);
        assertEquals(first, Math.round(first), 0.0001f);
    }

    @Test
    public void theTwoTapsMeetOnTheWholePixelAtRestAndFollowTheSnapOnTheWay() {
        assertEquals(0.4f, MotionSettle.firstTap(-10.4f, 1f, false, 1f), 0.0001f);
        assertEquals(0.4f, MotionSettle.secondTap(-10.4f, 1f, true, 1f), 0.0001f);
        float middle = (MotionSettle.firstTap(-10.4f, 0.3f, false, 1f) + MotionSettle.secondTap(-10.4f, 0.3f, false, 1f)) / 2f;
        assertEquals(MotionSettle.pixelSnap(-10.4f, 0.3f), middle, 0.0001f);
    }

    @Test
    public void anAlignedOffsetPutsThePageOnAWholePixelWithinHalfAPixel() {
        float aligned = MotionSettle.alignedOffset(-1234.3f, 517.6f);

        assertEquals(0f, MotionSettle.pixelSnap(aligned + 517.6f, 1f), 0.0001f);
        assertTrue(Math.abs(aligned - -1234.3f) <= 0.5f);
    }

    @Test
    public void aShapeEdgeRidesWithAMovingPageAndSitsOnAWholePixelAtRest() {
        assertEquals(10f - 3.3f, MotionSettle.pixelEdge(10.4f, -3.3f, 0f), 0.0001f);
        assertEquals(7f, MotionSettle.pixelEdge(10.4f, -3.3f, 1f), 0f);
        assertEquals(6.85f, MotionSettle.pixelEdge(10.4f, -3.3f, 0.5f), 0.0001f);
    }
}
