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
        float[] strokes = strokes(0f, 36f, 50f, 2f);
        int perBend = UnderlineMarker.WAVE_STROKES_PER_BEND;
        assertEquals(3 * perBend * 4, strokes.length);
        float[] peaks = {49f, 51f, 49f};
        float[] ends = {12f, 24f, 36f};
        for (int bend = 0; bend < 3; bend++) {
            int middle = (bend * perBend + perBend / 2 - 1) * 4;
            int last = ((bend + 1) * perBend - 1) * 4;
            assertEquals(ends[bend] - 6f, strokes[middle + 2], 0.001f);
            assertEquals(peaks[bend], strokes[middle + 3], 0.001f);
            assertEquals(ends[bend], strokes[last + 2], 0.001f);
            assertEquals(50f, strokes[last + 3], 0.001f);
        }
    }

    @Test
    public void aShortLastBendIsFlattenedAndStopsAtTheRightEdge() {
        float[] strokes = strokes(0f, 18f, 50f, 2f);
        int perBend = UnderlineMarker.WAVE_STROKES_PER_BEND;
        assertEquals(2 * perBend * 4, strokes.length);
        int middle = (perBend + perBend / 2 - 1) * 4;
        assertEquals(15f, strokes[middle + 2], 0.001f);
        assertEquals(50.5f, strokes[middle + 3], 0.001f);
        assertEquals(18f, strokes[strokes.length - 2], 0.001f);
        assertEquals(50f, strokes[strokes.length - 1], 0.001f);
    }

    @Test
    public void anEmptySpanHasNoWave() {
        assertEquals(0, UnderlineMarker.waveStrokeValues(5f, 5f, 2f));
        assertEquals(0, UnderlineMarker.waveStrokeValues(5f, 50f, 0f));
        assertEquals(0, UnderlineMarker.waveStrokeValues(5f, Float.NaN, 2f));
    }

    @Test
    public void waveStrokesFollowTheWaveFromEndToEndWithoutGaps() {
        float[] strokes = strokes(0f, 36f, 50f, 2f);
        assertEquals(0f, strokes[0], 0f);
        assertEquals(50f, strokes[1], 0f);
        for (int i = 4; i < strokes.length; i += 4) {
            assertEquals(strokes[i - 2], strokes[i], 0f);
            assertEquals(strokes[i - 1], strokes[i + 1], 0f);
        }
    }

    @Test
    public void waveStrokesAreWrittenAfterTheOnesAlreadyInTheBuffer() {
        int values = UnderlineMarker.waveStrokeValues(0f, 12f, 2f);
        float[] buffer = new float[values + 4];
        int end = UnderlineMarker.waveStrokes(buffer, 4, 0f, 12f, 50f, 2f);
        assertEquals(values + 4, end);
        assertEquals(0f, buffer[0], 0f);
        assertEquals(50f, buffer[5], 0f);
    }

    private static float[] strokes(float left, float right, float centerY, float width) {
        float[] strokes = new float[UnderlineMarker.waveStrokeValues(left, right, width)];
        assertEquals(strokes.length, UnderlineMarker.waveStrokes(strokes, 0, left, right, centerY, width));
        return strokes;
    }
}
