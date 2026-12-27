package com.switchgear.device;

import com.george_vi.electroenergetics.simulation.electrical_properties.MicroTickingElectricalProperties;

/** Raises the first node over the second one, behind a small resistance. */
public class DcSource extends MicroTickingElectricalProperties {
    public DcSource(double volts, double resistance) {
        this.resistance = resistance;
        this.currentSource = -volts / resistance;
    }

    @Override
    public void tick(double[] allVoltages, int microTick, int totalMicroTicks, int n1, int n2) {
    }
}