package com.switchgear.device;

import com.george_vi.electroenergetics.config.CEEConfigs;

/** Finds voltage, speed and direction of a three phase system by following its space vector. */
public class RotatingField {
    /** The simulation needs this many samples per tick to show the real frequency of an alternator. */
    public static final int REAL_AC_SAMPLES = 8;
    private static final double MEMORY = 0.75;

    /** Share of the last tick that still counts in this one. */
    private final double memory;

    private double lastAlpha;
    private double lastBeta;
    private double cross;
    private double dot;
    private double length;
    private double square;
    private int samples = 1;

    public RotatingField() {
        this(MEMORY);
    }

    /** @param memory 0 for a clean field whose changes have to show at once */
    public RotatingField(double memory) {
        this.memory = memory;
    }

    /** The angle a machine with the given speed turns the field by in one tick. */
    public static double degreesPerTick(double rpm, int samples) {
        // 40 Hz at 256 RPM, like the alternators of Electro Energetics. With fewer samples nobody could tell the
        // direction of such a field, so the devices of this mod agree on a slower one.
        return rpm * (samples >= REAL_AC_SAMPLES ? 0.15625 * 360 / 20 : 0.3);
    }

    public static boolean showsRealAc() {
        return CEEConfigs.server().simulationConfig.microTicks.get() >= REAL_AC_SAMPLES;
    }

    /** Samples of the three phase voltages in this tick. */
    public void add(double[] a, double[] b, double[] c) {
        cross *= memory;
        dot *= memory;
        length *= memory;
        int count = Math.min(a.length, Math.min(b.length, c.length));
        if (count == 0) {
            square *= memory;
            lastAlpha = lastBeta = 0;
            return;
        }
        samples = count;
        double sum = 0;
        for (int i = 0; i < count; i++) {
            double alpha = (2 * a[i] - b[i] - c[i]) / 3;
            double beta = (b[i] - c[i]) / Math.sqrt(3);
            cross += lastAlpha * beta - lastBeta * alpha;
            dot += lastAlpha * alpha + lastBeta * beta;
            length += Math.hypot(lastAlpha, lastBeta) * Math.hypot(alpha, beta);
            sum += (alpha * alpha + beta * beta) / 2;
            lastAlpha = alpha;
            lastBeta = beta;
        }
        square = square * memory + sum / count * (1 - memory);
    }

    /** RMS voltage between a phase and the star point. */
    public double volts() {
        return Math.sqrt(square);
    }

    /** With a missing phase, or on DC, the field does not rotate. */
    public boolean rotates() {
        if (volts() < 5 || Math.hypot(cross, dot) < length * 0.7)
            return false;
        double degrees = Math.abs(Math.toDegrees(Math.atan2(cross, dot)));
        return degrees > 0.5 && degrees < 170;
    }

    /** Negative if two phases are swapped. */
    public double rpm() {
        return rotates() ? Math.toDegrees(Math.atan2(cross, dot)) * samples / degreesPerTick(1, samples) : 0;
    }
}