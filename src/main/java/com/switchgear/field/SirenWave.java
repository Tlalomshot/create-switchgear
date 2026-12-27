package com.switchgear.field;

import java.util.Random;

/**
 * The sound of a siren with a motor: two rings of holes chop the air into two tones a third apart. They start low, and
 * then rise and fall with the speed of the rotor. Calculated, so there is no recording in the mod.
 */
public class SirenWave {
    public static final int RATE = 44_100;
    /** [s] until the rotor is fast */
    private static final double START = 1.8;
    /** [s] from one high tone to the next */
    private static final double PERIOD = 3.6;
    private static final double LOW = 430;
    private static final double HIGH = 780;
    /** Holes of the second ring for every one of the first. */
    private static final double SECOND = 6 / 5d;
    private static final float[] RING = ring();

    private final Random random = new Random(7);
    /** Comes back from the walls. */
    private final float[] echo = new float[RATE / 2];
    private int at;
    private double first;
    private double second;
    private double air;
    private double low;
    private long time;

    /** One hole passing. The loud overtones between 1 and 3 kHz are the horn. */
    private static float[] ring() {
        double[] overtones = {1, 0.75, 0.62, 0.4, 0.22, 0.12, 0.06};
        float[] wave = new float[2048];
        for (int i = 0; i < wave.length; i++)
            for (int k = 0; k < overtones.length; k++)
                wave[i] += (float) (overtones[k] * Math.sin(2 * Math.PI * (k + 1) * i / wave.length + k * 0.6));
        float highest = 0;
        for (float value : wave)
            highest = Math.max(highest, Math.abs(value));
        for (int i = 0; i < wave.length; i++)
            wave[i] /= highest;
        return wave;
    }

    /** [Hz] of the first ring, at a time in seconds */
    public static double pitch(double seconds) {
        if (seconds < START) {
            double rest = 1 - seconds / START;
            return 90 + (HIGH - 90) * (1 - rest * rest);
        }
        return LOW + (HIGH - LOW) * (0.5 + 0.5 * Math.cos(2 * Math.PI * (seconds - START) / PERIOD));
    }

    private static double read(double phase) {
        double index = phase * RING.length;
        int i = (int) index;
        double part = index - i;
        return RING[i & RING.length - 1] * (1 - part) + RING[i + 1 & RING.length - 1] * part;
    }

    /** @return the next sample, from -1 to 1 */
    public float next() {
        double seconds = time++ / (double) RATE;
        double pitch = pitch(seconds);
        first = (first + pitch / RATE) % 1;
        second = (second + pitch * SECOND / RATE) % 1;
        // The air that is blown through the holes, louder with the speed.
        air += (random.nextDouble() * 2 - 1 - air) * 0.25;
        double speed = pitch / HIGH;
        double value = (0.55 * read(first) + 0.45 * read(second) + 0.12 * air) * Math.min(1, 0.15 + speed);
        // The horn does not carry the lowest tones.
        low += (value - low) * 0.03;
        value = Math.tanh((value - low) * 1.5) * 0.7;
        value += 0.2 * echo[(at + echo.length - RATE * 11 / 100) % echo.length] + 0.1 * echo[(at + echo.length - RATE * 29 / 100) % echo.length];
        echo[at] = (float) value;
        at = (at + 1) % echo.length;
        return (float) Math.max(-1, Math.min(1, value * Math.min(1, seconds * 20)));
    }
}
