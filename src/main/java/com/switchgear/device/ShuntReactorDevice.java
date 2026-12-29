package com.switchgear.device;

import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Three coils on one core. They draw the reactive power that is left when there are too many capacitors on a line. */
public class ShuntReactorDevice extends PanelDevice {
    public enum Kind {
        SMALL("shunt_reactor_2_5kvar", 2_500), MEDIUM("shunt_reactor_5kvar", 5_000), BIG("shunt_reactor_10kvar", 10_000);

        public final String id;
        /** At 400 V and 50 Hz. */
        public final int vars;

        Kind(String id, int vars) {
            this.id = id;
            this.vars = vars;
        }
    }

    /** [Ohm] from the upper terminals to the lower ones, where the line goes on. */
    static final double THROUGH = 0.0005;
    /** The core is made for 400 V. */
    private static final double SATURATION = 2;

    public final Kind kind;
    private final RotatingField field = new RotatingField();
    private final ReactiveLoad load = new ReactiveLoad(12, 0.9955);
    private final RMSHolder volts = new RMSHolder(10);

    public ShuntReactorDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, new String[]{"pe", "l3", "l2", "l1", "pe", "t3", "t2", "t1"}, new int[0], new int[0], 2);
        this.kind = kind;
    }

    private InWorldNode star() {
        return new InWorldNode(nodes[0].id() + 1_000_000, nodes[0].sourcePos());
    }

    /** A coil takes more at a low frequency. */
    private double siemens() {
        double hertz = Math.abs(field.rpm()) * 0.15625;
        return hertz < 1 ? 0 : kind.vars / (3d * 230 * 230) * Math.min(SATURATION, 50 / hertz);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        InWorldNode star = star();
        bridges.addInternalNode(star);
        InWorldNode[] from = new InWorldNode[3];
        for (int i = 0; i < 3; i++) {
            from[i] = nodes[LINE[i]];
            bridges.bridge(nodes[LINE[i]], nodes[LOAD[i]], ElectricalProperties.resistor(THROUGH));
        }
        bridges.bridge(nodes[AUX_TOP], nodes[AUX_BOTTOM], ElectricalProperties.resistor(THROUGH));
        load.bridge(bridges, from, new InWorldNode[]{star, star, star}, siemens(), 200_000);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double[] star = results.getVoltages(star());
        double[][] v = new double[3][];
        for (int i = 0; i < 3; i++) {
            v[i] = results.getVoltages(nodes[LINE[i]]).clone();
            for (int s = 0; s < Math.min(v[i].length, star.length); s++)
                v[i][s] -= star[s];
        }
        field.add(v[0], v[1], v[2]);
        load.follow(v[0], v[1], v[2], field);
        volts.add(field.volts());
        sync(volts.get(), field.rotates() ? volts.get() * siemens() : 0);
    }

    /** One percent of its power. */
    @Override
    protected double heatLoss() {
        return 3 * shown[0] * shown[1] * 0.01;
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
        v.text(number(kind.vars / 1000d) + " kVAr", 8, 5.05, 0.95, 0xff26282b, 0.97);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addValue(tooltip, "voltage", Math.round(shown[0]) + "V");
        addValue(tooltip, "current", String.format("%.1fA", shown[1]));
        addValue(tooltip, "reactive_power", String.format("+%.2f kVAr", 3 * shown[0] * shown[1] / 1000));
    }
}
