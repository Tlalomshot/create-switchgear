package com.switchgear.motor;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.switchgear.device.ReactiveLoad;
import com.switchgear.device.RotatingField;

/**
 * The winding of Dahlander: a delta whose three sides have a terminal in their middle. Fed at the corners, both halves
 * of a side carry the same current, which makes twice as many poles and half the speed. Fed in the middles, with the
 * corners joined, the current of one half runs backwards. All six halves are real branches, so that a wrong contactor
 * does here what it does in a cabinet.
 */
class TwoSpeedWinding {
    static final int OFF = 0;
    static final int LOW = 1;
    static final int HIGH = 2;
    /** Both at once, or fed in the middles without joining the corners. */
    static final int MIXED = 3;

    /** [V] of a side, and of a half against the star point */
    static final double LOW_VOLTS = 400;
    static final double HIGH_VOLTS = 230;
    private static final double MIXED_SHARE = 0.25;

    private final RotatingField low = new RotatingField();
    private final RotatingField high = new RotatingField();
    private final ReactiveLoad first = new ReactiveLoad(2, 0.9);
    private final ReactiveLoad second = new ReactiveLoad(2, 0.9);
    private int speed;
    /** [ticks] without any voltage */
    private int dead;

    /** @param corners 1U, 1V, 1W. @param middles 2U, 2V, 2W, each between its corner and the next one */
    void bridge(BridgeCollector bridges, InWorldNode[] corners, InWorldNode[] middles, double siemens, double resistance) {
        first.bridge(bridges, corners, middles, siemens, resistance);
        second.bridge(bridges, middles, new InWorldNode[]{corners[1], corners[2], corners[0]}, siemens, resistance);
    }

    void measure(SimulationResults results, InWorldNode[] corners, InWorldNode[] middles) {
        double[][] corner = new double[3][], middle = new double[3][];
        int count = Integer.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            corner[i] = results.getVoltages(corners[i]);
            middle[i] = results.getVoltages(middles[i]);
            count = Math.min(count, Math.min(corner[i].length, middle[i].length));
        }
        double[][] a = new double[3][count], b = new double[3][count], side = new double[3][count], star = new double[3][count];
        for (int i = 0; i < 3; i++)
            for (int s = 0; s < count; s++) {
                a[i][s] = corner[i][s] - middle[i][s];
                b[i][s] = middle[i][s] - corner[(i + 1) % 3][s];
                side[i][s] = a[i][s] + b[i][s];
                star[i][s] = (b[i][s] - a[i][s]) / 2;
            }
        low.add(side[0], side[1], side[2]);
        high.add(star[0], star[1], star[2]);
        // The fields remember the last ticks. After a change, the wrong speed would mean far too much current.
        double slow = volts(side) / LOW_VOLTS, fast = volts(star) / HIGH_VOLTS;
        dead = Math.max(slow, fast) < 0.03 ? dead + 1 : 0;
        if (dead == 0)
            speed = Math.min(slow, fast) > MIXED_SHARE * Math.max(slow, fast) ? MIXED : slow > fast ? LOW : HIGH;
        else if (dead > 3)
            speed = OFF;
        first.follow(a[0], a[1], a[2], field());
        second.follow(b[0], b[1], b[2], field());
    }

    /** RMS voltage of a phase in this tick alone. */
    private static double volts(double[][] v) {
        double square = 0;
        int count = v[0].length;
        for (int s = 0; s < count; s++) {
            double alpha = (2 * v[0][s] - v[1][s] - v[2][s]) / 3, beta = (v[1][s] - v[2][s]) / Math.sqrt(3);
            square += (alpha * alpha + beta * beta) / 2 / count;
        }
        return Math.sqrt(square);
    }

    int speed() {
        return speed;
    }

    /** Of the speed that it runs with. */
    RotatingField field() {
        return speed == HIGH ? high : low;
    }

    double losses() {
        return first.losses();
    }
}
