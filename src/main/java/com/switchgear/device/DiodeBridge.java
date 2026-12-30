package com.switchgear.device;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.electrical_properties.MicroTickingElectricalProperties;
import com.switchgear.compat.Cee;

/**
 * Four diodes, of which two conduct at a time. The diode of Electro Energetics is made for some milliamperes.
 * The circuit is solved once per sample, so the next one is guessed from the last two: that way it changes over in time.
 */
class DiodeBridge {
    /** [V] and [Ohm] of one diode */
    private static final double DROP = 0.7;
    private static final double RESISTANCE = 0.01;
    private static final double BLOCKING = 1_000_000;

    /** From an AC terminal to plus, or from minus to an AC terminal */
    private class Diode extends MicroTickingElectricalProperties {
        /** 1 if it conducts while the first AC terminal is the positive one, otherwise -1 */
        final int direction;
        /** [V] in the last sample, and in the one before */
        double last;
        double before;

        Diode(int direction) {
            this.direction = direction;
        }

        @Override
        public void tick(double[] voltages, int microTick, int microTicks, int from, int to) {
            choose(microTick);
            boolean on = conducting == direction;
            resistance = on ? RESISTANCE : BLOCKING;
            currentSource = on ? Cee.source(-DROP / RESISTANCE) : 0;
        }

        @Override
        public void afterTick(double[] voltages, int from, int to, int microTick, int microTicks) {
            before = last;
            last = voltages[from * microTicks + microTick] - voltages[to * microTicks + microTick];
            chosen = -1;
            if (conducting == direction) {
                double current = (last - DROP) / RESISTANCE;
                squares += current * current / microTicks / 2;
            }
        }
    }

    private final Diode[] diodes = {new Diode(1), new Diode(1), new Diode(-1), new Diode(-1)};
    /** 0 while all of them block. Two diodes at the same side never conduct together, that would be a short circuit. */
    private int conducting;
    /** Samples since the last change */
    private int since;
    /** [A^2] Mean square of the current in this tick */
    private double squares;
    /** The sample that the diodes have agreed on */
    private int chosen = -1;

    void connect(BridgeCollector bridges, InWorldNode ac1, InWorldNode ac2, InWorldNode plus, InWorldNode minus) {
        chosen = -1;
        squares = 0;
        bridges.bridge(ac1, plus, diodes[0]);
        bridges.bridge(minus, ac2, diodes[1]);
        bridges.bridge(ac2, plus, diodes[2]);
        bridges.bridge(minus, ac1, diodes[3]);
    }

    /** @return [A] RMS in the last tick */
    double current() {
        return Math.sqrt(squares);
    }

    /** @return the voltage over both diodes of a pair in the next sample */
    private double guess(int direction) {
        double last = 0, before = 0;
        for (Diode diode : diodes)
            if (diode.direction == direction) {
                last += diode.last;
                before += diode.before;
            }
        return 2 * last - before;
    }

    private void choose(int microTick) {
        if (chosen == microTick)
            return;
        chosen = microTick;
        since++;
        if (conducting != 0) {
            // It goes on until the current would turn around. Right after a change there is only one sample of it.
            double next = since > 2 ? guess(conducting) : 0;
            if (since <= 2)
                for (Diode diode : diodes)
                    if (diode.direction == conducting)
                        next += diode.last;
            if (next > 2 * DROP)
                return;
        }
        int now = conducting == 0 && guess(1) > 2 * DROP ? 1 : conducting != -1 && guess(-1) > 2 * DROP ? -1 : conducting == -1 && guess(1) > 2 * DROP ? 1 : 0;
        if (now != conducting)
            since = 0;
        conducting = now;
    }
}