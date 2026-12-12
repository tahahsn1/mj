// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

final class MotionSettle {

    static final long STILL_MILLIS = 60L;
    static final long EASE_MILLIS = 120L;
    static final long RELEASE_MILLIS = 80L;
    private static final long LONGEST_STEP_MILLIS = 20L;

    private float position = Float.NaN;
    private float zoom = Float.NaN;
    private long movedAtMillis;
    private long updatedAtMillis;
    private float progress = 1f;

    float update(float position, float zoom, long nowMillis) {
        boolean first = Float.isNaN(this.zoom);
        boolean moved = position != this.position || zoom != this.zoom;
        long step = Math.max(0L, Math.min(LONGEST_STEP_MILLIS, nowMillis - updatedAtMillis));
        updatedAtMillis = nowMillis;
        this.position = position;
        this.zoom = zoom;
        if (first) {
            movedAtMillis = nowMillis - STILL_MILLIS;
            return fraction();
        }
        if (moved) {
            movedAtMillis = nowMillis;
            progress = Math.max(0f, progress - (float) step / RELEASE_MILLIS);
        } else if (nowMillis - movedAtMillis >= STILL_MILLIS) {
            progress = Math.min(1f, progress + (float) step / EASE_MILLIS);
        }
        return fraction();
    }

    float fraction() {
        return progress * progress * (3f - 2f * progress);
    }

    boolean settled() {
        return progress >= 1f;
    }

    static float pixelSnap(float translation, float settle) {
        return settle * (Math.round(translation) - translation);
    }

    static float firstTap(float translation, float settle, boolean steady, float spreadWeight) {
        float phase = translation - Math.round(translation);
        return -settle * phase - (1f - settle) * spreadWeight * tapSpread(phase, steady) / 2f;
    }

    static float secondTap(float translation, float settle, boolean steady, float spreadWeight) {
        float phase = translation - Math.round(translation);
        return -settle * phase + (1f - settle) * spreadWeight * tapSpread(phase, steady) / 2f;
    }

    private static float tapSpread(float phase, boolean steady) {
        float square = phase * phase;
        if (steady) {
            return 0.5f + 2f * square;
        }
        return 0.64f + 0.885f * square + 2.22f * square * square;
    }

    static float alignedOffset(float offset, float pageTranslation) {
        return Math.round(offset + pageTranslation) - pageTranslation;
    }

    static float pixelEdge(float edge, float offset, float settle) {
        float moving = Math.round(edge) + offset;
        return moving + settle * (Math.round(edge + offset) - moving);
    }
}
