package com.switchgear.device;

import com.george_vi.electroenergetics.simulation.electrical_properties.MicroTickingElectricalProperties;

/** One output phase of the frequency converter: a sine wave behind a small resistance. */
public class PhaseSource extends MicroTickingElectricalProperties {
    public static final double RESISTANCE = 0.05;

    private final double amplitude;
    private final double angle;
    private final double degreesPerTick;

    /** @param angle in degrees, at the start of the tick */
    public PhaseSource(double amplitude, double angle, double degreesPerTick) {
        this(amplitude, angle, degreesPerTick, RESISTANCE);
    }

    public PhaseSource(double amplitude, double angle, double degreesPerTick, double resistance) {
        this.amplitude = amplitude;
        this.angle = angle;
        this.degreesPerTick = degreesPerTick;
        this.resistance = resistance;
    }

    public double volts(int sample, int samples) {
        return amplitude * Math.sin(Math.toRadians(angle + degreesPerTick * sample / samples));
    }

    @Override
    public void tick(double[] allVoltages, int microTick, int totalMicroTicks, int n1, int n2) {
        // A positive current source raises the second node, but the output is the first one.
        currentSource = -volts(microTick, totalMicroTicks) / resistance;
    }
}