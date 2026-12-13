package com.github.barteksc.pdfviewer;

import android.graphics.Bitmap;

import com.github.barteksc.pdfviewer.model.CropBounds;
import com.github.barteksc.pdfviewer.model.CropMargins;
import com.shockwave.pdfium.util.Size;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CropMarginDetector {

    static final int TARGET_LONGEST_SIDE = 256;

    private static final int MIN_VALID_SAMPLES = 4;
    private static final int INK_THRESHOLD = 26;
    private static final int COLOR_INK_THRESHOLD = 48;
    private static final float BLOCK_GAP_X = 0.04f;
    private static final float BLOCK_GAP_Y = 0.018f;
    private static final int BLOCK_GAP_MIN = 2;
    private static final float LINE_GAP_FACTOR = 1.5f;
    private static final int LINE_GAP_MIN_SAMPLES = 8;
    private static final int LINE_GAP_MAX_FACTOR = 3;
    private static final int ROW_MIN_INK = 2;
    private static final float LINE_MIN_LENGTH = 0.4f;
    private static final int LINE_MAX_THICKNESS = 3;
    private static final int LINE_MAX_BREAK = 1;
    private static final int LINE_CLEAR_BAND = 2;
    private static final float LINE_CLEAR_MAX_INK = 0.03f;
    private static final int SPECK_MAX_SIZE = 3;
    private static final float EDGE_ZONE_Y = 0.12f;
    private static final float EDGE_ZONE_X = 0.065f;
    private static final float FURNITURE_MAX_HEIGHT = 0.03f;
    private static final float FURNITURE_MAX_WIDTH = 0.045f;
    private static final float MARK_MAX_WIDTH = 0.06f;
    private static final float MARK_MAX_HEIGHT = 0.025f;
    private static final float PAGE_NUMBER_ZONE = 0.08f;
    private static final float PAGE_NUMBER_MAX_WIDTH = 0.12f;
    private static final int RULE_MAX_THICKNESS = 3;
    private static final int RULE_MIN_ASPECT = 6;
    private static final float RULE_MIN_FILL = 0.9f;
    private static final int STRIP_MIN_ASPECT = 4;
    private static final int REPEAT_BINS = 256;
    private static final float REPEAT_MIN_SHARE = 0.2f;
    private static final int REPEAT_MIN_PAGES = 2;
    private static final float MIN_CONTENT_AREA = 0.03f;
    private static final float MIN_BOX_SIZE = 0.011f;
    private static final float EDGE_PERCENTILE = 0.35f;
    private static final float SAFETY_PADDING = 0.015f;
    private static final float MIN_SAVINGS = 0.02f;
    private static final float PARITY_COLLAPSE_EPSILON = 0.015f;
    private static final float EXCLUSION_TOLERANCE = 0.004f;
    private static final float MIN_PAGE_TIGHTEN = 0.05f;

    private CropMarginDetector() {
    }

    static Size detectionBitmapSize(Size pageSize) {
        int pageWidth = pageSize.getWidth();
        int pageHeight = pageSize.getHeight();
        if (pageWidth <= 0 || pageHeight <= 0) {
            return new Size(0, 0);
        }

        int longestSide = Math.max(pageWidth, pageHeight);
        float scale = Math.min(1f, TARGET_LONGEST_SIDE / (float) longestSide);
        int width = Math.max(1, Math.round(pageWidth * scale));
        int height = Math.max(1, Math.round(pageHeight * scale));
        return new Size(width, height);
    }

    static PageScan scan(Bitmap bitmap, ScanBuffers buffers) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= 1 || height <= 1) {
            return null;
        }

        buffers.ensureCapacity(width, height);
        int[] pixels = buffers.pixels;
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);

        int[] border = buffers.border;
        int backgroundLuminance = borderMedian(pixels, width, height, border, -1);
        int backgroundRed = borderMedian(pixels, width, height, border, 16);
        int backgroundGreen = borderMedian(pixels, width, height, border, 8);
        int backgroundBlue = borderMedian(pixels, width, height, border, 0);
        boolean[] ink = buffers.ink;
        boolean[] block = buffers.block;
        int pixelCount = width * height;
        for (int i = 0; i < pixelCount; i++) {
            int pixel = pixels[i];
            ink[i] = Math.abs(luminance(pixel) - backgroundLuminance) > INK_THRESHOLD
                    || Math.abs(((pixel >> 16) & 0xff) - backgroundRed) > COLOR_INK_THRESHOLD
                    || Math.abs(((pixel >> 8) & 0xff) - backgroundGreen) > COLOR_INK_THRESHOLD
                    || Math.abs((pixel & 0xff) - backgroundBlue) > COLOR_INK_THRESHOLD;
        }

        removeLongLines(ink, width, height, 1, width);
        removeLongLines(ink, height, width, width, 1);
        System.arraycopy(ink, 0, block, 0, pixelCount);
        closeRowGaps(block, width, height, Math.max(BLOCK_GAP_MIN, (int) (width * BLOCK_GAP_X)));
        closeColumnGaps(block, width, height, blockGapY(ink, buffers.gaps, width, height));
        return collectBlocks(ink, block, buffers.stack, width, height);
    }

    private static void removeLongLines(boolean[] ink, int length, int lineCount, int alongStep, int acrossStep) {
        int minLength = Math.max(1, Math.round(length * LINE_MIN_LENGTH));
        for (int line = 0; line < lineCount; line++) {
            int lineOffset = line * acrossStep;
            int position = 0;
            while (position < length) {
                if (!ink[lineOffset + position * alongStep]) {
                    position++;
                    continue;
                }
                int start = position;
                int end = position;
                int breakLength = 0;
                position++;
                while (position < length && breakLength <= LINE_MAX_BREAK) {
                    if (ink[lineOffset + position * alongStep]) {
                        end = position;
                        breakLength = 0;
                    } else {
                        breakLength++;
                    }
                    position++;
                }
                if (end - start + 1 < minLength) {
                    continue;
                }
                int last = line;
                while (last + 1 < lineCount && last - line < LINE_MAX_THICKNESS
                        && spanInk(ink, (last + 1) * acrossStep, start, end, alongStep) * 5 >= (end - start + 1) * 4) {
                    last++;
                }
                if (last - line + 1 > LINE_MAX_THICKNESS) {
                    continue;
                }
                int clearInk = Math.max(2, Math.round((end - start + 1) * LINE_CLEAR_MAX_INK));
                boolean isolated = true;
                for (int offset = 1; offset <= LINE_CLEAR_BAND && isolated; offset++) {
                    int before = line - offset;
                    int after = last + offset;
                    if (before >= 0 && spanInk(ink, before * acrossStep, start, end, alongStep) > clearInk) {
                        isolated = false;
                    }
                    if (after < lineCount && spanInk(ink, after * acrossStep, start, end, alongStep) > clearInk) {
                        isolated = false;
                    }
                }
                if (!isolated) {
                    continue;
                }
                for (int clear = line; clear <= last; clear++) {
                    for (int at = start; at <= end; at++) {
                        ink[clear * acrossStep + at * alongStep] = false;
                    }
                }
            }
        }
    }

    private static int spanInk(boolean[] ink, int lineOffset, int start, int end, int alongStep) {
        int count = 0;
        for (int at = start; at <= end; at++) {
            if (ink[lineOffset + at * alongStep]) {
                count++;
            }
        }
        return count;
    }

    private static int blockGapY(boolean[] ink, int[] gaps, int width, int height) {
        int base = Math.max(BLOCK_GAP_MIN, (int) (height * BLOCK_GAP_Y));
        int gapCount = 0;
        int lastInkRow = -1;
        for (int y = 0; y < height; y++) {
            int rowInk = 0;
            int rowOffset = y * width;
            for (int x = 0; x < width && rowInk < ROW_MIN_INK; x++) {
                if (ink[rowOffset + x]) {
                    rowInk++;
                }
            }
            if (rowInk < ROW_MIN_INK) {
                continue;
            }
            if (lastInkRow >= 0 && y - lastInkRow > 1) {
                gaps[gapCount++] = y - lastInkRow - 1;
            }
            lastInkRow = y;
        }
        if (gapCount < LINE_GAP_MIN_SAMPLES) {
            return base;
        }
        Arrays.sort(gaps, 0, gapCount);
        int lineGap = (int) Math.ceil(gaps[gapCount / 2] * LINE_GAP_FACTOR);
        return Math.max(base, Math.min(base * LINE_GAP_MAX_FACTOR, lineGap));
    }

    private static void closeRowGaps(boolean[] block, int width, int height, int maxGap) {
        for (int y = 0; y < height; y++) {
            int rowOffset = y * width;
            int last = -1;
            for (int x = 0; x < width; x++) {
                if (!block[rowOffset + x]) {
                    continue;
                }
                if (last >= 0 && x - last - 1 <= maxGap) {
                    for (int fill = last + 1; fill < x; fill++) {
                        block[rowOffset + fill] = true;
                    }
                }
                last = x;
            }
        }
    }

    private static void closeColumnGaps(boolean[] block, int width, int height, int maxGap) {
        for (int x = 0; x < width; x++) {
            int last = -1;
            for (int y = 0; y < height; y++) {
                if (!block[y * width + x]) {
                    continue;
                }
                if (last >= 0 && y - last - 1 <= maxGap) {
                    for (int fill = last + 1; fill < y; fill++) {
                        block[fill * width + x] = true;
                    }
                }
                last = y;
            }
        }
    }

    private static PageScan collectBlocks(boolean[] ink, boolean[] block, int[] stack, int width, int height) {
        int zoneX = Math.round(width * EDGE_ZONE_X);
        int zoneY = Math.round(height * EDGE_ZONE_Y);
        int furnitureWidth = Math.round(width * FURNITURE_MAX_WIDTH);
        int furnitureHeight = Math.round(height * FURNITURE_MAX_HEIGHT);
        int markWidth = Math.round(width * MARK_MAX_WIDTH);
        int markHeight = Math.round(height * MARK_MAX_HEIGHT);
        int pageNumberZone = Math.round(height * PAGE_NUMBER_ZONE);
        int pageNumberWidth = Math.round(width * PAGE_NUMBER_MAX_WIDTH);
        Box body = null;
        List<Mark> marks = new ArrayList<>();
        int pixelCount = width * height;
        for (int start = 0; start < pixelCount; start++) {
            if (!block[start]) {
                continue;
            }
            int minX = width;
            int maxX = -1;
            int minY = height;
            int maxY = -1;
            int inkCount = 0;
            int size = 0;
            stack[size++] = start;
            block[start] = false;
            while (size > 0) {
                int index = stack[--size];
                int x = index % width;
                int y = index / width;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                if (ink[index]) {
                    inkCount++;
                }
                if (x > 0 && block[index - 1]) {
                    block[index - 1] = false;
                    stack[size++] = index - 1;
                }
                if (x < width - 1 && block[index + 1]) {
                    block[index + 1] = false;
                    stack[size++] = index + 1;
                }
                if (y > 0 && block[index - width]) {
                    block[index - width] = false;
                    stack[size++] = index - width;
                }
                if (y < height - 1 && block[index + width]) {
                    block[index + width] = false;
                    stack[size++] = index + width;
                }
            }

            int blockWidth = maxX - minX + 1;
            int blockHeight = maxY - minY + 1;
            if (blockWidth <= SPECK_MAX_SIZE && blockHeight <= SPECK_MAX_SIZE) {
                continue;
            }
            Box box = new Box(minX / (float) width, minY / (float) height,
                    (maxX + 1f) / width, (maxY + 1f) / height);
            boolean atTopOrBottom = maxY < zoneY || minY >= height - zoneY;
            boolean atSide = maxX < zoneX || minX >= width - zoneX;
            if (atTopOrBottom || atSide) {
                if (isRule(blockWidth, blockHeight, inkCount)) {
                    continue;
                }
                if (atSide && blockWidth <= furnitureWidth && blockHeight >= blockWidth * STRIP_MIN_ASPECT) {
                    continue;
                }
                if (blockWidth <= markWidth && blockHeight <= markHeight) {
                    continue;
                }
                if (atTopOrBottom && blockHeight <= furnitureHeight) {
                    boolean pageNumberLike = minY >= height - pageNumberZone
                            && blockHeight <= markHeight && blockWidth <= pageNumberWidth;
                    marks.add(new Mark(box, true, pageNumberLike));
                    continue;
                }
                if (atSide && blockWidth <= furnitureWidth) {
                    marks.add(new Mark(box, false, false));
                    continue;
                }
            }
            body = Box.union(body, box);
        }
        return new PageScan(body, marks);
    }

    private static boolean isRule(int blockWidth, int blockHeight, int inkCount) {
        int thickness = Math.min(blockWidth, blockHeight);
        int length = Math.max(blockWidth, blockHeight);
        return thickness <= RULE_MAX_THICKNESS
                && length >= thickness * RULE_MIN_ASPECT
                && inkCount >= blockWidth * blockHeight * RULE_MIN_FILL;
    }

    static CropMargins detect(List<PageScan> scans) {
        int[] markRows = new int[REPEAT_BINS];
        int[] markColumns = new int[REPEAT_BINS];
        int[] bodyRows = new int[REPEAT_BINS];
        int[] bodyColumns = new int[REPEAT_BINS];
        boolean[] seenRows = new boolean[REPEAT_BINS];
        boolean[] seenColumns = new boolean[REPEAT_BINS];
        int pagesWithContent = 0;
        for (PageScan scan : scans) {
            if (scan == null || (scan.body == null && scan.marks.isEmpty())) {
                continue;
            }
            pagesWithContent++;
            Arrays.fill(seenRows, false);
            Arrays.fill(seenColumns, false);
            for (Mark mark : scan.marks) {
                if (mark.alongTopOrBottom) {
                    markBins(seenRows, mark.box.top, mark.box.bottom);
                } else {
                    markBins(seenColumns, mark.box.left, mark.box.right);
                }
            }
            countBins(markRows, seenRows);
            countBins(markColumns, seenColumns);
            if (scan.body != null) {
                Arrays.fill(seenRows, false);
                Arrays.fill(seenColumns, false);
                markBins(seenRows, scan.body.top, scan.body.bottom);
                markBins(seenColumns, scan.body.left, scan.body.right);
                countBins(bodyRows, seenRows);
                countBins(bodyColumns, seenColumns);
            }
        }

        int repeatPages = Math.max(REPEAT_MIN_PAGES, (int) Math.ceil(pagesWithContent * REPEAT_MIN_SHARE));
        List<Sample> samples = new ArrayList<>(scans.size());
        for (int page = 0; page < scans.size(); page++) {
            PageScan scan = scans.get(page);
            Box content = null;
            if (scan != null) {
                content = scan.body;
                for (Mark mark : scan.marks) {
                    boolean furniture = pagesWithContent < REPEAT_MIN_PAGES
                            ? mark.pageNumberLike
                            : mark.alongTopOrBottom
                                    ? repeats(mark.box.top, mark.box.bottom, markRows, bodyRows, repeatPages)
                                    : repeats(mark.box.left, mark.box.right, markColumns, bodyColumns, repeatPages);
                    if (!furniture) {
                        content = Box.union(content, mark.box);
                    }
                }
            }
            samples.add(sample(page, content));
        }
        return aggregateWithExclusions(samples);
    }

    private static void markBins(boolean[] seen, float start, float end) {
        int first = firstBin(start);
        int last = lastBin(first, end);
        for (int bin = first; bin <= last; bin++) {
            seen[bin] = true;
        }
    }

    private static void countBins(int[] counts, boolean[] seen) {
        for (int bin = 0; bin < REPEAT_BINS; bin++) {
            if (seen[bin]) {
                counts[bin]++;
            }
        }
    }

    private static boolean repeats(float start, float end, int[] markCounts, int[] bodyCounts, int repeatPages) {
        int first = firstBin(start);
        int last = lastBin(first, end);
        for (int bin = first; bin <= last; bin++) {
            if (markCounts[bin] < repeatPages || markCounts[bin] < bodyCounts[bin]) {
                return false;
            }
        }
        return true;
    }

    private static int firstBin(float start) {
        return Math.max(0, Math.min(REPEAT_BINS - 1, (int) (start * REPEAT_BINS)));
    }

    private static int lastBin(int first, float end) {
        return Math.max(first, Math.min(REPEAT_BINS - 1, (int) Math.ceil(end * REPEAT_BINS) - 1));
    }

    private static Sample sample(int page, Box content) {
        if (content == null) {
            return new Sample(page, null, null);
        }
        float right = Math.max(content.right, content.left + MIN_BOX_SIZE);
        float bottom = Math.max(content.bottom, content.top + MIN_BOX_SIZE);
        float left = Math.min(content.left, 1f - MIN_BOX_SIZE);
        float top = Math.min(content.top, 1f - MIN_BOX_SIZE);
        CropBounds bounds = CropBounds.of(left, top, right, bottom);
        if (bounds.getWidth() * bounds.getHeight() < MIN_CONTENT_AREA) {
            return new Sample(page, null, bounds);
        }
        return new Sample(page, bounds, bounds);
    }

    static CropMargins aggregateWithExclusions(List<Sample> samples) {
        Set<Integer> excludedPages = new LinkedHashSet<>();
        CropMargins cropMargins = CropMargins.fullPage();
        for (int i = 0; i < 3; i++) {
            List<Sample> validSamples = validSamplesExcept(samples, excludedPages);
            cropMargins = aggregate(validSamples, validSamples.size());
            Set<Integer> nextExcludedPages = excludedPages(samples, cropMargins);
            if (nextExcludedPages.equals(excludedPages)) {
                break;
            }
            excludedPages = nextExcludedPages;
        }
        return new CropMargins(cropMargins.getEvenCrop(), cropMargins.getOddCrop(),
                pageCropOverrides(samples, excludedPages, cropMargins));
    }

    private static Map<Integer, CropBounds> pageCropOverrides(List<Sample> samples, Set<Integer> excludedPages,
                                                              CropMargins cropMargins) {
        Map<Integer, CropBounds> pageCrops = basePageCropOverrides(samples, excludedPages, cropMargins);
        for (Sample sample : samples) {
            if (sample.bounds != null || sample.content == null) {
                continue;
            }
            CropBounds crop = cropMargins.forDocumentPage(sample.documentPage);
            if (!crop.isFullPage() && contentOutsideCrop(sample.content, crop)) {
                pageCrops.put(sample.documentPage, union(crop, pad(sample.content)));
            }
        }
        return pageCrops;
    }

    static CropMargins aggregate(List<Sample> samples, int sampledPageCount) {
        int requiredValidSamples = Math.min(MIN_VALID_SAMPLES, Math.max(1, sampledPageCount));
        if (samples.size() < requiredValidSamples) {
            return CropMargins.fullPage();
        }

        CropBounds combined = aggregateBounds(samples);

        List<Sample> evenSamples = new ArrayList<>();
        List<Sample> oddSamples = new ArrayList<>();
        for (Sample sample : samples) {
            if ((sample.documentPage & 1) == 0) {
                evenSamples.add(sample);
            } else {
                oddSamples.add(sample);
            }
        }

        if (evenSamples.size() >= MIN_VALID_SAMPLES && oddSamples.size() >= MIN_VALID_SAMPLES) {
            CropBounds even = aggregateBounds(evenSamples);
            CropBounds odd = aggregateBounds(oddSamples);
            if (!even.isFullPage() && !odd.isFullPage() && !even.isSimilarTo(odd, PARITY_COLLAPSE_EPSILON)) {
                return new CropMargins(even, odd);
            }
        }

        if (combined.isFullPage()) {
            return CropMargins.fullPage();
        }
        return CropMargins.single(combined);
    }

    private static List<Sample> validSamplesExcept(List<Sample> samples, Set<Integer> excludedPages) {
        List<Sample> validSamples = new ArrayList<>();
        for (Sample sample : samples) {
            if (sample.bounds != null && !excludedPages.contains(sample.documentPage)) {
                validSamples.add(sample);
            }
        }
        return validSamples;
    }

    private static Set<Integer> excludedPages(List<Sample> samples, CropMargins cropMargins) {
        Set<Integer> excludedPages = new LinkedHashSet<>();
        if (cropMargins == null || cropMargins.isFullPage()) {
            return excludedPages;
        }
        for (Sample sample : samples) {
            CropBounds crop = cropMargins.forDocumentPage(sample.documentPage);
            if (crop.isFullPage()) {
                continue;
            }
            CropBounds pageCropBounds = pageCropBounds(sample);
            if (pageCropBounds != null && contentOutsideCrop(pageCropBounds, crop)) {
                excludedPages.add(sample.documentPage);
            }
        }
        return excludedPages;
    }

    private static Map<Integer, CropBounds> basePageCropOverrides(List<Sample> samples, Set<Integer> excludedPages,
                                                                  CropMargins cropMargins) {
        Map<Integer, CropBounds> pageCrops = new LinkedHashMap<>();
        for (Sample sample : samples) {
            CropBounds documentCrop = cropMargins.forDocumentPage(sample.documentPage);
            if (excludedPages.contains(sample.documentPage)) {
                CropBounds pageCrop = pageCropOverride(sample);
                if (pageCrop == null) {
                    pageCrop = CropBounds.fullPage();
                }
                if (!pageCrop.isSimilarTo(documentCrop, PARITY_COLLAPSE_EPSILON)) {
                    pageCrops.put(sample.documentPage, pageCrop);
                }
                continue;
            }
            CropBounds tightened = tightenedOverride(sample, documentCrop);
            if (tightened != null) {
                pageCrops.put(sample.documentPage, tightened);
            }
        }
        return pageCrops;
    }

    private static CropBounds tightenedOverride(Sample sample, CropBounds documentCrop) {
        if (sample.bounds == null) {
            return null;
        }
        CropBounds pageCrop = pad(pageCropBounds(sample));
        float left = Math.max(documentCrop.getLeft(), pageCrop.getLeft());
        float top = Math.max(documentCrop.getTop(), pageCrop.getTop());
        float right = Math.min(documentCrop.getRight(), pageCrop.getRight());
        float bottom = Math.min(documentCrop.getBottom(), pageCrop.getBottom());
        float tightening = Math.max(
                Math.max(left - documentCrop.getLeft(), documentCrop.getRight() - right),
                Math.max(top - documentCrop.getTop(), documentCrop.getBottom() - bottom));
        if (tightening < MIN_PAGE_TIGHTEN) {
            return null;
        }
        CropBounds tightened = CropBounds.of(left, top, right, bottom);
        if (tightened.isFullPage() || tightened.isSimilarTo(documentCrop, PARITY_COLLAPSE_EPSILON)) {
            return null;
        }
        return tightened;
    }

    private static CropBounds pageCropOverride(Sample sample) {
        if (sample.bounds == null) {
            return null;
        }

        CropBounds bounds = pageCropBounds(sample);
        CropBounds crop = pad(bounds);
        float savedWidth = crop.getLeft() + (1f - crop.getRight());
        float savedHeight = crop.getTop() + (1f - crop.getBottom());
        if (savedWidth < MIN_SAVINGS && savedHeight < MIN_SAVINGS) {
            return CropBounds.fullPage();
        }
        return crop;
    }

    private static CropBounds pageCropBounds(Sample sample) {
        return sample.bounds;
    }

    private static CropBounds union(CropBounds first, CropBounds second) {
        return CropBounds.of(
                Math.min(first.getLeft(), second.getLeft()),
                Math.min(first.getTop(), second.getTop()),
                Math.max(first.getRight(), second.getRight()),
                Math.max(first.getBottom(), second.getBottom()));
    }

    private static CropBounds pad(CropBounds bounds) {
        return CropBounds.of(
                bounds.getLeft() - SAFETY_PADDING,
                bounds.getTop() - SAFETY_PADDING,
                bounds.getRight() + SAFETY_PADDING,
                bounds.getBottom() + SAFETY_PADDING);
    }

    private static boolean contentOutsideCrop(CropBounds bounds, CropBounds crop) {
        return bounds.getLeft() < crop.getLeft() - EXCLUSION_TOLERANCE
                || bounds.getTop() < crop.getTop() - EXCLUSION_TOLERANCE
                || bounds.getRight() > crop.getRight() + EXCLUSION_TOLERANCE
                || bounds.getBottom() > crop.getBottom() + EXCLUSION_TOLERANCE;
    }

    private static CropBounds aggregateBounds(List<Sample> samples) {
        List<Float> leftMargins = new ArrayList<>(samples.size());
        List<Float> topMargins = new ArrayList<>(samples.size());
        List<Float> rightMargins = new ArrayList<>(samples.size());
        List<Float> bottomMargins = new ArrayList<>(samples.size());

        for (Sample sample : samples) {
            CropBounds bounds = sample.bounds;
            leftMargins.add(bounds.getLeft());
            topMargins.add(bounds.getTop());
            rightMargins.add(1f - bounds.getRight());
            bottomMargins.add(1f - bounds.getBottom());
        }

        float left = percentile(leftMargins, EDGE_PERCENTILE) - SAFETY_PADDING;
        float top = percentile(topMargins, EDGE_PERCENTILE) - SAFETY_PADDING;
        float right = 1f - percentile(rightMargins, EDGE_PERCENTILE) + SAFETY_PADDING;
        float bottom = 1f - percentile(bottomMargins, EDGE_PERCENTILE) + SAFETY_PADDING;
        CropBounds crop = CropBounds.of(left, top, right, bottom);

        float savedWidth = crop.getLeft() + (1f - crop.getRight());
        float savedHeight = crop.getTop() + (1f - crop.getBottom());
        if (savedWidth < MIN_SAVINGS && savedHeight < MIN_SAVINGS) {
            return CropBounds.fullPage();
        }
        return crop;
    }

    private static float percentile(List<Float> values, float percentile) {
        Collections.sort(values);
        int index = (int) Math.floor((values.size() - 1) * percentile);
        return values.get(Math.max(0, Math.min(values.size() - 1, index)));
    }

    private static int borderMedian(int[] pixels, int width, int height, int[] border, int channelShift) {
        int index = 0;
        for (int x = 0; x < width; x++) {
            border[index++] = channel(pixels[x], channelShift);
            border[index++] = channel(pixels[(height - 1) * width + x], channelShift);
        }
        for (int y = 1; y < height - 1; y++) {
            border[index++] = channel(pixels[y * width], channelShift);
            border[index++] = channel(pixels[y * width + width - 1], channelShift);
        }
        Arrays.sort(border, 0, index);
        return border[index / 2];
    }

    private static int channel(int pixel, int channelShift) {
        return channelShift < 0 ? luminance(pixel) : (pixel >> channelShift) & 0xff;
    }

    private static int luminance(int pixel) {
        int red = (pixel >> 16) & 0xff;
        int green = (pixel >> 8) & 0xff;
        int blue = pixel & 0xff;
        return (red * 299 + green * 587 + blue * 114) / 1000;
    }

    static final class Sample {
        final int documentPage;
        final CropBounds bounds;
        final CropBounds content;

        Sample(int documentPage, CropBounds bounds) {
            this(documentPage, bounds, bounds);
        }

        Sample(int documentPage, CropBounds bounds, CropBounds content) {
            this.documentPage = documentPage;
            this.bounds = bounds;
            this.content = content;
        }
    }

    static final class Box {
        final float left;
        final float top;
        final float right;
        final float bottom;

        Box(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        static Box union(Box first, Box second) {
            if (first == null) {
                return second;
            }
            if (second == null) {
                return first;
            }
            return new Box(Math.min(first.left, second.left), Math.min(first.top, second.top),
                    Math.max(first.right, second.right), Math.max(first.bottom, second.bottom));
        }
    }

    static final class Mark {
        final Box box;
        final boolean alongTopOrBottom;
        final boolean pageNumberLike;

        Mark(Box box, boolean alongTopOrBottom, boolean pageNumberLike) {
            this.box = box;
            this.alongTopOrBottom = alongTopOrBottom;
            this.pageNumberLike = pageNumberLike;
        }
    }

    static final class PageScan {
        final Box body;
        final List<Mark> marks;

        PageScan(Box body, List<Mark> marks) {
            this.body = body;
            this.marks = marks;
        }
    }

    static final class ScanBuffers {
        private int[] pixels = new int[0];
        private boolean[] ink = new boolean[0];
        private boolean[] block = new boolean[0];
        private int[] stack = new int[0];
        private int[] gaps = new int[0];
        private int[] border = new int[0];

        private void ensureCapacity(int width, int height) {
            int pixelCount = width * height;
            if (pixels.length < pixelCount) {
                pixels = new int[pixelCount];
                ink = new boolean[pixelCount];
                block = new boolean[pixelCount];
                stack = new int[pixelCount];
            }
            if (gaps.length < height) {
                gaps = new int[height];
            }
            if (border.length < 2 * (width + height)) {
                border = new int[2 * (width + height)];
            }
        }
    }
}
