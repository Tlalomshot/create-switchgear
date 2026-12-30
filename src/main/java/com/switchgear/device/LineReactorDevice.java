package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.switchgear.thermal.ThermalModel;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Three coils in front of a converter. They let half of its harmonics back into the line. */
public class LineReactorDevice extends PanelDevice {
    public enum Kind {
        A120("line_reactor_120a", 120), A500("line_reactor_500a", 500);

        public final String id;
        public final int amps;

        Kind(String id, int amps) {
            this.id = id;
            this.amps = amps;
        }
    }

    private static final double CUT_OUT_HEAT = 1.5;
    private static final double RESTART_HEAT = 0.7;

    public final Kind kind;
    public final Pole[] poles = {new Pole(LINE[0], LOAD[0]), new Pole(LINE[1], LOAD[1]), new Pole(LINE[2], LOAD[2])};
    private final ThermalModel core = new ThermalModel(1200, 12);
    /** The switch in its windings opens until it is cooler. */
    public boolean overheated;

    public LineReactorDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, new String[]{"pe", "l3", "l2", "l1", "pe", "t3", "t2", "t1"}, new int[0], new int[0], 4);
        this.kind = kind;
    }

    /** The comb is too thin for the big one. */
    @Override
    public int combTerminal(int bar) {
        return kind.amps > COMB_AMPS ? -1 : super.combTerminal(bar);
    }

    /** Of the copper. What it does to harmonics is not simulated, see {@link Harmonics#link}. */
    private double resistance() {
        return 0.25 / kind.amps;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (Pole pole : poles)
            pole.connect(this, bridges, resistance());
        bridges.bridge(nodes[AUX_TOP], nodes[AUX_BOTTOM], ElectricalProperties.resistor(0.0005));
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double strongest = 0;
        for (Pole pole : poles) {
            pole.measure(this, results);
            strongest = Math.max(strongest, pole.rms());
        }
        core.tick(strongest, kind.amps);
        if (overheated ? core.heat() < RESTART_HEAT : core.heat() > CUT_OUT_HEAT) {
            overheated = !overheated;
            markChanged();
            play(CEESoundEvents.CONTACT_OPEN.get(), 0.5f, 1.1f);
        }
        for (Pole pole : poles)
            pole.set(this, !overheated);
        Harmonics harmonics = Harmonics.of(level);
        if (!overheated)
            for (int i = 0; i < 3; i++)
                harmonics.link(results, nodes[LINE[i]], nodes[LOAD[i]], Harmonics.REACTOR);
        sync(poles[0].rms(), poles[1].rms(), poles[2].rms(), harmonics.watch(results, this, LINE).thd());
    }

    /** 60 or 250 W at the rated current */
    @Override
    protected double heatLoss() {
        double most = Math.max(shown[0], Math.max(shown[1], shown[2]));
        return kind.amps * 0.5 * most * most / (kind.amps * kind.amps);
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Overheated", overheated);
        core.write(tag, "Heat");
        for (int i = 0; i < 3; i++)
            poles[i].write(tag, "Pole" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        overheated = tag.getBoolean("Overheated");
        core.read(tag, "Heat");
        for (int i = 0; i < 3; i++)
            poles[i].read(tag, "Pole" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.text(overheated ? "HOT" : kind.amps + " A", 8, 4.95, 0.95, overheated ? 0xffc02020 : 0xff26282b, 0.42);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, overheated ? "overheated" : "ready", overheated ? ChatFormatting.RED : ChatFormatting.GREEN);
        System.arraycopy(shown, 0, shownCurrents, 0, 3);
        addCurrents(tooltip, kind.amps);
        addValue(tooltip, "thd", String.format("%.1f %%", shown[3]));
    }
}
