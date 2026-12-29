package com.switchgear.motor;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.switchgear.device.PhaseSource;
import com.switchgear.device.RotatingField;
import net.minecraft.nbt.CompoundTag;

/**
 * A wound rotor whose ends are at three rings. What is connected there is measured, and decides about torque and
 * current: with resistors it pulls hard at a small current, with joined rings it runs at full speed.
 */
class SlipRingRotor extends SpecialRotor {
    /** Of the winding itself, compared with {@link #base}. */
    private static final double OWN = 0.03;
    /** Stray field at standstill. It limits the current when the rings are joined. */
    private static final double STRAY = 0.2;
    private static final double MAGNETIZING = 0.35;
    private static final double LOSSES = 0.03;
    /** Always a little voltage at the rings, so that what is connected can be measured. */
    private static final double PROBE = 0.02;
    /** Above it the rings count as open. */
    static final double OPEN = 50;
    private static final int STEPS = 20;

    private final PhaseSource[] sources = new PhaseSource[3];
    private double angle;
    /** [RPM] of the field in the rotor */
    private double slipRpm;
    /** At the rings, compared with the voltage at standstill */
    private double volts;
    /** What is connected to every ring, compared with {@link #base}. */
    double external = 1000;
    double slip = 1;

    SlipRingRotor(MotorKind kind) {
        super(kind);
    }

    private double inner() {
        return OWN * base();
    }

    @Override
    void bridge(BridgeCollector bridges, InWorldNode[] terminals, InWorldNode star) {
        bridges.addInternalNode(star);
        bridges.defaultZeroPotential(star, 100);
        double step = RotatingField.degreesPerTick(slipRpm, bridges.microTicks());
        for (int i = 0; i < 3; i++) {
            sources[i] = new PhaseSource(230 * Math.sqrt(2) * volts, angle - i * 120, step, inner());
            bridges.bridge(terminals[i], star, sources[i]);
        }
        angle = (angle + step) % 360;
    }

    @Override
    void measure(SimulationResults results, InWorldNode[] terminals, InWorldNode star) {
        if (sources[0] == null || volts <= 0)
            return;
        double[] zero = results.getVoltages(star);
        double u2 = 0, i2 = 0;
        for (int i = 0; i < 3; i++) {
            double[] ring = results.getVoltages(terminals[i]);
            int count = Math.min(zero.length, ring.length);
            for (int s = 0; s < count; s++) {
                double u = ring[s] - zero[s], amps = (sources[i].volts(s, count) - u) / inner();
                u2 += u * u;
                i2 += amps * amps;
            }
        }
        external = i2 < 1e-9 ? 1000 : Math.min(1000, Math.sqrt(u2 / i2) / base());
    }

    /** Compared with the rated torque, at the rated voltage. */
    private double torque(double slip, double resistance) {
        return resistance * slip / (resistance * resistance + slip * slip * STRAY * STRAY);
    }

    @Override
    double turn(double rpm, double wanted, double supply, double load, boolean stalled) {
        double resistance = OWN + external;
        double square = supply * supply;
        double peak = resistance < STRAY ? 1 / (2 * STRAY) : torque(1, resistance);
        double used = load * strength;
        strength = wanted == 0 ? 0 : Math.min(1, peak * square);
        if (stalled)
            rpm = 0;
        else if (wanted == 0 || supply < 0.05 || external >= OPEN)
            rpm = coast(rpm);
        else {
            // The torque changes steeply close to full speed.
            double direction = Math.signum(wanted);
            for (int i = 0; i < STEPS; i++) {
                double pull = torque((wanted - rpm) / wanted, resistance) * square;
                double brake = rpm * direction > 0 ? used : 0;
                rpm += direction * kind.acceleration() / STEPS * Math.max(-3, Math.min(3, pull - brake));
                if (rpm * direction < 0)
                    rpm = 0;
            }
        }
        slip = wanted == 0 ? 1 : (wanted - rpm) / wanted;
        slipRpm = wanted - rpm;
        double part = Math.abs(slip), impedance = Math.hypot(resistance, part * STRAY);
        volts = supply < 0.05 ? 0 : Math.max(PROBE, supply * part * resistance / impedance);
        active = LOSSES + part * resistance / (impedance * impedance);
        reactive = wanted == 0 ? 0 : MAGNETIZING + part * part * STRAY / (impedance * impedance);
        return rpm;
    }

    @Override
    void write(CompoundTag tag) {
        tag.putDouble("RotorExternal", external);
        tag.putDouble("RotorVolts", volts);
        tag.putDouble("RotorStrength", strength);
    }

    @Override
    void read(CompoundTag tag) {
        external = tag.contains("RotorExternal") ? tag.getDouble("RotorExternal") : 1000;
        volts = tag.getDouble("RotorVolts");
        strength = tag.getDouble("RotorStrength");
    }
}
