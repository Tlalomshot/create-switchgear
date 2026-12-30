package com.switchgear.motor;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.device.RmsMeter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** Blows at a motor, however fast that turns. */
public class CoolingFan {
    public static final double VOLTS = 230;
    private static final double WATTS = 60;
    /** At full speed the heat leaves the motor this much faster. */
    private static final double COOLING = 0.8;
    /** Compared with its voltage. Above it, its own protection stops it. With a single sample of AC, 230 V may look like their peak of 325 V. */
    private static final double MOST = 1.5, LEAST = 0.5;

    private final RmsMeter meter = new RmsMeter();
    /** 0 to 1 */
    public double speed;

    void bridge(BridgeCollector bridges, InWorldNode a, InWorldNode b) {
        bridges.bridge(a, b, ElectricalProperties.resistor(VOLTS * VOLTS / WATTS));
    }

    /** @param results null while it is not there */
    void tick(SimulationResults results, InWorldNode a, InWorldNode b) {
        meter.add(results == null ? 0 : results.getVoltageAt(a, b));
        double share = meter.get() / VOLTS;
        speed = Mth.approach((float) speed, share < LEAST || share > MOST ? 0 : (float) Math.min(1, share), 0.04f);
    }

    /** Compared with a motor that only has its own fan */
    double cooling() {
        return 1 + COOLING * speed;
    }

    void write(CompoundTag tag) {
        tag.putDouble("CoolingSpeed", speed);
        tag.put("CoolingVolts", meter.write());
    }

    void read(CompoundTag tag) {
        speed = tag.getDouble("CoolingSpeed");
        meter.read(tag.getCompound("CoolingVolts"));
    }
}