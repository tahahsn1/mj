// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import com.shockwave.pdfium.UnderlineInk;
import org.junit.Test;
import static org.junit.Assert.*;

public class UnderlineMarkerTest {
    private static final int YELLOW = 0xFFFFF176;

    @Test
    public void anUnderlineUsesTheDeeperInkByDayAndThePaletteColorAtNight() {
        assertEquals(0xFFE5D439, UnderlineMarker.color(YELLOW, false));
        assertEquals(UnderlineInk.of(YELLOW), UnderlineMarker.color(YELLOW, false));
        assertEquals(YELLOW, UnderlineMarker.color(YELLOW, true));
    }

    @Test
    public void anUnderlineOnAnUprightPageRunsAlongTheTextBottom() {
        float[] frame = UnderlineMarker.frame(10f, 50f, 110f, 50f, 10f, 30f);

        assertEquals(100f, frame[0], 0.001f);
        assertEquals(0f, frame[1], 0.001f);
        assertEquals(20f, frame[2], 0.001f);
    }

    @Test
    public void anUnderlineOnAQuarterTurnedPageRunsDownTheScreenAndKeepsTheLineHeight() {
        float[] frame = UnderlineMarker.frame(50f, 10f, 50f, 110f, 70f, 10f);

        assertEquals(100f, frame[0], 0.001f);
        assertEquals(90f, frame[1], 0.001f);
        assertEquals(20f, frame[2], 0.001f);
    }

    @Test
    public void anUnderlineWithNoLengthHasNoFrame() {
        assertNull(UnderlineMarker.frame(5f, 5f, 5f, 5f, 5f, 0f));
    }

    @Test
    public void theLineFollowsTheTextHeightAboveAFloor() {
        assertEquals(2f, UnderlineMarker.width(40f, 1f), 0.001f);
        assertEquals(3f, UnderlineMarker.width(10f, 3f), 0.001f);
    }

    @Test
    public void largeTextGetsALineNoThickerThanTheCap() {
        assertEquals(2.5f, UnderlineMarker.width(100f, 1f), 0.001f);
        assertEquals(6.5625f, UnderlineMarker.width(400f, 2.625f), 0.001f);
        assertEquals(6.5625f, UnderlineMarker.width(131.25f, 2.625f), 0.001f);
    }

    @Test
    public void aWaveAlternatesAboveAndBelowTheLineAndEndsOnIt() {
        float[] segments = UnderlineMarker.waveSegments(0f, 36f, 50f, 2f);
        assertArrayEquals(new float[]{
                6f, 48f, 12f, 50f,
                18f, 52f, 24f, 50f,
                30f, 48f, 36f, 50f,
        }, segments, 0.001f);
    }

    @Test
    public void aShortLastStepIsFlattenedAndStopsAtTheRightEdge() {
        float[] segments = UnderlineMarker.waveSegments(0f, 18f, 50f, 2f);
        assertArrayEquals(new float[]{
                6f, 48f, 12f, 50f,
                15f, 51f, 18f, 50f,
        }, segments, 0.001f);
    }

    @Test
    public void anEmptySpanHasNoWave() {
        assertEquals(0, UnderlineMarker.waveSegments(5f, 5f, 50f, 2f).length);
        assertEquals(0, UnderlineMarker.waveStrokes(5f, 5f, 50f, 2f).length);
    }

    @Test
    public void waveStrokesFollowTheWaveFromEndToEndWithoutGaps() {
        float[] strokes = UnderlineMarker.waveStrokes(0f, 36f, 50f, 2f);
        int perBend = UnderlineMarker.WAVE_STROKES_PER_BEND;
        assertEquals(3 * perBend * 4, strokes.length);
        assertEquals(0f, strokes[0], 0f);
        assertEquals(50f, strokes[1], 0f);
        assertEquals(36f, strokes[strokes.length - 2], 0.001f);
        assertEquals(50f, strokes[strokes.length - 1], 0.001f);
        for (int i = 4; i < strokes.length; i += 4) {
            assertEquals(strokes[i - 2], strokes[i], 0f);
            assertEquals(strokes[i - 1], strokes[i + 1], 0f);
        }
    }

    @Test
    public void waveStrokesBendHalfwayToTheControlPointOfEachBend() {
        float[] strokes = UnderlineMarker.waveStrokes(0f, 36f, 50f, 2f);
        int middle = (UnderlineMarker.WAVE_STROKES_PER_BEND / 2 - 1) * 4;
        assertEquals(6f, strokes[middle + 2], 0.001f);
        assertEquals(49f, strokes[middle + 3], 0.001f);
        int secondBend = UnderlineMarker.WAVE_STROKES_PER_BEND * 4;
        assertEquals(18f, strokes[secondBend + middle + 2], 0.001f);
        assertEquals(51f, strokes[secondBend + middle + 3], 0.001f);
    }
}
