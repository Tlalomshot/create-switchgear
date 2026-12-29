package com.switchgear.motor;

import java.util.Random;

/**
 * What a motor sounds like, in loops that are mixed by its load and speed. Calculated, so there is no recording in the mod.
 * How loud the frequencies are compared with each other was measured at real three-phase motors.
 */
public enum MotorWave {
    /** The iron at twice the frequency of the grid. Made for 50 Hz. */
    HUM {
        @Override
        double[] make() {
            Spectrum s = new Spectrum(3);
            double[] loud = {0, -4, -5, -6, -18, -18, -22, -24, -28, -26, -27, -24, -23, -25, -26, -30, -30, -28, -30, -32};
            for (int k = 0; k < loud.length; k++)
                s.tone(100 * (k + 1), loud[k], 0);
            s.tone(50, -15, 0);
            s.noise(-24, new double[]{60, -8, 250, 0, 1000, -4, 2500, -6, 6000, -16});
            return s.wave();
        }
    },
    /** Air, bearings, and the rotor that is never quite in balance. Made for half of the full speed, because sounds can be played at most twice as fast. */
    FAN {
        @Override
        double[] make() {
            Spectrum s = new Spectrum(11);
            s.noise(0, new double[]{30, -16, 45, -8, 80, -3, 160, -1, 300, -3, 600, -7, 1200, -11, 2400, -13, 4000, -14, 5500, -20, 9000, -36});
            s.tone(12.5, -14, 0.3);
            s.tone(25, -9, 0.3);
            // The blades
            s.tone(87.5, -9, 0.5);
            s.tone(175, -15, 0.7);
            double[] wave = s.wave();
            flutter(wave, 12, 2, 9, 0.09);
            return wave;
        }
    },
    /** The bars of the rotor pass the slots of the stator: the whine that climbs when a motor starts. Made for half of the full speed. */
    WHINE {
        @Override
        double[] make() {
            return whine(1);
        }
    },
    /** The same while it is slow. Made for 15 % of the full speed. */
    LOW_WHINE {
        @Override
        double[] make() {
            return whine(LOW * 2);
        }
    },
    /** The iron under the current of a motor that starts, or that cannot turn. Made for 50 Hz. */
    STRAIN {
        @Override
        double[] make() {
            Spectrum s = new Spectrum(5);
            double[] loud = {0, -2, -2, -3, -9, -7, -11, -10, -14, -13, -16, -15, -15, -17, -18, -20, -20, -22, -23, -25, -26, -26, -28, -30};
            for (int k = 0; k < loud.length; k++)
                s.tone(100 * (k + 1), loud[k], 0.25);
            for (int k = 0; k < 10; k++)
                s.tone(100 * k + 50, -14 - k, 0.5);
            s.noise(-7, new double[]{60, -9, 200, -1, 400, 0, 1000, -5, 2500, -8, 5000, -14, 9000, -30});
            double[] wave = s.wave();
            // The rotor slips through the field and rattles everything that is loose.
            flutter(wave, 15, 4, 14, 0.2);
            return wave;
        }
    },
    /** The jerk of the housing on its feet when the voltage arrives. Not a loop. */
    KICK {
        @Override
        double[] make() {
            int length = RATE * 2 / 5;
            Random random = new Random(21);
            double[] wave = new double[length];
            double dull = 0, duller = 0;
            for (int i = 0; i < length; i++) {
                double t = i / (double) RATE;
                dull += (random.nextDouble() * 2 - 1 - dull) * 0.16;
                duller += (dull - duller) * 0.3;
                wave[i] = Math.sin(2 * Math.PI * (52 * t + 0.35 * (1 - Math.exp(-t * 40)))) * Math.exp(-t * 14)
                        + 0.35 * Math.sin(2 * Math.PI * 131 * t) * Math.exp(-t * 24) + 0.2 * Math.sin(2 * Math.PI * 317 * t) * Math.exp(-t * 34)
                        + 3 * duller * Math.exp(-t * 42);
                wave[i] *= Math.min(1, t / 0.002) * Math.min(1, (length - 1 - i) / (RATE * 0.05));
            }
            return wave;
        }
    };

    public static final int RATE = 44_100;
    /** Three seconds. A power of two for the transform. */
    private static final int LENGTH = 1 << 17;

    /** The speed that the low whine is made for. It reaches twice as high, where the other one takes over at a quarter. */
    private static final double LOW = 0.15;

    abstract double[] make();

    public boolean loops() {
        return this != KICK;
    }

    /** @return the sound, from -1 to 1. Everything in a loop repeats a whole number of times, so that the end fits to the beginning. */
    public float[] samples() {
        double[] wave = make();
        double highest = 1e-9;
        for (double value : wave)
            highest = Math.max(highest, Math.abs(value));
        float[] samples = new float[wave.length];
        for (int i = 0; i < samples.length; i++)
            samples[i] = (float) (wave[i] * 0.9 / highest);
        return samples;
    }

    private static double[] whine(double share) {
        Spectrum s = new Spectrum(7);
        double[] hertz = {137, 275, 412, 463, 550, 637, 725, 1100, 1187, 1650};
        double[] loud = {-13, -9, -11, -5, 0, -4, -12, -12, -16, -21};
        for (int k = 0; k < hertz.length; k++)
            s.tone(hertz[k] * share, loud[k], 0.35);
        s.noise(-16, new double[]{100 * share, -20, 300 * share, -4, 550 * share, 0, 900 * share, -4, 2200 * share, -14, 5000 * share, -34});
        double[] wave = s.wave();
        flutter(wave, 9, 1, 6, 0.12);
        return wave;
    }

