package com.switchgear.heater;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Electrical side of a heater. The three phases are in star inside. */
public class HeaterDevice extends SimpleElectricalDevice {
    public final HeaterKind kind;
    /** 1 at the rated power, after some time */
    public double heat;
    /** [W] */
    public double watts;
    /** [V] of every coil */
    public final double[] volts = new double[3];
    private final RMSHolder[] coils = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private HeaterBlockEntity be;

    public HeaterDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type, HeaterKind kind) {
        super(level, pos, deviceSD, type);
        this.kind = kind;
    }

    private InWorldNode node(int id) {
        return new InWorldNode(id, pos);
    }

    /** The other end of all coils */
    private InWorldNode end() {
        return node(kind.threePhase() ? 1_000 : 1);
    }

    private int coilCount() {
        return kind.threePhase() ? 3 : 1;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        if (kind.threePhase())
            bridges.addInternalNode(end());
        for (int i = 0; i < coilCount(); i++)
            bridges.bridge(node(i), end(), ElectricalProperties.resistor(kind.resistance()));
    }

    @Override
    public void postTick(SimulationResults results) {
        double[] zero = results.getVoltages(end());
        watts = 0;
        for (int i = 0; i < coilCount(); i++) {
            double[] phase = results.getVoltages(node(i));
            int count = Math.min(zero.length, phase.length);
            double square = 0;
            for (int s = 0; s < count; s++)
                square += (phase[s] - zero[s]) * (phase[s] - zero[s]) / count;
            coils[i].add(Math.sqrt(square));
            volts[i] = coils[i].get();
            watts += volts[i] * volts[i] / kind.resistance();
        }
        heat += (Math.min(1.2, watts / kind.watts) - heat) / kind.timeConstant;
        if ((be == null || be.isRemoved()) && level.isLoaded(pos))
            be = level.getBlockEntity(pos) instanceof HeaterBlockEntity found ? found : null;
        if (be != null)
            be.follow(this);
    }

    /** Whether one of three phases is missing. */
    boolean phaseMissing() {
        if (!kind.threePhase() || watts < 100)
            return false;
        double lowest = Math.min(volts[0], Math.min(volts[1], volts[2])), highest = Math.max(volts[0], Math.max(volts[1], volts[2]));
        return lowest < highest * 0.5;
    }

    @Override
    public void read(CompoundTag tag) {
        heat = tag.getDouble("Heat");
        for (int i = 0; i < 3; i++)
            coils[i].read(tag, "Coil" + i);
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putDouble("Heat", heat);
        for (int i = 0; i < 3; i++)
            coils[i].write(tag, "Coil" + i);
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
