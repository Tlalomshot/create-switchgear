package com.switchgear.device;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.george_vi.electroenergetics.simulation.electrical_properties.MicroTickingElectricalProperties;
import com.switchgear.compat.Cee;

/**
 * The magnetizing current of a motor, or the current of a capacitor bank. The simulation has too few samples in a period
 * for real coils and capacitors, so the current is calculated from the rotating field, which is known one tick ahead.
 */
public class ReactiveLoad {
    /** How strongly the branch resists sudden changes, in multiples of its current. */
    private final double stiffness;
    /** Below 1, so that the voltage fades away when the supply is gone. */
    private final double hold;
    private final double[][] expected = new double[3][];
    private final double[][] lagging = new double[3][];
    private int samples;
    /** A supply does not fade by itself. If the voltage does, there is none, and the branch must not keep it up. */
    private static final double FADING = 0.96;
    private static final int PAUSE = 10;
    /** Of the active power that it should take. Below it nothing feeds the line: the branch only gets back what it gives. */
    private static final double FED = 0.3;
    private static final int UNFED_TICKS = 3;
    private int unfed;
    /** What was connected in this tick, 0 without the reactive part. */
    private double lastSiemens;
    private double lastConductance;
    private double lastSquare;
    private int fading;
    private int pause;

    public ReactiveLoad(double stiffness, double hold) {
        this.stiffness = stiffness;
        this.hold = hold;
    }

    /** Part of the reactive current that it also draws as an active one. */
    public double losses() {
        return stiffness * (1 - hold);
    }

    /**
     * Behind an open switch the current of the branch is its own, so it could even grow. Capacitors are too stiff to see
     * it like that, they fade by themselves.
     */
    private boolean isFed(double[][] volts) {
        if (lastSiemens == 0 || stiffness > 5)
            return true;
        double strength = Math.abs(lastSiemens), power = 0, wanted = 0;
        for (int i = 0; i < 3; i++)
            for (int s = 0; s < Math.min(volts[i].length, expected[i].length); s++) {
                double v = volts[i][s];
                power += v * (v * (stiffness * strength + lastConductance) + lastSiemens * lagging[i][s] - hold * expected[i][s] * stiffness * strength);
                wanted += v * v * (lastConductance + losses() * strength);
            }
        return power >= FED * wanted;
    }

    /** To be called in every tick with the voltages of the three branches. */
    public void follow(double[] a, double[] b, double[] c, RotatingField field) {
        unfed = isFed(new double[][]{a, b, c}) ? 0 : unfed + 1;
        samples = field.rotates() ? Math.min(a.length, Math.min(b.length, c.length)) : 0;
        if (samples == 0)
            return;
        double square = 0;
        for (int s = 0; s < samples; s++)
            square += (a[s] * a[s] + b[s] * b[s] + c[s] * c[s]) / samples;
        fading = square < lastSquare * FADING * FADING ? fading + 1 : 0;
        lastSquare = square;
        if (fading >= 2 || unfed >= UNFED_TICKS)
            pause = PAUSE;
        if (pause > 0) {
            pause--;
            samples = 0;
            return;
        }
        double step = Math.toRadians(field.rpm() * RotatingField.degreesPerTick(1, samples));
        double cos = Math.cos(step);
        double sin = Math.sin(step);
        double direction = Math.signum(field.rpm());
        for (int i = 0; i < 3; i++) {
            expected[i] = new double[samples];
            lagging[i] = new double[samples];
        }
        for (int s = 0; s < samples; s++) {
            double alpha = (2 * a[s] - b[s] - c[s]) / 3;
            double beta = (b[s] - c[s]) / Math.sqrt(3);
            double nextAlpha = alpha * cos - beta * sin;
            double nextBeta = alpha * sin + beta * cos;
            phases(expected, s, nextAlpha, nextBeta);
            phases(lagging, s, nextBeta * direction, -nextAlpha * direction);
        }
    }

    private static void phases(double[][] to, int s, double alpha, double beta) {
        to[0][s] = alpha;
        to[1][s] = -alpha / 2 + beta * Math.sqrt(3) / 2;
        to[2][s] = -alpha / 2 - beta * Math.sqrt(3) / 2;
    }

    /**
     * There can only be one bridge between two nodes, so this includes the active part.
     *
     * @param siemens    positive for a coil, negative for a capacitor
     * @param resistance parallel to it
     */
    public void bridge(BridgeCollector bridges, InWorldNode[] from, InWorldNode[] to, double siemens, double resistance) {
        boolean ready = samples > 0 && Math.abs(siemens) > 1e-7;
        lastSiemens = ready ? siemens : 0;
        lastConductance = 1 / resistance;
        for (int i = 0; i < 3; i++)
            bridges.bridge(from[i], to[i], ready ? new Branch(expected[i], lagging[i], siemens, resistance) : ElectricalProperties.resistor(resistance));
    }

    private class Branch extends MicroTickingElectricalProperties {
        private final double[] expected;
        private final double[] lagging;
        private final double siemens;

        Branch(double[] expected, double[] lagging, double siemens, double parallel) {
            this.expected = expected;
            this.lagging = lagging;
            this.siemens = siemens;
            this.resistance = 1 / (stiffness * Math.abs(siemens) + 1 / parallel);
        }

        @Override
        public void tick(double[] allVoltages, int microTick, int totalMicroTicks, int n1, int n2) {
            int s = Math.min(microTick, expected.length - 1);
            currentSource = Cee.source(siemens * lagging[s] - hold * expected[s] * stiffness * Math.abs(siemens));
        }
    }
}