    /** Makes it louder and quieter without a rhythm, as nothing in a motor is perfectly even. */
    private static void flutter(double[] wave, int seed, double from, double to, double depth) {
        Spectrum s = new Spectrum(seed);
        s.noise(0, new double[]{from, 0, to, 0});
        double[] slow = s.wave();
        double square = 0;
        for (double value : slow)
            square += value * value / slow.length;
        for (int i = 0; i < wave.length; i++)
            wave[i] *= Math.max(0.2, 1 + depth * slow[i] / Math.sqrt(square));
    }

    /** Loudness of frequencies in decibels, to be made to a loop. */
    private static class Spectrum {
        private final double[] re = new double[LENGTH], im = new double[LENGTH];
        private final Random random;

        Spectrum(int seed) {
            random = new Random(seed);
        }

        private void add(int bin, double loud) {
            if (bin <= 0 || bin >= LENGTH / 2)
                return;
            double angle = random.nextDouble() * 2 * Math.PI;
            re[bin] += loud * Math.cos(angle);
            im[bin] += loud * Math.sin(angle);
        }

        /** @param wide [Hz] A real tone is never perfectly still. */
        void tone(double hertz, double decibels, double wide) {
            double loud = Math.pow(10, decibels / 20), each = RATE / (double) LENGTH;
            int around = (int) Math.ceil(2 * wide / each), middle = (int) Math.round(hertz / each);
            double sum = 0;
            for (int i = -around; i <= around; i++)
                sum += bell(i * each, wide);
            for (int i = -around; i <= around; i++)
                add(middle + i, loud * bell(i * each, wide) / Math.sqrt(sum));
        }

        private static double bell(double off, double wide) {
            return off == 0 ? 1 : Math.exp(-off * off / (2 * wide * wide));
        }

        /** @param points frequency and loudness of an octave there, again and again. It is a straight line between them, and silent outside. */
        void noise(double decibels, double[] points) {
            for (int bin = 1; bin < LENGTH / 2; bin++) {
                double hertz = bin * RATE / (double) LENGTH;
                for (int k = 0; k + 3 < points.length; k += 2)
                    if (hertz >= points[k] && hertz < points[k + 2]) {
                        double share = Math.log(hertz / points[k]) / Math.log(points[k + 2] / points[k]);
                        double loud = Math.pow(10, (decibels + points[k + 1] + (points[k + 3] - points[k + 1]) * share) / 20);
                        // An octave has more of these the higher it is.
                        add(bin, loud * random.nextGaussian() / Math.sqrt(0.7 * bin));
                    }
            }
        }

        /** The inverse Fourier transform. */
        double[] wave() {
            for (int i = 1, j = 0; i < LENGTH; i++) {
                int bit = LENGTH >> 1;
                for (; (j & bit) != 0; bit >>= 1)
                    j ^= bit;
                j ^= bit;
                if (i < j) {
                    double r = re[i], m = im[i];
                    re[i] = re[j];
                    im[i] = im[j];
                    re[j] = r;
                    im[j] = m;
                }
            }
            for (int size = 2; size <= LENGTH; size <<= 1) {
                int half = size / 2;
                for (int k = 0; k < half; k++) {
                    double c = Math.cos(2 * Math.PI * k / size), s = Math.sin(2 * Math.PI * k / size);
                    for (int i = k; i < LENGTH; i += size) {
                        double r = re[i + half] * c - im[i + half] * s, m = re[i + half] * s + im[i + half] * c;
                        re[i + half] = re[i] - r;
                        im[i + half] = im[i] - m;
                        re[i] += r;
                        im[i] += m;
                    }
                }
            }
            return re;
        }
    }

    // ---- mixing

    /** From 0.35 at 1 kW to 0.68 at 160 kW */
    private static double size(double watts) {
        return Math.max(0.3, 0.35 + 0.15 * Math.log10(watts / 1000));
    }

    /** [blocks] */
    public static int range(double watts) {
        return (int) Math.round(Math.max(8, 9 + 7 * Math.log10(watts / 1000)));
    }

    /** From 0 to 1 between two speeds */
    private static double between(double speed, double from, double to) {
        double share = Math.max(0, Math.min(1, (speed - from) / (to - from)));
        return share * share * (3 - 2 * share);
    }

    /**
     * @param amps   compared with the rated current, 0 without power
     * @param speed  compared with 256 RPM
     * @param strain from 0 to 1
     */
    public float volume(double watts, double amps, double speed, double strain) {
        double whine = amps <= 0 ? 0.03 : 0.16 + 0.08 * Math.min(1, amps) + 0.42 * Math.sqrt(strain);
        return (float) (size(watts) * switch (this) {
            case HUM -> amps <= 0 ? 0 : 0.2 + 0.25 * Math.min(1, amps);
            case FAN -> 0.95 * Math.pow(Math.min(1, speed), 1.4);
            case WHINE -> whine * between(speed * deep(watts), 0.25, 0.29);
            case LOW_WHINE -> whine * between(speed * deep(watts), 0.03, 0.09) * (1 - between(speed * deep(watts), 0.25, 0.29));
            case STRAIN -> 0.85 * Math.pow(strain, 0.7);
            case KICK -> 0.5 + 0.5 * Math.min(1, amps / 4);
        });
    }

    /** The big ones sound deeper. */
    private static double deep(double watts) {
        return Math.pow(1500 / Math.max(1500, watts), 0.07);
    }

    /** @param frequency compared with 50 Hz */
    public float pitch(double watts, double frequency, double speed) {
        return (float) Math.max(0.5, Math.min(2, switch (this) {
            case HUM, STRAIN -> frequency;
            case FAN, WHINE -> 2 * speed * deep(watts);
            case LOW_WHINE -> speed / LOW * deep(watts);
            case KICK -> 0.6 + 0.6 * deep(watts);
        }));
    }
}