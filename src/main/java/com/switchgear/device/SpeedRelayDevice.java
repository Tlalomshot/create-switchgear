package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.motor.Encoder;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/** Watches the encoder of a motor, and switches when the motor is fast enough. A broken wire counts as a standing motor. */
public class SpeedRelayDevice extends PanelDevice {
    public static final int A1 = 0;
    public static final int S2 = 1;
    public static final int S1 = 2;
    public static final int A2 = 4;
    /** [RPM] */
    public static final int[] SPEEDS = {8, 16, 32, 48, 64, 80, 96, 112, 120, 128, 144, 160, 176, 192, 200, 208, 224, 232, 240, 248};
    /** Lets go below this part of the chosen speed, so that it does not chatter. */
    private static final double RELEASE = 0.92;

    private final RmsMeter supply = new RmsMeter();
    /** 15-18 and 15-28 close at the speed, 15-16 opens. */
    public final Pole[] contacts = {new Pole(3, 7), new Pole(3, 5), new Pole(3, 6)};
    /** [RPM] of the motor */
    public double rpm;
    public boolean powered;
    public boolean output;

    public SpeedRelayDevice(PanelAttachmentType type) {
        super(type, "speed_relay", new String[]{"a1", "s2", "s1", "15", "a2", "28", "16", "18"}, new int[]{SPEEDS.length}, new int[]{14}, 4);
    }

    public int speed() {
        return SPEEDS[settings[0]];
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridges.bridge(nodes[A1], nodes[A2], ElectricalProperties.resistor(20_000));
        bridges.bridge(nodes[S1], nodes[S2], ElectricalProperties.resistor(100_000));
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[A1], nodes[A2]));
        double[] a = results.getVoltages(nodes[S1]), b = results.getVoltages(nodes[S2]);
        int count = Math.min(a.length, b.length);
        double volts = 0;
        for (int i = 0; i < count; i++)
            volts += (a[i] - b[i]) / count;
        rpm += (Math.abs(volts) / Encoder.VOLTS - rpm) * 0.5;

        powered = ControlVoltage.isOn(supply.get());
        boolean result = powered && rpm >= speed() * (output ? RELEASE : 1) - 0.5;
        if (result != output) {
            output = result;
            markChanged();
            play((output ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.4f, 1.6f);
        }
        for (Pole contact : contacts)
            contact.measure(this, results);
        contacts[0].set(this, output);
        contacts[1].set(this, output);
        contacts[2].set(this, !output);
        sync(powered ? rpm : 0, powered ? 1 : 0, output ? 1 : 0, supply.get());
    }

    @Override
    protected int settingAt(double x, double y) {
        return 0;
    }

    @Override
    protected String settingName(int setting) {
        return "speed_relay";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(SPEEDS[choice] + " RPM");
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.speed_relay.setting", speed());
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putDouble("Rpm", rpm);
        tag.putBoolean("Powered", powered);
        tag.putBoolean("Output", output);
        tag.put("Supply", supply.write());
        for (int i = 0; i < 3; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        rpm = tag.getDouble("Rpm");
        powered = tag.getBoolean("Powered");
        output = tag.getBoolean("Output");
        supply.read(tag.getCompound("Supply"));
        for (int i = 0; i < 3; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        boolean on = shown[1] > 0;
        if (on)
            v.text(Long.toString(Math.round(shown[0])), 9.2, 10.55, 1.5, 0xff8fe8ff, 0.6);
        v.part("dial", 10.2, 6.8, 0, -135 + 270d * settings[0] / (SPEEDS.length - 1));
        v.text(Integer.toString(speed()), 6, 7.3, 1.2, 0xff26282b, 0.6);
        v.part(on ? "lamp_green" : "lamp_off", 4.4, 10.6);
        v.part(shown[2] > 0 ? "lamp_yellow" : "lamp_off", 4.4, 9);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        boolean on = shown[1] > 0, reached = shown[2] > 0;
        addState(tooltip, on ? "running" : "no_power", on ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        if (ControlVoltage.isTooHigh(shown[3]))
            addLine(tooltip, "supply", ControlVoltage.warning());
        addValue(tooltip, "motor_speed", Math.round(shown[0]) + " RPM");
        addValue(tooltip, "threshold", speed() + " RPM");
        AuxRelayDevice.addContact(tooltip, "contact_15", reached);
        AuxRelayDevice.addContact(tooltip, "contact_16", !reached);
        AuxRelayDevice.addContact(tooltip, "contact_28", reached);
    }
}
