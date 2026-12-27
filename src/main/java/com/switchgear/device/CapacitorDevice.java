package com.switchgear.device;

import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Three phase capacitor bank. It supplies the reactive power that motors would otherwise draw through the line. */
public class CapacitorDevice extends PanelDevice {
    public enum Kind {
        SMALL("capacitor_2_5kvar", 2_500), MEDIUM("capacitor_5kvar", 5_000), BIG("capacitor_10kvar", 10_000);

        public final String id;
        /** At 400 V and 50 Hz. */
        public final int vars;

        Kind(String id, int vars) {
            this.id = id;
            this.vars = vars;
        }
    }

    /** L1, L2, L3 */
    public static final int[] PHASES = {1, 0, 3};
    public static final int PE = 2;

    public final Kind kind;
    private final RotatingField field = new RotatingField();
    private final ReactiveLoad load = new ReactiveLoad(12, 0.9955);
    private final RMSHolder volts = new RMSHolder(10);

    public CapacitorDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, new String[]{"l2", "l1", "pe", "l3"}, new int[0], new int[0], 2);
        this.kind = kind;
    }

    /** Its third phase is at the bottom, where no comb reaches it. */
    @Override
    public int combTerminal(int bar) {
        return -1;
    }

    private InWorldNode star() {
        return new InWorldNode(nodes[0].id() + 1_000_000, nodes[0].sourcePos());
    }

    private double siemens() {
        double hertz = Math.abs(field.rpm()) * 0.15625;
        return kind.vars / (3d * 230 * 230) * Math.min(1.5, hertz / 50);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        InWorldNode star = star();
        bridges.addInternalNode(star);
        InWorldNode[] from = new InWorldNode[3];
        for (int i = 0; i < 3; i++)
            from[i] = nodes[PHASES[i]];
        load.bridge(bridges, from, new InWorldNode[]{star, star, star}, -siemens(), 200_000);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double[] star = results.getVoltages(star());
        double[][] v = new double[3][];
        for (int i = 0; i < 3; i++) {
            v[i] = results.getVoltages(nodes[PHASES[i]]).clone();
            for (int s = 0; s < Math.min(v[i].length, star.length); s++)
                v[i][s] -= star[s];
        }
        field.add(v[0], v[1], v[2]);
        load.follow(v[0], v[1], v[2], field);
        volts.add(field.volts());
        double amps = field.rotates() ? volts.get() * siemens() : 0;
        sync(volts.get(), amps);
    }

    @Override
    protected void save(CompoundTag tag) {
        volts.write(tag, "Volts");
    }

    @Override
    protected void load(CompoundTag tag) {
        volts.read(tag, "Volts");
    }

    @Override
    public void draw(PanelVisuals v) {
        double x = 5;
        v.text(number(kind.vars / 1000d), x, 10.6, 1.3, 0xff26282b);
        v.part(shown[1] > 0.1 ? "lamp_green" : "lamp_off", x, 6.4);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addValue(tooltip, "voltage", Math.round(shown[0]) + "V");
        addValue(tooltip, "current", String.format("%.1fA", shown[1]));
        addValue(tooltip, "reactive_power", String.format("-%.2f kVAr", 3 * shown[0] * shown[1] / 1000));
    }
}