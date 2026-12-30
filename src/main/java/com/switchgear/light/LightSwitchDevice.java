package com.switchgear.light;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.device.ElectricalDevice;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.switchgear.thermal.ThermalModel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Follows the state of its block, and remembers it for as long as the chunk is not loaded. */
public class LightSwitchDevice extends SimpleElectricalDevice {
    /** [Ohm] */
    private static final double CLOSED = 0.001;
    private static final double MAX_OHMS = 1e7;
    private static final double MELTING_HEAT = 1.3 * 1.3;

    public final SwitchKind kind;
    private boolean on;
    private boolean second;
    private int level10 = LightSwitchBlock.MAX;
    /** From the terminal above to each of those below, in this tick. 0 while it is open. */
    private final double[] ohms = new double[3];
    /** What the dimmer puts in front of its lamps */
    private double dimmed = 1000;
    private final RMSHolder output = new RMSHolder(10);
    private final RMSHolder current = new RMSHolder(10);
    private final ThermalModel contacts = new ThermalModel();

    public LightSwitchDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type, SwitchKind kind) {
        super(level, pos, deviceSD, type);
        this.kind = kind;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        if (level.isLoaded(pos) && level.getBlockState(pos) instanceof BlockState state && state.getBlock() instanceof LightSwitchBlock) {
            on = state.getValue(LightSwitchBlock.ON);
            second = state.getValue(LightSwitchBlock.SECOND);
            level10 = state.getValue(LightSwitchBlock.LEVEL);
        }
        ohms[1] = !on ? 0 : kind == SwitchKind.DIMMER && level10 < LightSwitchBlock.MAX ? dimmed : CLOSED;
        ohms[2] = kind == SwitchKind.SINGLE && !on || kind == SwitchKind.DOUBLE && second ? CLOSED : 0;
        for (int i = 1; i < ohms.length; i++)
            if (ohms[i] > 0)
                bridges.builder(pos).resistor(0, i, ohms[i]);
    }

    @Override
    public void postTick(SimulationResults results) {
        double strongest = 0;
        for (int i = 1; i < ohms.length; i++)
            if (ohms[i] > 0)
                strongest = Math.max(strongest, Math.abs(results.getVoltageAt(pos, 0, i)) / ohms[i]);
        if (kind == SwitchKind.DIMMER) {
            output.add(results.getVoltageAt(pos, 1, 2));
            current.add(strongest);
            // It lets a part of the voltage through, whatever is connected.
            if (on && current.get() > 1e-4) {
                double share = level10 / (double) LightSwitchBlock.MAX;
                dimmed = Math.clamp(output.get() / current.get() * (1 / share - 1), CLOSED, MAX_OHMS);
            }
        }
        contacts.tick(strongest, kind.amps);
        if (contacts.heat() > MELTING_HEAT * 0.6)
            ElectricalDevice.showOverheatingParticles(level, pos);
        if (contacts.heat() > MELTING_HEAT && CEEConfigs.server().componentDamage.get() && level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof LightSwitchBlock) {
            contacts.coolDown();
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.SHORT_ARC.get(), 0.8f, 1);
            level.setBlock(pos, level.getBlockState(pos).setValue(LightSwitchBlock.ON, false).setValue(LightSwitchBlock.SECOND, false), Block.UPDATE_ALL);
        }
    }

    @Override
    public void read(CompoundTag tag) {
        on = tag.getBoolean("On");
        second = tag.getBoolean("Second");
        level10 = tag.contains("Level") ? Math.clamp(tag.getInt("Level"), 1, LightSwitchBlock.MAX) : LightSwitchBlock.MAX;
        if (tag.contains("Dimmed"))
            dimmed = Math.clamp(tag.getDouble("Dimmed"), CLOSED, MAX_OHMS);
        contacts.read(tag, "Heat");
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putBoolean("On", on);
        tag.putBoolean("Second", second);
        tag.putInt("Level", level10);
        tag.putDouble("Dimmed", dimmed);
        contacts.write(tag, "Heat");
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
