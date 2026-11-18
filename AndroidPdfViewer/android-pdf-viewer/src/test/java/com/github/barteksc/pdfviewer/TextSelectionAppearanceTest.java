package com.github.barteksc.pdfviewer;

import static org.junit.Assert.assertEquals;

import android.graphics.RectF;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class TextSelectionAppearanceTest {

    @Test
    public void lightColorGetsDarkerOutline() {
        assertEquals(0xFF666666, TextSelectionManager.outlineShade(0xFFFFFFFF));
    }

    @Test
    public void darkColorGetsLighterOutline() {
        assertEquals(0xFF999999, TextSelectionManager.outlineShade(0xFF000000));
    }

    @Test
    public void colorThatStandsOutKeepsItsOwnFill() {
        assertEquals(0x663F51B5, TextSelectionManager.selectionFill(0xFF3F51B5, false));
        assertEquals(0x66FFFFFF, TextSelectionManager.selectionFill(0xFFFFFFFF, true));
        assertEquals(0x66000000, TextSelectionManager.selectionFill(0xFF000000, false));
    }

    @Test
    public void colorCloseToThePageFillsWithItsOutlineShade() {
        assertEquals(0x55666666, TextSelectionManager.selectionFill(0xFFFFFFFF, false));
        assertEquals(0x55999999, TextSelectionManager.selectionFill(0xFF000000, true));
    }

    @Test
    public void closeLinesMeetHalfwayAcrossTheirGap() {
        RectF upper = rect(10f, 0f, 200f, 20f);
        RectF lower = rect(15f, 24f, 120f, 44f);
        TextSelectionManager.joinLineGaps(Arrays.asList(upper, lower));
        assertEquals(22f, upper.bottom, 0f);
        assertEquals(22f, lower.top, 0f);
    }

    @Test
    public void distantOrSideBySideRunsStayApart() {
        RectF upper = rect(10f, 0f, 200f, 20f);
        RectF farBelow = rect(10f, 40f, 200f, 60f);
        RectF beside = rect(300f, 62f, 400f, 82f);
        List<RectF> runs = Arrays.asList(upper, farBelow, beside);
        TextSelectionManager.joinLineGaps(runs);
        assertEquals(20f, upper.bottom, 0f);
        assertEquals(40f, farBelow.top, 0f);
        assertEquals(60f, farBelow.bottom, 0f);
        assertEquals(62f, beside.top, 0f);
    }

    private static RectF rect(float left, float top, float right, float bottom) {
        RectF rect = new RectF();
        rect.left = left;
        rect.top = top;
        rect.right = right;
        rect.bottom = bottom;
        return rect;
    }
}
