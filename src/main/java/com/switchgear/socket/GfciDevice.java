package com.switchgear.socket;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** American outlet that compares live and neutral. It protects its own plug and what is wired to its load terminals. */
public class GfciDevice extends SocketDevice {
    /** Behind the contacts. */
    public static final int LOAD_L = 7;
    public static final int LOAD_N = 8;
    private static final int L = 0;
    private static final int N = 3;
    /** [A] */
    public static final double TRIP_CURRENT = 0.005;
    private static final double RESISTANCE = 0.005;
    /** [Ohm] of the TEST button. 10 mA at 120 V */
    private static final double TEST_RESISTANCE = 12_000;
    private static final int TRIP_TICKS = 2;
    private static final int TEST_TICKS = 5;

    public boolean closed = true;
    private boolean joined;
    private int leakTicks;
    private int testTicks;

    public GfciDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type) {
        super(level, pos, deviceSD, type, SocketKind.GFCI);
    }

    void press(boolean test) {
        if (test) {
            testTicks = TEST_TICKS;
        } else if (!closed) {
            closed = true;
            leakTicks = 0;
        }
        CEESoundEvents.playOnServer(level, pos, CEESoundEvents.CONTACT_CLOSE.get(), 0.5f, test ? 1.6f : 1.2f);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        super.preTick(bridges);
        joined = closed;
        if (joined) {
            bridges.bridge(node(L), node(LOAD_L), ElectricalProperties.resistor(RESISTANCE));
            bridges.bridge(node(N), node(LOAD_N), ElectricalProperties.resistor(RESISTANCE));
        }
        // Past the neutral contact, as if it went to earth.
        if (testTicks > 0) {
            testTicks--;
            bridges.bridge(node(LOAD_L), node(N), ElectricalProperties.resistor(TEST_RESISTANCE));
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        super.postTick(results);
        double leak = joined ? residual(results) : 0;
        leakTicks = leak >= TRIP_CURRENT ? leakTicks + 1 : Math.max(0, leakTicks - 1);
        if (closed && leakTicks >= TRIP_TICKS) {
            closed = false;
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.MCB_TRIP.get(), 0.8f, 1.3f);
        }
        if (!level.isLoaded(pos))
            return;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof GfciBlock && state.getValue(GfciBlock.TRIPPED) == closed)
            level.setBlock(pos, state.setValue(GfciBlock.TRIPPED, !closed), Block.UPDATE_ALL);
    }

    /** Signed samples: RMS values could not be added up. */
    private double residual(SimulationResults results) {
        double[] l = results.getVoltages(node(L)), loadL = results.getVoltages(node(LOAD_L));
        double[] n = results.getVoltages(node(N)), loadN = results.getVoltages(node(LOAD_N));
        if (l.length == 0 || l.length != loadL.length || l.length != n.length || l.length != loadN.length)
            return 0;
        double sum = 0;
        for (int i = 0; i < l.length; i++) {
            double current = (l[i] - loadL[i] + n[i] - loadN[i]) / RESISTANCE;
            sum += current * current / l.length;
        }
        return Math.sqrt(sum);
    }

    @Override
    public void read(CompoundTag tag) {
        super.read(tag);
        closed = !tag.getBoolean("Tripped");
    }

    @Override
    public void write(CompoundTag tag) {
        super.write(tag);
        tag.putBoolean("Tripped", !closed);
    }
}
