package com.switchgear.thermal;

import net.minecraft.nbt.CompoundTag;

/**
 * The bimetal strip of one phase. It is heated by the square of the current and cools down exponentially.
 * A heat of 1 is where it settles at exactly the set current.
 */
public class ThermalModel {
    /** 1.05 times the set current never trips, anything above it does sooner or later. */
    public static final double TRIP_HEAT = 1.05 * 1.05;
    public static final double RESET_HEAT = 0.85;
    /** [ticks] About 20 s at 1.5 times, 9 s at 2 times and 1 s at 6 times the set current, from cold. */
    private static final double TIME_CONSTANT = 600;
    /** Leaves short circuits to the breaker, so that a cleared one does not trip the relay as well. */
    private static final double MAX_LOAD = 12;

    private final double timeConstant;
    private final double maxLoad;
    private double heat;

    public ThermalModel() {
        this(TIME_CONSTANT, MAX_LOAD);
    }

    /** @param timeConstant in ticks */
    public ThermalModel(double timeConstant, double maxLoad) {
        this.timeConstant = timeConstant;
        this.maxLoad = maxLoad;
    }

    public void tick(double current, double setting) {
        tick(current, setting, 1);
    }

    /** @param cooling how much faster than usual the heat leaves */
    public void tick(double current, double setting, double cooling) {
        double load = Math.min(Math.abs(current) / setting, maxLoad);
        heat += (load * load - heat * cooling) / timeConstant;
    }

    public void coolDown() {
        heat = 0;
    }

    public double heat() {
        return heat;
    }

    public void write(CompoundTag tag, String key) {
        tag.putDouble(key, heat);
    }

    public void read(CompoundTag tag, String key) {
        heat = tag.getDouble(key);
    }
}