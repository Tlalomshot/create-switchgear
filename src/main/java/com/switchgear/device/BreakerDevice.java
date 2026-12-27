package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Three pole breaker. An overload trips it by heat, a short circuit at once, always all poles together. */
public class BreakerDevice extends PanelDevice {
    public enum Kind {
        MCB("breaker_3p", new int[]{10, 16, 20, 25, 32, 40, 50, 63}, new String[]{"B", "C", "D", "K"}, new int[]{5, 10, 20, 12}),
        MCCB("mccb", new int[]{63, 80, 100, 125, 160, 200, 250}, new String[]{"5x", "8x", "10x"}, new int[]{5, 8, 10});

        public final String id;
        public final int[] amps;
        final String[] curves;
        /** Trips at once above this multiple of the rated current. */
        public final int[] multiples;

        Kind(String id, int[] amps, String[] curves, int[] multiples) {
            this.id = id;
            this.amps = amps;
            this.curves = curves;
            this.multiples = multiples;
        }
    }

    public static final String[] NODES = {"l3", "l2", "l1", "t3", "t2", "t1"};
    /** 1.3 times the rated current. */
    private static final double TRIP_HEAT = 1.3 * 1.3;
    /** Curve K bears the start of a motor, but no overload. */
    private static final double K_TRIP_HEAT = 1.15 * 1.15;

    public final Kind kind;
    public final Pole[] poles = {new Pole(2, 5), new Pole(1, 4), new Pole(0, 3)};
    private final ThermalModel[] strips = {new ThermalModel(), new ThermalModel(), new ThermalModel()};
    public boolean closed;
    public boolean tripped;

    public BreakerDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, NODES, new int[]{kind.amps.length, kind.curves.length}, new int[]{kind == Kind.MCB ? 1 : 2, 1}, 3);
        this.kind = kind;
    }

    public int amps() {
        return kind.amps[settings[0]];
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (Pole pole : poles)
            pole.connect(this, bridges, 0.001);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        boolean trip = false;
        for (int i = 0; i < 3; i++) {
            poles[i].measure(this, results);
            strips[i].tick(poles[i].current(), amps());
            trip |= strips[i].heat() >= (kind == Kind.MCB && settings[1] == 3 ? K_TRIP_HEAT : TRIP_HEAT) || poles[i].current() >= amps() * kind.multiples[settings[1]];
        }
        if (closed && trip) {
            closed = false;
            tripped = true;
            markChanged();
            play(CEESoundEvents.MCB_TRIP.get(), 1, kind == Kind.MCB ? 0.9f : 0.7f);
        }
        for (Pole pole : poles)
            pole.set(this, closed);
        sync(poles[0].rms(), poles[1].rms(), poles[2].rms());
    }

    @Override
    protected int settingAt(double x, double y) {
        return x > 7.4 ? -1 : y > 7.4 ? 0 : 1;
    }

    @Override
    protected String settingName(int setting) {
        return setting == 0 ? "current" : "curve";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(setting == 0 ? kind.amps[choice] + " A" : kind.curves[choice]);
    }

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        closed = !closed;
        tripped = false;
        markChanged();
        play((closed ? CEESoundEvents.MCB_CLOSE : CEESoundEvents.MCB_TRIP).get(), 1, kind == Kind.MCB ? 0.9f : 0.7f);
    }

    private String rating() {
        return kind == Kind.MCB ? kind.curves[settings[1]] + amps() : amps() + "A " + kind.curves[settings[1]];
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.breaker.setting", amps(), kind.curves[settings[1]], amps() * kind.multiples[settings[1]]);
    }

    @Override
    protected double heatLoss() {
        double loss = 0;
        for (Pole pole : poles)
            loss += pole.rms() * pole.rms() * 0.001;
        return loss;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Closed", closed);
        tag.putBoolean("Tripped", tripped);
        for (int i = 0; i < 3; i++) {
            poles[i].write(tag, "Pole" + i);
            strips[i].write(tag, "Heat" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        closed = tag.getBoolean("Closed");
        tripped = tag.getBoolean("Tripped");
        for (int i = 0; i < 3; i++) {
            poles[i].read(tag, "Pole" + i);
            strips[i].read(tag, "Heat" + i);
        }
    }

    @Override
    public double animationTarget() {
        return closed ? 1 : tripped ? 0.45 : 0;
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("slot", 10, 7.4);
        v.part("lever", 10, 6.5 + 1.8 * v.animation());
        v.text(rating(), 9.8, 10.4, 1.2, kind == Kind.MCB ? 0xff26282b : 0xffe8eaed);
        if (tripped)
            v.part("flag", 5, 9.9);
        v.part("button_gray", 5.2, 8.4);
        v.text(Integer.toString(amps()), 5.2, 8.8, 0.8, 0xffffffff, 0.6);
        v.part("button_yellow", 5.2, 6.4);
        v.text(kind.curves[settings[1]], 5.2, 6.95, 0.9, 0xff26282b, 0.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, tripped ? "tripped" : closed ? "on" : "off",
                tripped ? ChatFormatting.RED : closed ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        System.arraycopy(shown, 0, shownCurrents, 0, 3);
        addCurrents(tooltip, amps());
        addValue(tooltip, "setting", rating());
        addValue(tooltip, "instant", amps() * kind.multiples[settings[1]] + "A");
    }
}