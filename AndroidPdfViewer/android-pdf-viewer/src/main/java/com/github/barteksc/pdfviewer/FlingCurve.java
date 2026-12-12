// Written by Mudlej. License is GPLv3.
package com.github.barteksc.pdfviewer;

final class FlingCurve {

    static final float DEFAULT_FRICTION = 0.015f;

    private static final double INFLEXION = 0.35;
    private static final double START_TENSION = 0.5;
    private static final double END_TENSION = 1.0;
    private static final double P1 = START_TENSION * INFLEXION;
    private static final double P2 = 1.0 - END_TENSION * (1.0 - INFLEXION);
    private static final double DECELERATION_RATE = Math.log(0.78) / Math.log(0.9);
    private static final double GRAVITY_EARTH = 9.80665;
    private static final double INCHES_PER_METER = 39.37;
    private static final double DEVICE_COEFFICIENT = 0.84;
    private static final int SOLVE_STEPS = 40;

    private final double frictionTimesCoefficient;

    private float start;
    private float end;
    private double distance;
    private long splineNanos;
    private long durationNanos;
    private boolean clamped;

    FlingCurve(float density, float friction) {
        double ppi = density * 160.0;
        double physicalCoefficient = GRAVITY_EARTH * INCHES_PER_METER * ppi * DEVICE_COEFFICIENT;
        frictionTimesCoefficient = friction * physicalCoefficient;
    }

    void start(float from, float velocity, float min, float max) {
        start = Math.max(min, Math.min(max, from));
        end = start;
        distance = 0;
        splineNanos = 0;
        durationNanos = 0;
        clamped = false;
        if (velocity == 0f || Float.isNaN(velocity)) {
            return;
        }
        double deceleration = Math.log(INFLEXION * Math.abs(velocity) / frictionTimesCoefficient);
        double decelMinusOne = DECELERATION_RATE - 1.0;
        splineNanos = (long) (1e9 * Math.exp(deceleration / decelMinusOne));
        distance = Math.signum(velocity)
                * frictionTimesCoefficient * Math.exp(DECELERATION_RATE / decelMinusOne * deceleration);
        durationNanos = splineNanos;
        double unclamped = start + distance;
        float bound = unclamped < min ? min : unclamped > max ? max : Float.NaN;
        if (Float.isNaN(bound)) {
            end = (float) unclamped;
            return;
        }
        double fraction = (bound - start) / distance;
        if (fraction <= 0) {
            distance = 0;
            splineNanos = 0;
            durationNanos = 0;
            return;
        }
        durationNanos = (long) (splineNanos * timeOf(parameterForPosition(fraction)));
        end = bound;
        clamped = true;
    }

    void endAt(float target) {
        if (clamped || Math.abs(distance) < 1.0 || Math.abs(target - end) > 1f) {
            return;
        }
        distance = (double) target - start;
        end = target;
    }

    float positionAt(long elapsedNanos) {
        if (elapsedNanos <= 0) {
            return start;
        }
        if (elapsedNanos >= durationNanos) {
            return end;
        }
        double time = (double) elapsedNanos / splineNanos;
        return (float) (start + distance * positionOf(parameterForTime(time)));
    }

    boolean isFinishedAt(long elapsedNanos) {
        return elapsedNanos >= durationNanos;
    }

    long durationNanos() {
        return durationNanos;
    }

    float end() {
        return end;
    }

    static double timeOf(double x) {
        return 3.0 * x * (1.0 - x) * ((1.0 - x) * P1 + x * P2) + x * x * x;
    }

    static double positionOf(double x) {
        return 3.0 * x * (1.0 - x) * ((1.0 - x) * START_TENSION + x) + x * x * x;
    }

    private static double parameterForTime(double time) {
        double low = 0.0;
        double high = 1.0;
        for (int i = 0; i < SOLVE_STEPS; i++) {
            double mid = (low + high) * 0.5;
            if (timeOf(mid) < time) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return (low + high) * 0.5;
    }

    private static double parameterForPosition(double position) {
        double low = 0.0;
        double high = 1.0;
        for (int i = 0; i < SOLVE_STEPS; i++) {
            double mid = (low + high) * 0.5;
            if (positionOf(mid) < position) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return (low + high) * 0.5;
    }
}
