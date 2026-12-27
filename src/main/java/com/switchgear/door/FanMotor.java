package com.switchgear.door;

import com.switchgear.device.RmsMeter;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** DC fans only turn with the right polarity, AC fans on any supply. */
public class FanMotor {
    private static final double MAX_VOLTAGE = 1.4;
    private static final int BURNING_TICKS = 40;

    public final FanKind kind;
    private final RmsMeter meter = new RmsMeter();
    /** Average with its sign, to tell the polarity. */
    private double average;
    private int overvoltageTicks;
    public boolean burnt;
    /** 0 to 1.2 */
    public double speed;

    public FanMotor(FanKind kind) {
        this.kind = kind;
    }

    public void connect(BridgeCollector bridges, InWorldNode plus, InWorldNode minus) {
        if (!burnt)
            bridges.bridge(plus, minus, ElectricalProperties.resistor((double) kind.volts * kind.volts / kind.watts));
    }

    /** @return whether it burnt in this tick */
    public boolean tick(SimulationResults results, InWorldNode plus, InWorldNode minus) {
        meter.add(results.getVoltageAt(plus, minus));
        double[] a = results.getVoltages(plus);
        double[] b = results.getVoltages(minus);
        double sum = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++)
            sum += (a[i] - b[i]) / a.length;
        average += (sum - average) * 0.2;

        double share = (kind.dc ? Math.max(0, average) : meter.get()) / kind.volts;
        double target = burnt || share < 0.5 ? 0 : Math.min(1.2, share);
        speed = Mth.approach((float) speed, (float) target, 0.04f);

        overvoltageTicks = !burnt && meter.get() > kind.volts * MAX_VOLTAGE ? overvoltageTicks + 1 : 0;
        if (overvoltageTicks <= BURNING_TICKS || !CEEConfigs.server().componentDamage.get())
            return false;
        burnt = true;
        return true;
    }

    public double volts() {
        return meter.get();
    }

    /** [W/K] */
    public double cooling() {
        return kind.cooling() * speed;
    }

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Burnt", burnt);
        tag.putDouble("Speed", speed);
        tag.putDouble("Average", average);
        tag.put("Meter", meter.write());
        return tag;
    }

    public void read(CompoundTag tag) {
        burnt = tag.getBoolean("Burnt");
        speed = tag.getDouble("Speed");
        average = tag.getDouble("Average");
        meter.read(tag.getCompound("Meter"));
    }
}