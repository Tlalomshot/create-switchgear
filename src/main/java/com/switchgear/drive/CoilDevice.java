package com.switchgear.drive;

import com.switchgear.device.RmsMeter;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Coil of a clutch or a valve: something with two terminals that works from 18 V on. */
public class CoilDevice extends SimpleElectricalDevice {
    private static final double ON_VOLTAGE = 18;

    private final RmsMeter meter = new RmsMeter();
    public boolean powered;

    public CoilDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type) {
        super(level, pos, deviceSD, type);
    }

    /** Told about the coil in every tick. */
    public interface Owner {
        void follow(boolean powered, double volts);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridges.bridge(new InWorldNode(0, pos), new InWorldNode(1, pos), ElectricalProperties.resistor(5_000));
    }

    @Override
    public void postTick(SimulationResults results) {
        meter.add(results.getVoltageAt(new InWorldNode(0, pos), new InWorldNode(1, pos)));
        powered = meter.get() >= ON_VOLTAGE;
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof Owner owner)
            owner.follow(powered, meter.get());
    }

    @Override
    public void read(CompoundTag tag) {
        powered = tag.getBoolean("Powered");
        meter.read(tag.getCompound("Meter"));
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putBoolean("Powered", powered);
        tag.put("Meter", meter.write());
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}