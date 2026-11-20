// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import com.shockwave.pdfium.UnderlineInk;
import org.junit.Test;
import static org.junit.Assert.*;

public class UnderlineMarkerTest {
    private static final int YELLOW = 0xFFFFF176;

    @Test
    public void anUnderlineUsesTheDarkInkByDayAndThePaletteColorAtNight() {
        assertEquals(UnderlineInk.of(YELLOW), UnderlineMarker.color(YELLOW, false));
        assertEquals(YELLOW, UnderlineMarker.color(YELLOW, true));
    }

    @Test
    public void theLineFollowsTheTextHeightAboveAFloor() {
        assertEquals(5f, UnderlineMarker.width(100f, 1f), 0.001f);
        assertEquals(3f, UnderlineMarker.width(10f, 3f), 0.001f);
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
    }
}
