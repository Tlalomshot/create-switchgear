package com.switchgear.motor;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.nbt.CompoundTag;

/**
 * A rotor that is a magnet as long as it gets DC. It starts with a cage, almost gets to the speed of the field, and is
 * then pulled into step. From there it turns exactly as fast, and with more excitation it gives reactive power.
 */
class SynchronousRotor extends SpecialRotor {
    /** [V] of the excitation that it is made for */
    static final double RATED_VOLTS = 24;
    /** [V] that the field winding can stand, a bit more than the biggest power supply */
    static final double MAX_VOLTS = 60;
    /** [Ohm] */
    private static final double FIELD = 6;
    /** Compared with {@link #base} */
    private static final double REACTANCE = 0.8;
    /** The iron saturates. */
    private static final double SATURATION = 0.6;
    /** Of the cage, compared with the rated torque. It cannot start a loaded machine. */
    private static final double CAGE = 0.5;
    /** Already excited, the rotor is pulled back as often as forward, and it brakes most while it is slow. */
    private static final double EXCITED_START = 0.1;
    /** Speed that it cannot get above then, and the one from which it does, compared with the field */
    private static final double STUCK = 0.2;
    private static final double FREE = 0.4;
    /** Between there and the pull into step it only speeds up slower. */
    private static final double EXCITED_RUN = 0.6;
    /** Speed that the cage gets to, and the one from which it can be pulled into step, compared with the field */
    private static final double CAGE_SPEED = 0.95;
    private static final double PULL_IN = 0.92;
    private static final double MIN_EXCITATION = 0.3;
    /** [RPM] The supply may change this much in a tick. */
    private static final double SLACK = 15;

    /** [V] */
    double excitation;
    boolean locked;
    /** Whether it cannot start because it is excited too early. */
    boolean tooEarly;

    SynchronousRotor(MotorKind kind) {
        super(kind);
    }

    @Override
    void bridge(BridgeCollector bridges, InWorldNode[] terminals, InWorldNode star) {
        bridges.bridge(terminals[0], terminals[1], ElectricalProperties.resistor(FIELD));
    }

    @Override
    void measure(SimulationResults results, InWorldNode[] terminals, InWorldNode star) {
        double[] plus = results.getVoltages(terminals[0]), minus = results.getVoltages(terminals[1]);
        int count = Math.min(plus.length, minus.length);
        // The average, so that AC does nothing.
        double sum = 0;
        for (int s = 0; s < count; s++)
            sum += (plus[s] - minus[s]) / count;
        excitation += (Math.abs(sum) - excitation) * 0.2;
    }

    /** Voltage of the magnet, compared with the rated one */
    private double magnet() {
        double share = excitation / RATED_VOLTS;
        return share <= 1 ? share : 1 + (share - 1) * SATURATION;
    }

    @Override
    double turn(double rpm, double wanted, double supply, double load, boolean stalled) {
        double used = load * strength, magnet = magnet();
        double part = wanted == 0 ? 0 : rpm / wanted;
        double hold = supply * magnet / REACTANCE;
        tooEarly = false;
        if (locked && (stalled || wanted == 0 || supply < 0.5 || magnet < MIN_EXCITATION * 0.7 || used > hold || Math.abs(wanted - rpm) > SLACK))
            locked = false;
        if (!locked && !stalled && wanted != 0 && supply >= 0.5 && magnet >= MIN_EXCITATION && part >= PULL_IN && part < 1.05 && used < hold * 0.8)
            locked = true;

        if (locked) {
            // The cage still helps while the DC is only coming.
            strength = Math.min(1, Math.max(hold, CAGE * supply * supply));
            double angle = Math.asin(Math.min(1, used / Math.max(0.01, hold)));
            // Per volt of the supply, which is 1 or close to it here.
            active = (used + 0.04) / supply / supply;
            reactive = (supply - magnet * Math.cos(angle)) / REACTANCE / supply;
            return wanted;
        }
        double cage = CAGE * supply * supply;
        double slower = 1;
        if (magnet >= MIN_EXCITATION && part < PULL_IN && wanted != 0) {
            tooEarly = supply > 0.3 && part < FREE;
            if (tooEarly)
                cage *= EXCITED_START;
            else
                slower = EXCITED_RUN;
        }
        strength = wanted == 0 ? 0 : Math.min(1, cage);
        if (stalled)
            rpm = 0;
        else if (wanted == 0 || supply < 0.05)
            rpm = coast(rpm);
        else {
            double direction = Math.signum(wanted), goal = Math.abs(wanted) * CAGE_SPEED, now = rpm * direction;
            double change = kind.acceleration() * slower * (cage - (now > 0 ? Math.min(used, cage) : 0));
            now = now > goal ? Math.max(goal, now - COASTING) : Math.min(goal, now + change);
            // It does not fall there at once, the shaft has to slow down first.
            if (tooEarly && now > goal * STUCK)
                now = Math.max(goal * STUCK, rpm * direction - COASTING);
            rpm = now * direction;
        }
        double slip = wanted == 0 ? 0 : Math.min(1, Math.abs(wanted - rpm) / Math.abs(wanted));
        active = 0.1 + used + 2.5 * slip;
        reactive = wanted == 0 ? 0 : 0.4 + 4 * slip;
        return rpm;
    }

    @Override
    void write(CompoundTag tag) {
        tag.putBoolean("RotorLocked", locked);
        tag.putDouble("RotorExcitation", excitation);
        tag.putDouble("RotorStrength", strength);
    }

    @Override
    void read(CompoundTag tag) {
        locked = tag.getBoolean("RotorLocked");
        excitation = tag.getDouble("RotorExcitation");
        strength = tag.getDouble("RotorStrength");
    }
}
