package com.switchgear.contactor;

import com.switchgear.device.RmsMeter;
import net.minecraft.nbt.CompoundTag;

/** Works on both DC and AC, with separate pick-up and drop-out voltages. */
public class ContactorCoil {
    /** 20 W at 230 V. */
    public static final double RESISTANCE = 2645;
    /** Of the contactors, at 230 V. */
    public static final double DROP_OUT = 110;

    public final double nominal;
    private final RmsMeter meter = new RmsMeter();
    private boolean energized;

    public ContactorCoil() {
        this(230);
    }

    public ContactorCoil(double nominal) {
        this.nominal = nominal;
    }

    /** @param sample voltage across the coil in this tick, signed */
    public void tick(double sample) {
        meter.add(sample);
        if (energized ? voltage() < nominal * 0.5 : voltage() >= nominal * 0.85)
            energized = !energized;
    }

    public double voltage() {
        return meter.get();
    }

    public boolean energized() {
        return energized;
    }

    public CompoundTag write() {
        CompoundTag tag = meter.write();
        tag.putBoolean("Energized", energized);
        return tag;
    }

    public void read(CompoundTag tag) {
        meter.read(tag);
        energized = tag.getBoolean("Energized");
    }
}