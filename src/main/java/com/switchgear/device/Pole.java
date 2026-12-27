package com.switchgear.device;

import com.george_vi.electroenergetics.content.cut_off_switch.SwitchingBehaviour;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.nbt.CompoundTag;

/** One switched contact between two nodes of a panel device. */
public class Pole {
    private static final double OPEN_CIRCUIT = 1e+10d;

    public final int from;
    public final int to;
    private SwitchingBehaviour contact = new SwitchingBehaviour();
    private final RMSHolder rms = new RMSHolder(10);
    private double resistance = OPEN_CIRCUIT;
    private double voltage;
    private double current;

    public Pole(int from, int to) {
        this.from = from;
        this.to = to;
    }

    public void connect(PanelDevice device, BridgeCollector bridges, double closedResistance) {
        resistance = contact.state == SwitchingBehaviour.SwitchState.CLOSED ? closedResistance : contact.resistance();
        if (resistance < OPEN_CIRCUIT)
            bridges.bridge(device.nodes[from], device.nodes[to], ElectricalProperties.resistor(resistance));
    }

    public void measure(PanelDevice device, SimulationResults results) {
        voltage = results.getVoltageAt(device.nodes[from], device.nodes[to]);
        current = resistance < OPEN_CIRCUIT ? Math.abs(voltage) / resistance : 0;
        rms.add(current);
    }

    /** Has to be called every tick, after measuring. */
    public void set(PanelDevice device, boolean closed) {
        contact.isClosed = closed;
        contact.postTick(voltage, device.getCenter(), device.level);
    }

    /** [A] in this tick */
    public double current() {
        return current;
    }

    public double rms() {
        return rms.get();
    }

    public void write(CompoundTag tag, String key) {
        CompoundTag own = contact.write();
        rms.write(own, "Current");
        tag.put(key, own);
    }

    public void read(CompoundTag tag, String key) {
        CompoundTag own = tag.getCompound(key);
        contact = new SwitchingBehaviour(own);
        rms.read(own, "Current");
    }
}