// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import com.shockwave.pdfium.UnderlineInk;

final class UnderlineMarker {
    static final float LINE_HEIGHT_RATIO = 0.05f;
    static final float MIN_WIDTH_DP = 1f;
    static final float MAX_WIDTH_DP = 2.5f;
    static final float WAVE_LENGTH_FACTOR = 12f;
    static final float WAVE_AMPLITUDE_FACTOR = 0.5f;
    static final int WAVE_STROKES_PER_BEND = 6;

    private UnderlineMarker() {}

    static int color(int markColor, boolean nightMode) {
        return nightMode ? 0xFF000000 | (markColor & 0x00FFFFFF) : UnderlineInk.of(markColor);
    }

    static float[] frame(float startX, float startY, float endX, float endY, float aboveX, float aboveY) {
        float dx = endX - startX;
        float dy = endY - startY;
        float length = (float) Math.hypot(dx, dy);
        if (length <= 0f) {
            return null;
        }
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        float lineHeight = Math.abs(dx * (aboveY - startY) - dy * (aboveX - startX)) / length;
        return new float[]{length, angle, lineHeight};
    }

    static float width(float lineHeight, float density) {
        return Math.min(Math.max(lineHeight * LINE_HEIGHT_RATIO, MIN_WIDTH_DP * density), MAX_WIDTH_DP * density);
    }

    static int waveBends(float left, float right, float width) {
        float halfWave = width * WAVE_LENGTH_FACTOR / 2f;
        if (!(halfWave > 0f) || !(right > left)) {
            return 0;
        }
        return (int) Math.ceil((right - left) / halfWave);
    }

    static int waveStrokeValues(float left, float right, float width) {
        return waveBends(left, right, width) * WAVE_STROKES_PER_BEND * 4;
    }

    static int waveStrokes(float[] strokes, int at, float left, float right, float centerY, float width) {
        int bends = waveBends(left, right, width);
        float halfWave = width * WAVE_LENGTH_FACTOR / 2f;
        float reach = 2f * width * WAVE_AMPLITUDE_FACTOR;
        float startX = left;
        for (int bend = 0; bend < bends; bend++) {
            float endX = Math.min(startX + halfWave, right);
            float direction = bend % 2 == 0 ? -1f : 1f;
            float controlX = (startX + endX) / 2f;
            float controlY = centerY + direction * reach * ((endX - startX) / halfWave);
            float fromX = startX;
            float fromY = centerY;
            for (int step = 1; step <= WAVE_STROKES_PER_BEND; step++) {
                float t = step / (float) WAVE_STROKES_PER_BEND;
                float keep = 1f - t;
                float toX = keep * keep * startX + 2f * keep * t * controlX + t * t * endX;
                float toY = keep * keep * centerY + 2f * keep * t * controlY + t * t * centerY;
                strokes[at++] = fromX;
                strokes[at++] = fromY;
                strokes[at++] = toX;
                strokes[at++] = toY;
                fromX = toX;
                fromY = toY;
            }
            startX = endX;
        }
        return at;
    }
}
