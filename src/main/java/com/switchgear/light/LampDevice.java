package com.switchgear.light;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Shines as bright as its voltage allows. It takes the average, so that it does not flicker with AC. */
public class LampDevice extends SimpleElectricalDevice {
    public static final double VOLTS = 230;
    /** Below this there is no light at all */
    private static final double DARK = 12;

    public final LampKind kind;
    private final RMSHolder volts = new RMSHolder(10);

    public LampDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type, LampKind kind) {
        super(level, pos, deviceSD, type);
        this.kind = kind;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridges.builder(pos).resistor(0, 1, VOLTS * VOLTS / kind.watts);
    }

    @Override
    public void postTick(SimulationResults results) {
        volts.add(results.getVoltageAt(pos, 0, 1));
        if (!level.isLoaded(pos))
            return;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LampBlock lamp))
            return;
        int before = state.getValue(LampBlock.LIGHT), now = light(volts.get(), before);
        if (now != before)
            lamp.shine(level, pos, state, now);
    }

    /** @param before a small ripple of the voltage does not change it */
    static int light(double volts, int before) {
        if (volts < DARK)
            return 0;
        double exact = Math.min(15, 15 * volts / VOLTS);
        return before > 0 && Math.abs(exact - before) < 0.7 && !(exact >= 14.7) ? before : (int) Math.max(1, Math.round(exact));
    }

    @Override
    public void read(CompoundTag tag) {
        volts.read(tag, "Volts");
    }

    @Override
    public void write(CompoundTag tag) {
        volts.write(tag, "Volts");
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
