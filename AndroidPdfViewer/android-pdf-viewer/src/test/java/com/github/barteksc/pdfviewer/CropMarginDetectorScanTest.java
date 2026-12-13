// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import com.shockwave.pdfium.util.Size;

import org.junit.Test;

import com.github.barteksc.pdfviewer.model.CropBounds;
import com.github.barteksc.pdfviewer.model.CropMargins;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.github.barteksc.pdfviewer.CropTestSupport.assertBounds;
import static com.github.barteksc.pdfviewer.CropTestSupport.bitmap;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CropMarginDetectorScanTest {
    @Test
    public void detectionSizePreservesAspectAndDoesNotUpscaleSmallPages() {
        assertEquals(new Size(198, 256), CropMarginDetector.detectionBitmapSize(new Size(612, 792)));
        assertEquals(new Size(256, 198), CropMarginDetector.detectionBitmapSize(new Size(792, 612)));
        assertEquals(new Size(100, 200), CropMarginDetector.detectionBitmapSize(new Size(100, 200)));
    }

    @Test
    public void nonPositivePageDimensionsProduceAnEmptyDetectionSize() {
        for (Size size : new Size[]{new Size(0, 0), new Size(0, 200), new Size(200, 0),
                new Size(-1, 200), new Size(200, -1)}) {
            assertEquals(new Size(0, 0), CropMarginDetector.detectionBitmapSize(size));
        }
    }

    @Test
    public void blackContentBlockIsTheBody() {
        CropMarginDetector.PageScan scan = scan(pageWithBody());
        assertBox(scan.body, 0.2f, 0.2f, 0.8f, 0.8f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void contentCoveringThePageLeavesThePageUncropped() {
        int[][] pixels = whitePage();
        fill(pixels, 0, 1, 200, 199, 0xff000000);
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0f, 0.005f, 1f, 0.995f);
        assertTrue(CropMarginDetector.detect(Collections.singletonList(scan)).isFullPage());
    }

    @Test
    public void isolatedSpeckDoesNotMoveTheBody() {
        int[][] pixels = pageWithBody();
        fill(pixels, 100, 100, 102, 102, 0xff000000);
        pixels[10][10] = 0xff000000;
        fill(pixels, 180, 100, 183, 103, 0xff000000);
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0.2f, 0.2f, 0.8f, 0.8f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void smallTypeBlockFarBelowTheMainBlockIsBody() {
        int[][] pixels = pageWithBody();
        for (int y : new int[]{165, 166, 169, 170, 173, 174}) {
            dashedRow(pixels, y, 30, 120, 0xffd0d0d0);
        }
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 30 / 200f, 0.2f, 0.8f, 175 / 200f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void lightColoredTextCountsAsContent() {
        int[][] pixels = whitePage();
        fill(pixels, 40, 40, 160, 160, 0xffffeb96);
        assertBox(scan(pixels).body, 0.2f, 0.2f, 0.8f, 0.8f);
    }

    @Test
    public void veryFaintDecorationIsNotContent() {
        int[][] pixels = pageWithBody();
        fill(pixels, 5, 5, 195, 30, 0xffededed);
        assertBox(scan(pixels).body, 0.2f, 0.2f, 0.8f, 0.8f);
    }

    @Test
    public void longThinLinesAndPageFramesAreNotContent() {
        int[][] pixels = pageWithBody();
        fill(pixels, 10, 10, 190, 11, 0xff000000);
        fill(pixels, 10, 189, 190, 190, 0xff000000);
        fill(pixels, 10, 10, 11, 190, 0xff000000);
        fill(pixels, 189, 10, 190, 190, 0xff000000);
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0.2f, 0.2f, 0.8f, 0.8f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void shortRuleAtThePageEdgeIsDropped() {
        int[][] pixels = pageWithBody();
        fill(pixels, 40, 10, 100, 11, 0xff000000);
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0.2f, 0.2f, 0.8f, 0.8f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void thickRuledTableStaysContent() {
        int[][] pixels = whitePage();
        for (int y = 40; y <= 160; y += 20) {
            fill(pixels, 40, y, 161, y + 1, 0xff000000);
        }
        for (int x = 40; x <= 160; x += 30) {
            fill(pixels, x, 40, x + 1, 161, 0xff000000);
        }
        for (int y = 48; y < 160; y += 20) {
            dashedRow(pixels, y, 44, 156, 0xff000000);
            dashedRow(pixels, y + 1, 44, 156, 0xff000000);
        }
        assertBox(scan(pixels).body, 0.2f, 0.2f, 161 / 200f, 161 / 200f);
    }

    @Test
    public void narrowStripAlongTheSideEdgeIsDropped() {
        int[][] pixels = pageWithBody();
        for (int y = 40; y < 160; y += 3) {
            fill(pixels, 4, y, 8, y + 2, 0xff000000);
        }
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0.2f, 0.2f, 0.8f, 0.8f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void tinyMarkInAnEdgeZoneIsDropped() {
        int[][] pixels = pageWithBody();
        fill(pixels, 97, 188, 103, 191, 0xff000000);
        fill(pixels, 2, 100, 8, 104, 0xff000000);
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0.2f, 0.2f, 0.8f, 0.8f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void shortLineAtTheTopOrBottomEdgeBecomesAMark() {
        int[][] pixels = pageWithBody();
        dashedRow(pixels, 10, 40, 160, 0xff000000);
        dashedRow(pixels, 11, 40, 160, 0xff000000);
        dashedRow(pixels, 188, 90, 110, 0xff000000);
        dashedRow(pixels, 189, 90, 110, 0xff000000);
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0.2f, 0.2f, 0.8f, 0.8f);
        assertEquals(2, scan.marks.size());
        assertBox(scan.marks.get(0).box, 0.2f, 10 / 200f, 0.8f, 12 / 200f);
        assertTrue(scan.marks.get(0).alongTopOrBottom);
        assertTrue(!scan.marks.get(0).pageNumberLike);
        assertBox(scan.marks.get(1).box, 90 / 200f, 188 / 200f, 110 / 200f, 190 / 200f);
        assertTrue(scan.marks.get(1).pageNumberLike);
    }

    @Test
    public void doubleSpacedLinesStayOneBody() {
        int[][] pixels = whitePage();
        for (int y = 10; y < 190; y += 7) {
            dashedRow(pixels, y, 40, 160, 0xff000000);
            dashedRow(pixels, y + 1, 40, 160, 0xff000000);
        }
        CropMarginDetector.PageScan scan = scan(pixels);
        assertBox(scan.body, 0.2f, 10 / 200f, 0.8f, 187 / 200f);
        assertTrue(scan.marks.isEmpty());
    }

    @Test
    public void onePageDocumentDropsOnlyAPageNumberLikeMark() {
        int[][] pixels = pageWithBody();
        dashedRow(pixels, 10, 40, 160, 0xff000000);
        dashedRow(pixels, 11, 40, 160, 0xff000000);
        dashedRow(pixels, 188, 90, 110, 0xff000000);
        dashedRow(pixels, 189, 90, 110, 0xff000000);
        CropMargins margins = CropMarginDetector.detect(Collections.singletonList(scan(pixels)));
        assertBounds(margins.forDocumentPage(0), 0.185f, 10 / 200f - 0.015f, 0.815f, 0.815f);
    }

    @Test
    public void headerAndFooterRepeatedAcrossPagesAreDroppedButAOneOffLineIsKept() {
        List<CropMarginDetector.PageScan> scans = new ArrayList<>();
        for (int page = 0; page < 5; page++) {
            int[][] pixels = pageWithBody();
            dashedRow(pixels, 6, 40, 160, 0xff000000);
            dashedRow(pixels, 7, 40, 160, 0xff000000);
            dashedRow(pixels, 190, 40, 160, 0xff000000);
            dashedRow(pixels, 191, 40, 160, 0xff000000);
            if (page == 2) {
                dashedRow(pixels, 14, 40, 160, 0xff000000);
                dashedRow(pixels, 15, 40, 160, 0xff000000);
            }
            scans.add(scan(pixels));
        }
        CropMargins margins = CropMarginDetector.detect(scans);
        for (int page : new int[]{0, 1, 3, 4}) {
            assertBounds(margins.forDocumentPage(page), 0.185f, 0.185f, 0.815f, 0.815f);
        }
        assertBounds(margins.forDocumentPage(2), 0.185f, 14 / 200f - 0.015f, 0.815f, 0.815f);
    }

    @Test
    public void lineInRowsWhereOtherPagesHaveBodyTextIsNotAFooter() {
        List<CropMarginDetector.PageScan> scans = new ArrayList<>();
        for (int page = 0; page < 5; page++) {
            int[][] pixels = whitePage();
            if (page < 3) {
                fill(pixels, 40, 30, 160, 182, 0xff000000);
            } else {
                fill(pixels, 40, 30, 160, 150, 0xff000000);
                dashedRow(pixels, 178, 40, 160, 0xff000000);
                dashedRow(pixels, 179, 40, 160, 0xff000000);
            }
            scans.add(scan(pixels));
        }
        CropMargins margins = CropMarginDetector.detect(scans);
        for (int page : new int[]{3, 4}) {
            assertTrue(margins.forDocumentPage(page).getBottom() >= 0.9f);
        }
    }

    @Test
    public void reusedScanBuffersForgetInkFromThePreviousPage() {
        CropMarginDetector.ScanBuffers buffers = new CropMarginDetector.ScanBuffers();
        assertNotNull(CropMarginDetector.scan(bitmap(pageWithBody()), buffers).body);
        CropMarginDetector.PageScan blank = CropMarginDetector.scan(bitmap(whitePage()), buffers);
        assertNull(blank.body);
        assertTrue(blank.marks.isEmpty());
    }

    private static CropMarginDetector.PageScan scan(int[][] pixels) {
        return CropMarginDetector.scan(bitmap(pixels), new CropMarginDetector.ScanBuffers());
    }

    private static void assertBox(CropMarginDetector.Box box, float left, float top, float right, float bottom) {
        assertNotNull(box);
        assertEquals(left, box.left, 0.00001f);
        assertEquals(top, box.top, 0.00001f);
        assertEquals(right, box.right, 0.00001f);
        assertEquals(bottom, box.bottom, 0.00001f);
    }

    private static int[][] whitePage() {
        int[][] pixels = new int[200][200];
        for (int[] row : pixels) {
            Arrays.fill(row, 0xffffffff);
        }
        return pixels;
    }

    private static int[][] pageWithBody() {
        int[][] pixels = whitePage();
        fill(pixels, 40, 40, 160, 160, 0xff000000);
        return pixels;
    }

    private static void dashedRow(int[][] pixels, int y, int left, int right, int color) {
        for (int x = left; x < right; x += 9) {
            Arrays.fill(pixels[y], x, Math.min(x + 6, right), color);
        }
    }

    private static void fill(int[][] pixels, int left, int top, int right, int bottom, int color) {
        for (int y = top; y < bottom; y++) {
            Arrays.fill(pixels[y], left, right, color);
        }
    }
}
