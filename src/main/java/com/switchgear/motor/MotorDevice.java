package com.switchgear.motor;

import com.switchgear.device.RmsMeter;
import com.switchgear.device.ReactiveLoad;
import com.switchgear.device.RotatingField;
import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.ElectricalDevice;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Electrical side of a motor. A standing motor draws about six times its rated current, which falls while it
 * speeds up. The three phase motor follows the rotating field: its frequency sets the speed, the order of
 * the phases the direction.
 */
public class MotorDevice extends SimpleElectricalDevice {
    private static final double STARTING_CURRENT = 5.5;
    private static final double NO_LOAD = 0.25;
    /** [RPM] A motor that starts at a low frequency lags less than this behind it, and draws little current. */
    private static final double FULL_SLIP = 64;
    /** Reached in about five seconds with a locked rotor, or slowly above 1.7 times the rated current. */
    private static final double BURNING_HEAT = 3;
    /** [Ohm] A burnt winding touches the housing. Enough current for an RCD, too little for a fuse. */
    private static final double EARTH_FAULT = 100;
    /** Magnetizing current, in parts of the rated current. */
    private static final double MAGNETIZING = 0.45;
    private static final double SQRT3 = Math.sqrt(3);

    /** [V] between two lines that a motor in star can stand. In delta there is no such limit. */
    public static final double STAR_LIMIT = 420;
    /** Just above the limit it burns after more than two minutes, at 450 V after one, at 690 V after 13 seconds. */
    private static final double OVERVOLTAGE = 1.1 * BURNING_HEAT;
    private static final double OVERVOLTAGE_GAIN = 20;

    public final MotorKind kind;
    private final RotatingField field = new RotatingField();
    private final RmsMeter meter = new RmsMeter();
    private final ThermalModel winding = new ThermalModel(1200, 12);
    private MotorBlockEntity be;
    private double resistance;
    public double rpm;
    public boolean reversed;
    public boolean burnt;
    /** [A] per phase */
    public double current;
    /** Of a winding. */
    public double volts;
    /** The field of the windings. */
    private final ReactiveLoad magnetizing = new ReactiveLoad(2, 0.9);
    private double siemens;
    /** [V] between U and the two terminals that it can be joined with in delta. Averages, because a single sample may be zero at any time. */
    private final RMSHolder[] deltaVolts = {new RMSHolder(10), new RMSHolder(10)};
    /** Whether the second ends of the windings are wired. Otherwise they are joined inside of the box. */
    public boolean sixWires;
    /** Whether it is in star and gets more than it can stand. */
    public boolean overvoltage;
    /** [V] that open the brake. The converter gives a bit more at its lowest speed. */
    private static final double BRAKE_VOLTS = 10;
    /** Whether the brake holds the shaft. */
    public boolean braked;

