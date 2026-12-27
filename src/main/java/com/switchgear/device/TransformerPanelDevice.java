package com.switchgear.device;

import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.content.transmission_distribution.transformer.TransformerElectricalProperties;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.nodes.DirectionalNodeConnection;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;

/** Isolating transformer for the control circuit. A thermal cut-out switches it off while it is overloaded. */
public class TransformerPanelDevice extends PanelDevice {
    public enum Kind {
        P400_S230("transformer_380_220", 400, 230, 2500),
        P230_S24("transformer_220_24", 230, 24, 500),
        P400_S24("transformer_380_24", 400, 24, 500),
        P400_S12("transformer_380_12", 400, 12, 300),
        P230_S12("transformer_220_12", 230, 12, 300),
        P400_S36("transformer_380_36", 400, 36, 500),
        P230_S36("transformer_220_36", 230, 36, 500),
        P400_S48("transformer_380_48", 400, 48, 750),
        P230_S48("transformer_220_48", 230, 48, 750),
        P400_S120("transformer_380_120", 400, 120, 1500),
        P230_S120("transformer_220_120", 230, 120, 1500);

        public final String id;
        public final int primary;
        public final int secondary;
        public final int watts;

        Kind(String id, int primary, int secondary, int watts) {
            this.id = id;
            this.primary = primary;
            this.secondary = secondary;
            this.watts = watts;
        }
    }

    public static final int P1 = 1;
    public static final int P2 = 0;
    public static final int S1 = 3;
    public static final int S2 = 2;
    private static final double CUT_OUT_HEAT = 1.5;
    private static final double RESTART_HEAT = 0.7;

    public final Kind kind;
    private final ThermalModel core = new ThermalModel(600, 20);
    private final RMSHolder primary = new RMSHolder(10);
    private final RMSHolder secondary = new RMSHolder(10);
    private final RMSHolder load = new RMSHolder(10);
    /** Losses of about 3 % at the rated power, on each side. */
    private final double primaryResistance;
    private final double secondaryResistance;
    public boolean overheated;
    private double loss;

    public TransformerPanelDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, new String[]{"p2", "p1", "s2", "s1"}, new int[0], new int[0], 3);
        this.kind = kind;
        primaryResistance = 0.03 * kind.primary * kind.primary / kind.watts;
        secondaryResistance = 0.03 * kind.secondary * kind.secondary / kind.watts;
    }

    private InWorldNode inner(int index) {
        return new InWorldNode(nodes[0].id() + 1_000_000 + index, nodes[0].sourcePos());
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        if (overheated)
            return;
        InWorldNode p = inner(0);
        InWorldNode s = inner(1);
        bridges.addInternalNode(p);
        bridges.addInternalNode(s);
        TransformerElectricalProperties windings = new TransformerElectricalProperties((double) kind.primary / -kind.secondary,
                new DirectionalNodeConnection(p, nodes[P2]), new DirectionalNodeConnection(s, nodes[S2]));
        bridges.bridge(nodes[P1], p, ElectricalProperties.resistor(primaryResistance));
        bridges.bridge(p, nodes[P2], windings);
        bridges.bridge(nodes[S1], s, ElectricalProperties.resistor(secondaryResistance));
        bridges.bridge(s, nodes[S2], windings.getOtherProperties());
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double current = overheated ? 0 : Math.abs(results.getVoltageAt(nodes[S1], inner(1))) / secondaryResistance;
        primary.add(volts(results, P1, P2));
        secondary.add(overheated ? 0 : volts(results, S1, S2));
        load.add(current);
        // In a hot cabinet it has less reserve.
        double share = Mth.clamp(1 - (temperature - 80) / 60, 0.4, 1);
        core.tick(current, share * kind.watts / kind.secondary);
        double power = current * kind.secondary / kind.watts;
        loss = overheated ? 0 : 0.06 * kind.watts * power * power;
        if (overheated ? core.heat() < RESTART_HEAT : core.heat() > CUT_OUT_HEAT) {
            overheated = !overheated;
            markChanged();
            play(CEESoundEvents.CONTACT_OPEN.get(), 0.4f, 1.4f);
        }
        sync(primary.get(), secondary.get(), load.get());
    }

    @Override
    protected double heatLoss() {
        return loss;
    }

    @Override
    protected boolean feelsHeat() {
        return true;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Overheated", overheated);
        core.write(tag, "Heat");
        primary.write(tag, "Primary");
        secondary.write(tag, "Secondary");
        load.write(tag, "Load");
    }

    @Override
    protected void load(CompoundTag tag) {
        overheated = tag.getBoolean("Overheated");
        core.read(tag, "Heat");
        primary.read(tag, "Primary");
        secondary.read(tag, "Secondary");
        load.read(tag, "Load");
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("coil_half", 5.7, 7);
        v.text(kind.primary + "/" + kind.secondary, 5, 10.8, 1.1, 0xff26282b);
        v.part(overheated ? "window_red" : shown[1] > 1 ? "window_green" : "lamp_off", 2.9, 7);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, overheated ? "overheated" : shown[1] > 1 ? "running" : "no_power",
                overheated ? ChatFormatting.RED : shown[1] > 1 ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        addValue(tooltip, "primary", number(Math.round(shown[0])) + "V");
        addValue(tooltip, "secondary", number(Math.round(shown[1] * 10) / 10d) + "V");
        addValue(tooltip, "power", Math.round(shown[1] * shown[2]) + " / " + kind.watts + "W");
    }
}