// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FlingCurveTest {

    private static final float DENSITY = 2.75f;
    private static final int SAMPLES = 100;

    private static FlingCurve fling(float start, float velocity, float min, float max) {
        FlingCurve curve = new FlingCurve(DENSITY, FlingCurve.DEFAULT_FRICTION);
        curve.start(start, velocity, min, max);
        return curve;
    }

    @Test
    public void followsTheAndroidSplineAtEverySample() {
        float[] table = androidSplinePositions();
        float velocity = -8000f;
        FlingCurve curve = fling(0f, velocity, -1e9f, 0f);
        double distance = androidDistance(velocity);
        long durationNanos = androidDurationMillis(velocity) * 1_000_000L;

        assertEquals(durationNanos, curve.durationNanos(), 1_000_000L);
        assertEquals(-distance, curve.end(), 1.0);
        for (int i = 0; i <= SAMPLES; i++) {
            long elapsed = curve.durationNanos() * i / SAMPLES;
            assertEquals("sample " + i, -distance * table[i], curve.positionAt(elapsed), 1.0);
        }
    }

    @Test
    public void neverSpeedsUpAtCommonRefreshRates() {
        for (int hz : new int[]{60, 90, 120, 144}) {
            for (float velocity : new float[]{-1500f, -6000f, -12000f, 9000f}) {
                FlingCurve curve = fling(0f, velocity, -1e9f, 1e9f);
                long frame = 1_000_000_000L / hz;
                float previousStep = Float.MAX_VALUE;
                float previous = curve.positionAt(0);
                for (long t = frame; !curve.isFinishedAt(t - frame); t += frame) {
                    float position = curve.positionAt(t);
                    float step = Math.abs(position - previous);
                    assertTrue(hz + " Hz, velocity " + velocity + ", at " + t / 1_000_000 + " ms the step grew from "
                            + previousStep + " to " + step, step <= previousStep + 0.01f);
                    previousStep = step;
                    previous = position;
                }
                assertEquals(curve.end(), previous, 0f);
            }
        }
    }

    @Test
    public void stopsExactlyAtTheBoundItReaches() {
        FlingCurve free = fling(-100f, -12000f, -1e9f, 0f);
        FlingCurve bounded = fling(-100f, -12000f, -2000f, 0f);

        assertEquals(-2000f, bounded.end(), 0f);
        assertTrue(bounded.durationNanos() < free.durationNanos());
        for (long t = 0; t <= bounded.durationNanos(); t += 4_000_000L) {
            assertTrue(bounded.positionAt(t) >= -2000f);
            assertEquals(free.positionAt(t), bounded.positionAt(t), 0.5f);
        }
        assertEquals(-2000f, bounded.positionAt(bounded.durationNanos()), 0f);
        assertTrue(bounded.isFinishedAt(bounded.durationNanos()));
    }

    @Test
    public void startsFromTheFractionalOffsetWithoutAJump() {
        FlingCurve curve = fling(-1234.6f, -5000f, -1e9f, 0f);

        assertEquals(-1234.6f, curve.positionAt(0), 0f);
        assertEquals(-1234.6f, curve.positionAt(1_000L), 0.01f);
    }

    @Test
    public void aFreeFlingCanBeAimedAtANearbyLandingWithoutChangingItsTimeOrDirection() {
        FlingCurve curve = new FlingCurve(2.625f, FlingCurve.DEFAULT_FRICTION);
        curve.start(-100.4f, -3000f, -100000f, 0f);
        long duration = curve.durationNanos();
        float landing = Math.round(curve.end()) + 0f;

        curve.endAt(landing);

        assertEquals(landing, curve.end(), 0f);
        assertEquals(duration, curve.durationNanos());
        assertEquals(landing, curve.positionAt(duration), 0f);
        float previous = curve.positionAt(0L);
        for (long t = 8_333_333L; t <= duration; t += 8_333_333L) {
            float position = curve.positionAt(t);
            assertTrue(position <= previous);
            previous = position;
        }
    }

    @Test
    public void aFlingStoppedByABoundIgnoresALanding() {
        FlingCurve curve = new FlingCurve(2.625f, FlingCurve.DEFAULT_FRICTION);
        curve.start(-100f, -30000f, -500.4f, 0f);

        curve.endAt(-500f);

        assertEquals(-500.4f, curve.end(), 0f);
    }

    @Test
    public void aFarLandingIsIgnored() {
        FlingCurve curve = new FlingCurve(2.625f, FlingCurve.DEFAULT_FRICTION);
        curve.start(-100f, -3000f, -100000f, 0f);
        float end = curve.end();

        curve.endAt(end - 40f);

        assertEquals(end, curve.end(), 0f);
    }

    @Test
    public void zeroVelocityIsAlreadyFinishedWhereItStarted() {
        FlingCurve curve = fling(-40f, 0f, -100f, 0f);

        assertTrue(curve.isFinishedAt(0));
        assertEquals(-40f, curve.positionAt(1_000_000_000L), 0f);
    }

    @Test
    public void flingOutwardFromABoundStaysOnIt() {
        FlingCurve curve = fling(0f, 3000f, -500f, 0f);

        assertTrue(curve.isFinishedAt(0));
        assertEquals(0f, curve.end(), 0f);
    }

    @Test
    public void startOutsideTheBoundsIsClampedFirst() {
        FlingCurve curve = fling(50f, -3000f, -5000f, 0f);

        assertEquals(0f, curve.positionAt(0), 0f);
        assertFalse(curve.isFinishedAt(0));
        assertTrue(curve.end() < 0f);
    }

    private static double physicalCoefficient() {
        return 9.80665f * 39.37f * (DENSITY * 160.0f) * 0.84f;
    }

    private static double deceleration(float velocity) {
        return Math.log(0.35f * Math.abs(velocity) / (FlingCurve.DEFAULT_FRICTION * physicalCoefficient()));
    }

    private static double decelerationRate() {
        return Math.log(0.78) / Math.log(0.9);
    }

    private static long androidDurationMillis(float velocity) {
        return (long) (1000.0 * Math.exp(deceleration(velocity) / (decelerationRate() - 1.0)));
    }

    private static double androidDistance(float velocity) {
        double rate = decelerationRate();
        return FlingCurve.DEFAULT_FRICTION * physicalCoefficient()
                * Math.exp(rate / (rate - 1.0) * deceleration(velocity));
    }

    private static float[] androidSplinePositions() {
        float inflexion = 0.35f;
        float startTension = 0.5f;
        float p1 = startTension * inflexion;
        float p2 = 1.0f - (1.0f - inflexion);
        float[] positions = new float[SAMPLES + 1];
        float xMin = 0.0f;
        for (int i = 0; i < SAMPLES; i++) {
            float alpha = (float) i / SAMPLES;
            float xMax = 1.0f;
            float x;
            float coef;
            while (true) {
                x = xMin + (xMax - xMin) / 2.0f;
                coef = 3.0f * x * (1.0f - x);
                float tx = coef * ((1.0f - x) * p1 + x * p2) + x * x * x;
                if (Math.abs(tx - alpha) < 1E-5) {
                    break;
                }
                if (tx > alpha) {
                    xMax = x;
                } else {
                    xMin = x;
                }
            }
            positions[i] = coef * ((1.0f - x) * startTension + x) + x * x * x;
        }
        positions[SAMPLES] = 1.0f;
        return positions;
    }
}
