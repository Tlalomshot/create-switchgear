package com.switchgear.motor;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.nbt.CompoundTag;

/** A rotor with terminals of its own. Its stator is always in star. Everything is compared with the rated values of the motor. */
abstract class SpecialRotor {
    /** RPM per tick that a motor loses without power */
    static final double COASTING = 5;

    final MotorKind kind;
    /** What the stator draws, as conductances: the part that does work, and the one of the field, which is negative for a capacitor. */
    double active = 0.05;
    double reactive;
    /** Share of the rated torque that the shaft can give now. */
    double strength;

    SpecialRotor(MotorKind kind) {
        this.kind = kind;
    }

    /** [Ohm] of the stator at the rated current */
    double base() {
        return 230 / kind.amps;
    }

    abstract void bridge(BridgeCollector bridges, InWorldNode[] terminals, InWorldNode star);

    abstract void measure(SimulationResults results, InWorldNode[] terminals, InWorldNode star);

    /**
     * @param wanted  [RPM] of the field, 0 if it does not rotate
     * @param volts   of the stator, 1 for the rated ones
     * @param load    share of {@link #strength} that is used
     * @return the new speed
     */
    abstract double turn(double rpm, double wanted, double volts, double load, boolean stalled);

    abstract void write(CompoundTag tag);

    abstract void read(CompoundTag tag);

    static double coast(double rpm) {
        return Math.abs(rpm) <= COASTING ? 0 : rpm - Math.signum(rpm) * COASTING;
    }
}
