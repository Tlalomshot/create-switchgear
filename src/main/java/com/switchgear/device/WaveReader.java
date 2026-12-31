package com.switchgear.device;

/**
 * Reads voltage and frequency from the few samples that the simulation has in a tick. At 50 Hz there are only about three in a
 * period, too few to look for its ends or its peak. But three samples in a row tell exactly how fast a sine wave turns.
 */
public class WaveReader {
    /** With fewer samples in a tick, those of this many ticks are put together. */
    private static final int LEAST = RotatingField.REAL_AC_SAMPLES, TOGETHER = 10;
    /** [ticks] that the last reading stays when a tick was missed or came twice */
    private static final int PATIENCE = 30;
    /** [degrees] between two samples. Below, it is DC that changes a bit. Above, nobody knows how fast it is. */
    private static final double SLOWEST = 1.5, FASTEST = 178;
    /** Share of the wave that may be something else than a sine, such as harmonics */
    private static final double OTHERS = 0.2, OTHERS_TOGETHER = 0.002;
    /** [degrees] Below, ten samples show less than a period, and a missed tick hardly bends it. */
    private static final double SLOW = 60, OTHERS_SLOW = 1e-6;
    /** [V] as in Electro Energetics */
    private static final double WEAKEST = 8;
    /** Share of the last tick that still counts in this one */
    private static final double MEMORY = 0.6;

    private double products;
    private double squares;
    private double hertz;
    private double volts;
    private double[] past = {};
    private int waiting;

    /** @param v samples of one tick. @return whether they are AC that can be read. Otherwise nothing is known. */
    public boolean add(double[] v) {
        return v.length < LEAST ? v.length > 0 && addFew(v) : read(v, v.length, OTHERS);
    }

    /** The devices of this mod turn their field slower then, see {@link RotatingField#degreesPerTick}. */
    private boolean addFew(double[] v) {
        double[] all = java.util.Arrays.copyOf(past, past.length + v.length);
        System.arraycopy(v, 0, all, past.length, v.length);
        past = all.length > TOGETHER ? java.util.Arrays.copyOfRange(all, all.length - TOGETHER, all.length) : all;
        double low = java.util.Arrays.stream(past).min().orElse(0), high = java.util.Arrays.stream(past).max().orElse(0);
        if (past.length < TOGETHER || high - low < WEAKEST) {
            waiting = 0;
            return forget();
        }
        double hertz = this.hertz, volts = this.volts;
        products = squares = 0;
        if (read(past, v.length, OTHERS_TOGETHER)) {
            waiting = PATIENCE;
            return true;
        }
        this.hertz = hertz;
        this.volts = volts;
        return --waiting > 0;
    }

    /** @param inTick how many samples a tick has. @param others what else than a sine there may be. A missed tick bends it. */
    private boolean read(double[] v, int inTick, double others) {
        products *= MEMORY;
        squares *= MEMORY;
        double top = 0;
        for (double one : v)
            top = Math.max(top, Math.abs(one));
        if (top < WEAKEST)
            return forget();
        // Between neighbours, so that DC below the wave does not matter. For a sine, a[i-1] + a[i+1] = 2 cos(step) a[i].
        for (int i = 1; i < v.length - 2; i++) {
            double before = v[i] - v[i - 1], here = v[i + 1] - v[i], after = v[i + 2] - v[i + 1];
            products += here * (before + after);
            squares += 2 * here * here;
        }
        double step = squares < 1e-9 ? 0 : Math.toDegrees(Math.acos(Math.clamp(products / squares, -1, 1)));
        if (!(step > SLOWEST && step < FASTEST))
            return forget();
        double[] wave = fit(v, Math.toRadians(step));
        // An average above the peak is a piece of a wave that was taken for a much bigger one.
        if (wave == null || wave[0] + wave[2] > top * top || wave[1] > wave[0] * (others == OTHERS_TOGETHER && step < SLOW ? OTHERS_SLOW : others))
            return forget();
        hertz = step * inTick / RotatingField.degreesPerTick(1, inTick) * 0.15625;
        // A whole period does not fit into a tick, so the average is that of the wave and not that of its samples.
        double now = Math.sqrt(wave[0] + wave[1] + wave[2]);
        volts = volts == 0 || Math.abs(now - volts) > volts * 0.05 ? now : volts * MEMORY + now * (1 - MEMORY);
        return true;
    }

    private boolean forget() {
        volts = hertz = products = squares = 0;
        return false;
    }

    /** @return mean squares of the sine, of what is left of the wave, and of its DC, or null */
    private static double[] fit(double[] v, double step) {
        double[][] m = new double[3][4];
        for (int i = 0; i < v.length; i++) {
            double[] row = {Math.cos(step * i), Math.sin(step * i), 1};
            for (int a = 0; a < 3; a++) {
                for (int b = 0; b < 3; b++)
                    m[a][b] += row[a] * row[b];
                m[a][3] += row[a] * v[i];
            }
        }
        for (int a = 0; a < 3; a++) {
            int best = a;
            for (int b = a + 1; b < 3; b++)
                if (Math.abs(m[b][a]) > Math.abs(m[best][a]))
                    best = b;
            double[] row = m[best];
            m[best] = m[a];
            m[a] = row;
            if (Math.abs(row[a]) < 1e-9)
                return null;
            for (int b = 0; b < 3; b++)
                if (b != a) {
                    double share = m[b][a] / row[a];
                    for (int c = a; c < 4; c++)
                        m[b][c] -= share * row[c];
                }
        }
        double cos = m[0][3] / m[0][0], sin = m[1][3] / m[1][1], dc = m[2][3] / m[2][2], rest = 0;
        for (int i = 0; i < v.length; i++)
            rest += Math.pow(v[i] - cos * Math.cos(step * i) - sin * Math.sin(step * i) - dc, 2) / v.length;
        return new double[]{(cos * cos + sin * sin) / 2, rest, dc * dc};
    }

    public double hertz() {
        return hertz;
    }

    /** RMS */
    public double volts() {
        return volts;
    }
}