package com.switchgear.device;

import com.george_vi.electroenergetics.foundation.RMSHolder;

/** Voltage, current, active and reactive power of a three phase line. */
public class ThreePhaseMeter {
    private final RMSHolder[] volts = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final RMSHolder[] amps = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final RotatingField field = new RotatingField();
    private double watts;
    private double vars;

    /**
     * @param v samples of the voltages against the neutral, by phase
     * @param a samples of the currents towards the load, by phase
     */
    public void add(double[][] v, double[][] a) {
        int count = Integer.MAX_VALUE;
        for (int k = 0; k < 3; k++)
            count = Math.min(count, Math.min(v[k].length, a[k].length));
        double p = 0;
        double q = 0;
        for (int k = 0; k < 3; k++) {
            double u2 = 0;
            double i2 = 0;
            for (int s = 0; s < count; s++) {
                u2 += v[k][s] * v[k][s];
                i2 += a[k][s] * a[k][s];
                p += v[k][s] * a[k][s] / count;
                // The voltage between the other two phases lags by 90 degrees, like the current of an inductor.
                q += a[k][s] * (v[(k + 1) % 3][s] - v[(k + 2) % 3][s]) / Math.sqrt(3) / count;
            }
            volts[k].add(count == 0 ? 0 : Math.sqrt(u2 / count));
            amps[k].add(count == 0 ? 0 : Math.sqrt(i2 / count));
        }
        field.add(v[0], v[1], v[2]);
        watts += (p - watts) * 0.15;
        vars += ((field.rotates() ? q * Math.signum(field.rpm()) : 0) - vars) * 0.15;
    }

    public double volts(int phase) {
        return volts[phase].get();
    }

    public double amps(int phase) {
        return amps[phase].get();
    }

    public double watts() {
        return watts;
    }

    /** Positive for motors, negative for capacitors. */
    public double vars() {
        return vars;
    }

    public double hertz() {
        return Math.abs(field.rpm()) * 0.15625;
    }

    public static double powerFactor(double watts, double vars) {
        double apparent = Math.hypot(watts, vars);
        return apparent < 5 ? 1 : Math.abs(watts) / apparent;
    }
}