package com.switchgear.source;

import com.switchgear.device.PhaseSource;
import com.switchgear.device.RotatingField;
import com.george_vi.electroenergetics.config.CEEConfigs;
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

/** An endless three phase supply with an earthed neutral. The nodes are L1, L2, L3, N, PE. */
public class ThreePhaseSourceDevice extends SimpleElectricalDevice {
    public static final int N = 3;
    public static final int PE = 4;
    public static final double DEFAULT_VOLTAGE = 400;
    public static final int DEFAULT_HERTZ = 50;
    private static final double RESISTANCE = 0.005;
    /** The alternators of Electro Energetics make 40 Hz at 256 RPM. */
    private static final double HERTZ_PER_RPM = 0.15625;

    /** Between two phases. */
    public double voltage = DEFAULT_VOLTAGE;
    public int hertz = DEFAULT_HERTZ;
    /** Whether L2 and L3 are swapped. */
    public boolean reversed;
    private double angle;
    private final PhaseSource[] sources = new PhaseSource[3];
    private final RMSHolder[] currents = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private ThreePhaseSourceBlockEntity be;

    public ThreePhaseSourceDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type) {
        super(level, pos, deviceSD, type);
    }

    private InWorldNode node(int id) {
        return new InWorldNode(id, pos);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        int samples = CEEConfigs.server().simulationConfig.microTicks.get();
        double step = RotatingField.degreesPerTick(hertz / HERTZ_PER_RPM, samples);
        double amplitude = voltage / Math.sqrt(3) * Math.sqrt(2);
        for (int i = 0; i < 3; i++) {
            sources[i] = new PhaseSource(amplitude, angle - i * (reversed ? -120 : 120), step, RESISTANCE);
            bridges.bridge(node(i), node(N), sources[i]);
        }
        angle = (angle + step) % 360;
        bridges.bridge(node(N), node(PE), ElectricalProperties.resistor(0.001));
        bridges.defaultZeroPotential(node(N), 200);
        bridges.ground(node(N), 1);
    }

    @Override
    public void postTick(SimulationResults results) {
        double[] shown = new double[3];
        double[] neutral = results.getVoltages(node(N));
        for (int i = 0; i < 3; i++) {
            double[] phase = results.getVoltages(node(i));
            int count = Math.min(phase.length, neutral.length);
            double square = 0;
            for (int s = 0; s < count && sources[i] != null; s++) {
                double current = (sources[i].volts(s, count) - phase[s] + neutral[s]) / RESISTANCE;
                square += current * current;
            }
            currents[i].add(count == 0 ? 0 : Math.sqrt(square / count));
            shown[i] = currents[i].get();
        }
        if (!level.isLoaded(pos))
            return;
        if (be == null || be.isRemoved())
            be = level.getBlockEntity(pos) instanceof ThreePhaseSourceBlockEntity found ? found : null;
        if (be != null)
            be.follow(shown, reversed);
    }

    @Override
    public void read(CompoundTag tag) {
        voltage = tag.contains("Voltage") ? tag.getDouble("Voltage") : DEFAULT_VOLTAGE;
        hertz = tag.contains("Hertz") ? tag.getInt("Hertz") : DEFAULT_HERTZ;
        reversed = tag.getBoolean("Reversed");
        angle = tag.getDouble("Angle");
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putDouble("Voltage", voltage);
        tag.putInt("Hertz", hertz);
        tag.putBoolean("Reversed", reversed);
        tag.putDouble("Angle", angle);
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}