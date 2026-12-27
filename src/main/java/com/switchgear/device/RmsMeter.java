package com.switchgear.device;

import com.george_vi.electroenergetics.foundation.RMSHolder;
import net.minecraft.nbt.CompoundTag;

/** Voltage of a control input. Works on DC and AC. */
public class RmsMeter {
    private static final double DEAD = 5;

    private final RMSHolder rms = new RMSHolder(10);
    private double last;
    private double beforeLast;
    private double value;

    public void add(double sample) {
        rms.add(sample);
        // A flat signal is DC (or a cut supply), so there is no need to wait for the RMS window to fill.
        double tolerance = Math.max(DEAD, Math.abs(sample) * 0.01);
        boolean flat = Math.abs(sample - last) < tolerance && Math.abs(sample - beforeLast) < tolerance;
        value = flat ? Math.abs(sample) : rms.get();
        beforeLast = last;
        last = sample;
    }

    public double get() {
        return value;
    }

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        rms.write(tag, "Samples");
        tag.putDouble("Last", last);
        tag.putDouble("BeforeLast", beforeLast);
        tag.putDouble("Voltage", value);
        return tag;
    }

    public void read(CompoundTag tag) {
        rms.read(tag, "Samples");
        last = tag.getDouble("Last");
        beforeLast = tag.getDouble("BeforeLast");
        value = tag.getDouble("Voltage");
    }
}