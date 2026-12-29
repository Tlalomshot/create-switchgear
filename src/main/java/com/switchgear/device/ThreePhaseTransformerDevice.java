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

/** Between 400 V at the top and 690 V at the bottom. Either side can be fed. */
public class ThreePhaseTransformerDevice extends PanelDevice {
    public enum Kind {
        /** Open windings, cooled by the air of the cabinet. */
        DRY("transformer_3p_400_690_dry", 15_000, 0.02, 1, 600),
        /** Without oil too, but with fins that carry a part of the heat outside. */
        RADIATOR("transformer_3p_400_690_radiator", 25_000, 0.015, 0.6, 1000),
        /** The oil takes the heat to the radiator, and needs long to get hot. */
        OIL("transformer_3p_400_690_oil", 40_000, 0.01, 0.5, 3000);

        public final String id;
        /** [W] of all three phases */
        public final int watts;
        /** At the rated power. */
        final double loss;
        /** Part of the loss that stays in the cabinet. */
        final double cabinet;
        /** [ticks] */
        final int inertia;

        Kind(String id, int watts, double loss, double cabinet, int inertia) {
            this.id = id;
            this.watts = watts;
            this.loss = loss;
            this.cabinet = cabinet;
            this.inertia = inertia;
        }
    }

    /** [V] between two phases, at the top and at the bottom */
    public static final int UPPER = 400;
    public static final int LOWER = 690;
    public static final int N_IN = AUX_TOP;
    public static final int N_OUT = AUX_BOTTOM;
    private static final double CUT_OUT_HEAT = 1.5;
    private static final double RESTART_HEAT = 0.7;

    public final Kind kind;
    /** The windings share one core, so the hottest phase counts. */
    private final ThermalModel core;
    private final RMSHolder[] outputs = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final RMSHolder[] currents = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final double primaryResistance;
    private final double secondaryResistance;
    private double loss;
    public boolean overheated;

    public ThreePhaseTransformerDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, new String[]{"n_in", "l3", "l2", "l1", "n_out", "t3", "t2", "t1"}, new int[0], new int[0], 7);
        this.kind = kind;
        core = new ThermalModel(kind.inertia, 20);
        primaryResistance = kind.loss / 2 * UPPER * UPPER / kind.watts;
        secondaryResistance = kind.loss / 2 * LOWER * LOWER / kind.watts;
    }

    /** [A] per phase on the side with 690 V */
    public double ratedCurrent() {
        return kind.watts / (Math.sqrt(3) * LOWER);
    }

    private InWorldNode inner(int phase, int side) {
        return new InWorldNode(nodes[0].id() + 1_000_000 + phase * 2 + side, nodes[0].sourcePos());
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        if (overheated)
            return;
        for (int phase = 0; phase < POLES; phase++) {
            InWorldNode p = inner(phase, 0);
            InWorldNode s = inner(phase, 1);
            bridges.addInternalNode(p);
            bridges.addInternalNode(s);
            TransformerElectricalProperties windings = new TransformerElectricalProperties((double) UPPER / -LOWER,
                    new DirectionalNodeConnection(p, nodes[N_IN]), new DirectionalNodeConnection(s, nodes[N_OUT]));
            bridges.bridge(nodes[LINE[phase]], p, ElectricalProperties.resistor(primaryResistance));
            bridges.bridge(p, nodes[N_IN], windings);
            bridges.bridge(nodes[LOAD[phase]], s, ElectricalProperties.resistor(secondaryResistance));
            bridges.bridge(s, nodes[N_OUT], windings.getOtherProperties());
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double highest = 0;
        double squares = 0;
        for (int phase = 0; phase < POLES; phase++) {
            double current = overheated ? 0 : Math.abs(results.getVoltageAt(nodes[LOAD[phase]], inner(phase, 1))) / secondaryResistance;
            currents[phase].add(current);
            outputs[phase].add(overheated ? 0 : volts(results, LOAD[phase], N_OUT));
            highest = Math.max(highest, currents[phase].get());
            squares += currents[phase].get() * currents[phase].get();
        }
        double share = Mth.clamp(1 - (temperature - 80) / 60, 0.4, 1);
        // Harmonics heat its core and windings, by half at 10 %.
        Harmonics harmonics = Harmonics.of(level);
        if (!overheated)
            for (int i = 0; i < POLES; i++)
                harmonics.link(results, nodes[LINE[i]], nodes[LOAD[i]], Harmonics.TRANSFORMER);
        double extra = 1 + 0.05 * Math.max(harmonics.watch(results, this, LINE).thd(), harmonics.watch(results, this, LOAD).thd());
        core.tick(highest * Math.sqrt(extra), ratedCurrent() * share);
        loss = extra * kind.loss * kind.watts * squares / (3 * ratedCurrent() * ratedCurrent());
        if (overheated ? core.heat() < RESTART_HEAT : core.heat() > CUT_OUT_HEAT) {
            overheated = !overheated;
            markChanged();
            play(CEESoundEvents.CONTACT_OPEN.get(), 0.5f, 1.1f);
        }
        sync(outputs[0].get(), outputs[1].get(), outputs[2].get(), currents[0].get(), currents[1].get(), currents[2].get(),
                (volts(results, LINE[0], LINE[1]) + volts(results, LINE[1], LINE[2]) + volts(results, LINE[2], LINE[0])) / 3);
    }

    @Override
    protected double heatLoss() {
        return loss * kind.cabinet;
    }

    @Override
    protected boolean feelsHeat() {
        return true;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Overheated", overheated);
        core.write(tag, "Heat");
        for (int i = 0; i < POLES; i++) {
            outputs[i].write(tag, "Output" + i);
            currents[i].write(tag, "Current" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        overheated = tag.getBoolean("Overheated");
        core.read(tag, "Heat");
        for (int i = 0; i < POLES; i++) {
            outputs[i].read(tag, "Output" + i);
            currents[i].read(tag, "Current" + i);
        }
    }

    @Override
    public void draw(PanelVisuals v) {
        if (kind != Kind.OIL)
            for (int i = 0; i < POLES; i++)
                v.part("coil_3p", 10.9 - i * 2.9, 6.8);
        v.text(UPPER + "/" + LOWER + "V", 9, 10.9, 1.2, 0xff26282b);
        v.part(overheated ? "window_red" : shown[0] > 1 ? "window_green" : "lamp_off", 4, 10.1);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, overheated ? "overheated" : shown[0] > 1 ? "running" : "no_power",
                overheated ? ChatFormatting.RED : shown[0] > 1 ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        addValue(tooltip, "upper_side", Math.round(shown[6]) + "V");
        addValue(tooltip, "lower_side", Math.round((shown[0] + shown[1] + shown[2]) / 3 * Math.sqrt(3)) + "V");
        System.arraycopy(shown, 3, shownCurrents, 0, POLES);
        addCurrents(tooltip, ratedCurrent());
        double most = Math.max(shown[3], Math.max(shown[4], shown[5]));
        addValue(tooltip, "load", "%" + Math.round(100 * most / ratedCurrent()) + " / " + kind.watts / 1000 + " kVA");
    }
}