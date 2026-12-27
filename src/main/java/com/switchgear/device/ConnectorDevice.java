package com.switchgear.device;

import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Passive connections: a busbar, terminals, and phase lamps that also pass the phases on. */
public class ConnectorDevice extends PanelDevice {
    public enum Kind {
        BUSBAR("busbar", "bar", "bar", "bar", "bar", "bar", "bar", "bar", "bar"),
        TERMINALS("terminal_block", "k4", "k3", "k2", "k1", "k4", "k3", "k2", "k1"),
        PHASE_LAMPS("phase_lamps", "n", "l3", "l2", "l1", "n", "l3", "l2", "l1");

        public final String id;
        final String[] names;

        Kind(String id, String... names) {
            this.id = id;
            this.names = names;
        }
    }

    private static final double RESISTANCE = 0.0005;
    private static final double LAMP_RESISTANCE = 22_000;
    private static final String[] LAMPS = {"lamp_red", "lamp_yellow", "lamp_blue"};

    public final Kind kind;
    private final RMSHolder[] volts = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};

    public ConnectorDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, kind.names, new int[0], new int[0], 3);
        this.kind = kind;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        ElectricalProperties wire = ElectricalProperties.resistor(RESISTANCE);
        if (kind == Kind.BUSBAR) {
            for (int i = 1; i < nodes.length; i++)
                bridges.bridge(nodes[0], nodes[i], wire);
            return;
        }
        for (int i = 0; i < 4; i++)
            bridges.bridge(nodes[i], nodes[i + 4], wire);
        if (kind == Kind.PHASE_LAMPS)
            for (int phase = 0; phase < 3; phase++)
                bridges.bridge(nodes[LINE[phase]], nodes[0], ElectricalProperties.resistor(LAMP_RESISTANCE));
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        if (kind != Kind.PHASE_LAMPS)
            return;
        for (int phase = 0; phase < 3; phase++)
            volts[phase].add(volts(results, LINE[phase], 0));
        sync(volts[0].get(), volts[1].get(), volts[2].get());
    }

    @Override
    protected void save(CompoundTag tag) {
        for (int i = 0; i < 3; i++)
            volts[i].write(tag, "Volts" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        for (int i = 0; i < 3; i++)
            volts[i].read(tag, "Volts" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        switch (kind) {
            case BUSBAR -> v.part("bar", 8, 8);
            case TERMINALS -> {
                for (int i = 0; i < 4; i++)
                    v.text(Integer.toString(i + 1), 12 - i * 2.67, 8.8, 1.6, 0xffeadfc4);
            }
            case PHASE_LAMPS -> {
                for (int i = 0; i < 3; i++) {
                    v.part(shown[i] > 15 ? LAMPS[i] : "lamp_off", 11 - i * 3, 7.6);
                    v.text("L" + (i + 1), 11 - i * 3, 10.4, 1.1, 0xffe8eaed);
                }
            }
        }
    }

    @Override
    protected void describe(List<Component> tooltip) {
        if (kind == Kind.PHASE_LAMPS)
            for (int i = 0; i < 3; i++)
                addLine(tooltip, "voltage_" + (i + 1), Component.literal(Math.round(shown[i]) + "V")
                        .withStyle(shown[i] > 15 ? ChatFormatting.AQUA : ChatFormatting.RED));
        else
            addHint(tooltip, kind.id + "_hint");
    }
}