    public MotorDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type, MotorKind kind) {
        super(level, pos, deviceSD, type);
        this.kind = kind;
        this.resistance = ratedVolts() / (ratedAmps() * (1 + STARTING_CURRENT));
    }

    private InWorldNode node(int id) {
        return new InWorldNode(id, pos);
    }

    private InWorldNode star() {
        return node(1_000);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        if (burnt) {
            bridges.bridge(node(0), node(kind.earthNode()), ElectricalProperties.resistor(EARTH_FAULT));
            return;
        }
        if (!kind.threePhase()) {
            bridges.bridge(node(0), node(1), ElectricalProperties.resistor(resistance));
            return;
        }
        boolean wired = false;
        for (int i = 4; i < 7; i++)
            wired |= bridges.getSD().hasNode(node(i)) && !bridges.getSD().getConnections(node(i)).isEmpty();
        if (wired != sixWires) {
            sixWires = wired;
            resistance = ratedVolts() / (ratedAmps() * (1 + STARTING_CURRENT));
            siemens = 0;
        }
        InWorldNode[] from = {node(0), node(1), node(2)};
        InWorldNode[] to = sixWires ? new InWorldNode[]{node(4), node(5), node(6)} : new InWorldNode[]{star(), star(), star()};
        if (!sixWires)
            bridges.addInternalNode(star());
        magnetizing.bridge(bridges, from, to, siemens, resistance);
    }

    /** Of a winding at full speed. The six terminals are made for delta at 400 V, and so are those of the motors for 690 V, always. */
    private double ratedVolts() {
        return sixWires || kind.isHighVoltage() ? 400 : 230;
    }

    private double ratedAmps() {
        return sixWires || kind.isHighVoltage() ? kind.amps / SQRT3 : kind.amps;
    }

    @Override
    public void postTick(SimulationResults results) {
        if (be == null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof MotorBlockEntity loaded)
            be = loaded;
        if (be != null && be.isRemoved())
            be = null;

        double load = be == null ? 0 : be.load();
        boolean stalled = be != null && be.isOverStressed();
        // Speed the motor would like to have, and the voltage it needs for its full torque there.
        double wanted;
        double needed;
        boolean onePhaseMissing = false;
        if (burnt) {
            volts = 0;
            braked = kind.hasBrake();
            wanted = 0;
            needed = 230;
        } else if (!kind.threePhase()) {
            meter.add(results.getVoltageAt(node(0), node(1)));
            volts = meter.get();
            wanted = volts < 60 ? 0 : kind.ratedRpm() * Math.min(1.15, volts / 230) * (reversed ? -1 : 1);
            needed = Math.max(volts, 60);
        } else {
            double[][] v = {phase(results, 0), phase(results, 1), phase(results, 2)};
            field.add(v[0], v[1], v[2]);
            magnetizing.follow(v[0], v[1], v[2], field);
            volts = field.volts();
            braked = kind.hasBrake() && now(v) < BRAKE_VOLTS;
            wanted = Mth.clamp(field.rpm(), -256, 256);
            needed = ratedVolts() * Math.max(15 / 230d, Math.abs(wanted) / 256);
            if (volts > 20 && !field.rotates()) {
                // It cannot start, but it keeps running with one phase missing.
                onePhaseMissing = true;
                wanted = Math.abs(rpm) > 60 ? rpm : 0;
                needed = ratedVolts();
            }
        }

        double torque = volts < 5 ? 0 : Math.min(1, volts * volts / (needed * needed));
        if (stalled)
            rpm = 0;
        else if (braked)
            rpm = Mth.approach((float) rpm, 0, 60);
        else if (wanted == 0)
            rpm = Mth.approach((float) rpm, 0, 5);
        else
            rpm += Mth.clamp(wanted - rpm, -kind.acceleration() * torque, kind.acceleration() * torque);

        double slip = wanted == 0 ? (volts > 20 ? 1 : 0) : Mth.clamp(Math.abs(wanted - rpm) / Math.max(FULL_SLIP, Math.abs(wanted)), 0, 1);
        double draw = Math.max(NO_LOAD, load) * (onePhaseMissing ? 2 : 1) + STARTING_CURRENT * slip;
        double winding = burnt ? 0 : Math.hypot(volts / resistance + magnetizing.losses() * siemens * volts, siemens * volts);
        // In delta, two windings feed on every line, whether U is joined with W2 or with V2.
        boolean delta = false;
        for (int i = 0; i < 2 && sixWires; i++) {
            deltaVolts[i].add(rms(results, node(0), node(6 - i)));
            delta |= volts > 50 && deltaVolts[i].get() < volts * 0.1;
        }
        current = delta ? winding * SQRT3 : winding;
        double nextVolts = Math.max(volts, needed);
        boolean magnetized = kind.threePhase() && !burnt && field.rotates();
        double reactive = magnetized ? Math.min(0.9 * draw, MAGNETIZING + 1.5 * slip) : 0;
        double active = Math.max(0.02, Math.sqrt(draw * draw - reactive * reactive) - magnetizing.losses() * reactive);
        siemens = ratedAmps() * reactive / nextVolts;
        resistance = nextVolts / (ratedAmps() * active);

        // The windings of the big ones take 400 V, which is star at 690 V. In delta they would get all of it.
        double over = !kind.threePhase() || burnt ? 0 : kind.isHighVoltage() ? volts / STAR_LIMIT : delta ? 0 : volts * SQRT3 / STAR_LIMIT;
        overvoltage = over > 1;
        double heating = overvoltage ? ratedAmps() * Math.sqrt(OVERVOLTAGE + OVERVOLTAGE_GAIN * (over - 1)) : 0;
        this.winding.tick(Math.max(winding, heating), ratedAmps());
        if (!burnt && this.winding.heat() > BURNING_HEAT * 0.6)
            ElectricalDevice.showOverheatingParticles(level, pos);
        if (!burnt && this.winding.heat() > BURNING_HEAT && CEEConfigs.server().componentDamage.get()) {
            burnt = true;
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.SHORT_ARC.get(), 1, 0.6f);
        }

        if (be != null)
            be.update(this, torque);
    }

    private static double rms(SimulationResults results, InWorldNode a, InWorldNode b) {
        double[] from = results.getVoltages(a), to = results.getVoltages(b);
        int count = Math.min(from.length, to.length);
        double square = 0;
        for (int i = 0; i < count; i++)
            square += (from[i] - to[i]) * (from[i] - to[i]) / count;
        return Math.sqrt(square);
    }

    /** RMS voltage of this tick alone. The brake must not wait for the average. */
    private static double now(double[][] v) {
        double square = 0;
        for (double[] phase : v)
            for (double sample : phase)
                square += sample * sample / phase.length / 3;
        return Math.sqrt(square);
    }

    private double[] phase(SimulationResults results, int id) {
        double[] v = results.getVoltages(node(id)).clone();
        double[] s = results.getVoltages(sixWires ? node(4 + id) : star());
        for (int i = 0; i < Math.min(v.length, s.length); i++)
            v[i] -= s[i];
        return v;
    }

    public void repair() {
        burnt = false;
        winding.coolDown();
    }

    public double heat() {
        return winding.heat() / BURNING_HEAT;
    }

    @Override
    public void read(CompoundTag tag) {
        rpm = tag.getDouble("Rpm");
        reversed = tag.getBoolean("Reversed");
        sixWires = tag.getBoolean("SixWires");
        burnt = tag.getBoolean("Burnt");
        winding.read(tag, "Heat");
        meter.read(tag.getCompound("Meter"));
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putDouble("Rpm", rpm);
        tag.putBoolean("Reversed", reversed);
        tag.putBoolean("SixWires", sixWires);
        tag.putBoolean("Burnt", burnt);
        winding.write(tag, "Heat");
        tag.put("Meter", meter.write());
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}