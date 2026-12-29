package com.switchgear.plc;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import com.switchgear.device.Pole;
import com.switchgear.device.RmsMeter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

/** Three more inputs and outputs for the PLC to the left of it or above it. Has a supply of its own, for its outputs. */
public class PlcExpansionDevice extends PanelDevice {
    /** [ticks] until it notices that its PLC is gone */
    private static final int LEASE = 3;

    private final RmsMeter supply = new RmsMeter();
    private final RmsMeter[] meters = {new RmsMeter(), new RmsMeter(), new RmsMeter()};
    private final Pole[] outputs = {new Pole(PlcDevice.L, 6), new Pole(PlcDevice.L, 5), new Pole(PlcDevice.L, 4)};
    public final boolean[] inputs = new boolean[3];
    private final boolean[] commands = new boolean[3];
    public boolean powered;
    /** 1 for I4 to I6, 2 for I7 to I9, 0 without a PLC. */
    public int number;
    private BlockPos owner;
    private int lease;

    public PlcExpansionDevice(PanelAttachmentType type) {
        super(type, "plc_expansion", new String[]{"io_i3", "io_i2", "io_i1", "l_plus", "io_q3", "io_q2", "io_q1", "m"}, new int[0], new int[0], 1);
    }

    /** @return the module to the right of a device, or below it */
    static PlcExpansionDevice next(PanelDevice device) {
        if (!(device.level instanceof ServerLevel server))
            return null;
        for (BlockPos pos : new BlockPos[]{device.pos.relative(device.panelFacing.getCounterClockWise()), device.pos.below()}) {
            ElectricalPanelDevice panel = DevicesSavedData.load(server).getDevice(pos, ElectricalPanelDevice.class);
            if (panel != null && panel.attachments[ElectricalPanelSlot.FULL_SLOT.ordinal()] instanceof PlcExpansionDevice module
                    && module.panelFacing == device.panelFacing)
                return module;
        }
        return null;
    }

    /** Two PLCs may be next to the same module. It stays with the first one. */
    boolean claim(BlockPos plc, int number) {
        if (lease > 0 && owner != null && !owner.equals(plc))
            return false;
        owner = plc;
        lease = LEASE;
        if (this.number != number) {
            this.number = number;
            markChanged();
        }
        return true;
    }

    void command(int output, boolean on) {
        if (commands[output] == on)
            return;
        commands[output] = on;
        markChanged();
        play((on ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.25f, 1.7f);
    }

    public boolean output(int index) {
        return commands[index];
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[PlcDevice.L], nodes[PlcDevice.M], ElectricalProperties.resistor(20_000));
        for (int input : PlcDevice.INPUTS)
            bridges.bridge(nodes[input], nodes[PlcDevice.M], ElectricalProperties.resistor(20_000));
        for (Pole output : outputs)
            output.connect(this, bridges, 0.01);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[PlcDevice.L], nodes[PlcDevice.M]));
        boolean on = com.switchgear.device.ControlVoltage.isOn(supply.get());
        if (on != powered) {
            powered = on;
            markChanged();
        }
        if (lease > 0 && --lease == 0) {
            number = 0;
            owner = null;
            markChanged();
            for (int i = 0; i < 3; i++)
                command(i, false);
        }
        for (int i = 0; i < 3; i++) {
            meters[i].add(results.getVoltageAt(nodes[PlcDevice.INPUTS[i]], nodes[PlcDevice.M]));
            boolean value = powered && com.switchgear.device.ControlVoltage.isOn(meters[i].get(), Math.max(10, supply.get() * 0.5));
            if (value != inputs[i]) {
                inputs[i] = value;
                markChanged();
            }
            outputs[i].measure(this, results);
            outputs[i].set(this, powered && commands[i]);
        }
        sync(supply.get());
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Powered", powered);
        tag.putInt("Number", number);
        tag.put("Supply", supply.write());
        for (int i = 0; i < 3; i++) {
            tag.putBoolean("Input" + i, inputs[i]);
            tag.putBoolean("Command" + i, commands[i]);
            tag.put("Meter" + i, meters[i].write());
            outputs[i].write(tag, "Output" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        powered = tag.getBoolean("Powered");
        number = tag.getInt("Number");
        lease = LEASE;
        supply.read(tag.getCompound("Supply"));
        for (int i = 0; i < 3; i++) {
            inputs[i] = tag.getBoolean("Input" + i);
            commands[i] = tag.getBoolean("Command" + i);
            meters[i].read(tag.getCompound("Meter" + i));
            outputs[i].read(tag, "Output" + i);
        }
    }

    private String range(String letter) {
        return letter + (number * 3 + 1) + "-" + (number * 3 + 3);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("screen", 8, 9.7);
        v.text(number == 0 ? "NO PLC" : range("I") + " " + range("Q"), 8, 10.3, number == 0 ? 1.3 : 1.1, number == 0 ? 0xffff7060 : powered ? 0xff9cf5a4 : 0xff5f8a86, 0.05);
        for (int i = 0; i < 3; i++) {
            v.part(inputs[i] ? "lamp_green" : "lamp_off", 11.9 - i * 1.5, 6.9);
            v.part(commands[i] ? "lamp_red" : "lamp_off", 7.1 - i * 1.5, 6.9);
        }
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, number == 0 ? "no_plc" : powered ? "running" : "no_power", number == 0 ? ChatFormatting.RED : powered ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        if (com.switchgear.device.ControlVoltage.isTooHigh(shown[0]))
            addLine(tooltip, "supply", com.switchgear.device.ControlVoltage.warning());
        if (number == 0) {
            addHint(tooltip, "plc_expansion_hint");
            return;
        }
        PlcDevice.addBits(tooltip, "plc_inputs", inputs, number * 3);
        PlcDevice.addBits(tooltip, "plc_outputs", commands, number * 3);
        addValue(tooltip, "supply", Math.round(shown[0]) + "V");
    }
}
