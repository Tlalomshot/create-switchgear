package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.motor.MotorDevice;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Watches the sensor in the winding of a motor, and lets go before that burns. Then somebody has to push its button, as soon
 * as the motor is cooler. It also lets go without a voltage, and as long as the wires of the sensor are broken or touch each other.
 */
public class ThermistorRelayDevice extends PanelDevice {
    public static final int A1 = 0;
    public static final int T2 = 1;
    public static final int T1 = 2;
    public static final int A2 = 4;
    /** [%] of the heat that burns a winding */
    public static final int[] LIMITS = {60, 65, 70, 75, 80, 85, 90, 95};
    /** [%] below the limit, where it can be reset */
    public static final int COOLER = 15;
    /** [V] at the sensor, behind [Ohm] */
    private static final double VOLTS = 5, INNER = 1000;
    private static final double BROKEN = 5000, SHORT = 50;
    private static final int FAULT_TICKS = 5;

    public enum State {
        OK, HOT, BROKEN, SHORT
    }

    private final RmsMeter supply = new RmsMeter();
    /** 11-14 and 11-24 are closed while everything is fine, 11-12 otherwise. */
    public final Pole[] contacts = {new Pole(3, 7), new Pole(3, 5), new Pole(3, 6)};
    /** [%] */
    public double heat;
    public boolean powered;
    /** Stays until somebody resets it. */
    public boolean hot;
    private State wires = State.OK;
    private int faulty;
    private int since;

    public ThermistorRelayDevice(PanelAttachmentType type) {
        super(type, "thermistor_relay", new String[]{"a1", "ptc_2", "ptc_1", "11", "a2", "24", "12", "14"}, new int[]{LIMITS.length}, new int[]{4}, 4);
    }

    public int limit() {
        return LIMITS[settings[0]];
    }

    public State state() {
        return wires != State.OK ? wires : hot ? State.HOT : State.OK;
    }

    public boolean output() {
        return powered && state() == State.OK;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridges.bridge(nodes[A1], nodes[A2], ElectricalProperties.resistor(20_000));
        bridges.defaultZeroPotential(nodes[T2], 100);
        bridges.bridge(nodes[T1], nodes[T2], new DcSource(powered ? VOLTS : 0, INNER));
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[A1], nodes[A2]));
        boolean before = output();
        State stateBefore = state();
        // The source was there in this tick only if it was powered before.
        since = powered ? since + 1 : 0;
        if (since > 1)
            measure(results);
        powered = ControlVoltage.isOn(supply.get());
        if (output() != before || state() != stateBefore) {
            markChanged();
            if (output() != before)
                play((output() ? CEESoundEvents.CONTACT_CLOSE : state() == State.HOT ? CEESoundEvents.MCB_TRIP : CEESoundEvents.CONTACT_OPEN).get(), 0.5f, 1.5f);
        }
        for (Pole contact : contacts)
            contact.measure(this, results);
        contacts[0].set(this, output());
        contacts[1].set(this, output());
        contacts[2].set(this, !output());
        sync(powered ? Math.round(heat) : 0, powered ? 1 : 0, state().ordinal(), supply.get());
    }

    private void measure(SimulationResults results) {
        double[] a = results.getVoltages(nodes[T1]), b = results.getVoltages(nodes[T2]);
        int count = Math.min(a.length, b.length);
        double volts = 0;
        for (int i = 0; i < count; i++)
            volts += (a[i] - b[i]) / count;
        double ohms = volts > VOLTS * 0.99 ? 1e9 : INNER * Math.max(0, volts) / (VOLTS - volts);
        State now = ohms > BROKEN ? State.BROKEN : ohms < SHORT ? State.SHORT : State.OK;
        faulty = now == wires ? 0 : faulty + 1;
        if (faulty >= FAULT_TICKS) {
            wires = now;
            faulty = 0;
        }
        if (now != State.OK) {
            heat = 0;
            return;
        }
        heat = Math.max(0, (ohms - MotorDevice.SENSOR_COLD) / MotorDevice.SENSOR_RISE * 100);
        hot |= heat >= limit();
    }

    @Override
    protected int settingAt(double x, double y) {
        return x > 7.8 ? 0 : -1;
    }

    @Override
    protected String settingName(int setting) {
        return "thermistor_relay";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal("%" + LIMITS[choice]);
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.thermistor_relay.setting", limit());
    }

    /** Its button */
    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        play(CEESoundEvents.CONTACT_CLOSE.get(), 0.4f, 1.8f);
        if (!hot) {
            message(player, "thermistor_relay.fine", ChatFormatting.GRAY);
        } else if (!powered || wires != State.OK || heat > limit() - COOLER) {
            message(player, "thermistor_relay.wait", ChatFormatting.GOLD, Math.round(heat), limit() - COOLER);
        } else {
            hot = false;
            markChanged();
            message(player, "thermistor_relay.reset", ChatFormatting.GREEN);
        }
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putDouble("Warmth", heat);
        tag.putBoolean("Powered", powered);
        tag.putBoolean("Hot", hot);
        tag.putInt("Wires", wires.ordinal());
        tag.put("Supply", supply.write());
        for (int i = 0; i < 3; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        heat = tag.getDouble("Warmth");
        powered = tag.getBoolean("Powered");
        hot = tag.getBoolean("Hot");
        wires = State.values()[Math.clamp(tag.getInt("Wires"), 0, State.values().length - 1)];
        supply.read(tag.getCompound("Supply"));
        for (int i = 0; i < 3; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    private State shownState() {
        return State.values()[Math.clamp((int) shown[2], 0, State.values().length - 1)];
    }

    @Override
    public void draw(PanelVisuals v) {
        boolean on = shown[1] > 0;
        State state = shownState();
        if (on)
            v.text(state == State.BROKEN ? "E1" : state == State.SHORT ? "E2" : "%" + Math.round(shown[0]), 10.6, 9.6, 2.1,
                    state == State.OK ? shown[0] > 60 ? 0xffffc040 : 0xff8fff9a : 0xffff7060, 0.6);
        v.part(on && state == State.OK ? "lamp_green" : "lamp_off", 6.6, 10.2);
        v.part(on && state != State.OK ? "lamp_red" : "lamp_off", 4.4, 10.2);
        v.part("button_red", 5.5, 7);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        boolean on = shown[1] > 0;
        State state = shownState();
        addState(tooltip, !on ? "no_power" : state == State.OK ? "running" : state == State.HOT ? "tripped" : state == State.BROKEN ? "ptc_broken" : "ptc_short",
                !on ? ChatFormatting.GOLD : state == State.OK ? ChatFormatting.GREEN : ChatFormatting.RED);
        if (ControlVoltage.isTooHigh(shown[3]))
            addLine(tooltip, "supply", ControlVoltage.warning());
        if (on && (state == State.OK || state == State.HOT))
            addValue(tooltip, "heat", "%" + Math.round(shown[0]));
        addValue(tooltip, "threshold", "%" + limit());
        boolean closed = on && state == State.OK;
        AuxRelayDevice.addContact(tooltip, "contact_11", closed);
        AuxRelayDevice.addContact(tooltip, "contact_12", !closed);
        AuxRelayDevice.addContact(tooltip, "contact_24", closed);
        if (on && state != State.OK)
            addHint(tooltip, state == State.HOT ? "ptc_hot_hint" : "ptc_wire_hint");
    }
}