package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Miniature circuit breakers with one, two and four poles. The one with three is a BreakerDevice. All poles trip together. */
public class McbDevice extends PanelDevice {
    public enum Kind {
        /** As wide as a third of a panel. */
        ONE("mcb_1p", new String[]{"l", "l_out"}, new int[][]{{0, 1}}, 4),
        TWO("mcb_2p", new String[]{"n", "l", "n_out", "l_out"}, new int[][]{{1, 3}, {0, 2}}, 6),
        FOUR("mcb_4p", new String[]{"n", "l3", "l2", "l1", "n_out", "t3", "t2", "t1"}, new int[][]{{3, 7}, {2, 6}, {1, 5}, {0, 4}}, 12);

        public final String id;
        private final String[] nodeNames;
        private final int[][] poles;
        /** [pixels] of the housing. In the model it begins at x = 2. */
        private final int width;

        Kind(String id, String[] nodeNames, int[][] poles, int width) {
            this.id = id;
            this.nodeNames = nodeNames;
            this.poles = poles;
            this.width = width;
        }

        public int poles() {
            return poles.length;
        }
    }

    public static final int[] AMPS = {6, 10, 16, 20, 25, 32, 40, 50, 63};
    public static final String[] CURVES = {"B", "C", "D", "K"};
    /** Trips at once above this multiple of the rated current. */
    public static final int[] MULTIPLES = {5, 10, 20, 12};
    /** By heat, in multiples of the rated current. K is made for motors: it bears their start, but no overload. */
    private static final double[] OVERLOAD = {1.3, 1.3, 1.3, 1.15};

    public final Kind kind;
    public final Pole[] poles;
    private final ThermalModel[] strips;
    public boolean closed;
    public boolean tripped;

    public McbDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, kind.nodeNames, new int[]{AMPS.length, CURVES.length}, new int[]{2, 1}, kind.poles());
        this.kind = kind;
        poles = new Pole[kind.poles()];
        strips = new ThermalModel[kind.poles()];
        for (int i = 0; i < poles.length; i++) {
            poles[i] = new Pole(kind.poles[i][0], kind.poles[i][1]);
            strips[i] = new ThermalModel();
        }
    }

    public int amps() {
        return AMPS[settings[0]];
    }

    private int instant() {
        return amps() * MULTIPLES[settings[1]];
    }

    /** Three single ones next to each other take L1, L2 and L3 from the comb. */
    @Override
    public int combTerminal(int bar) {
        if (kind != Kind.ONE)
            return super.combTerminal(bar);
        int own = slot == ElectricalPanelSlot.THIRD_LEFT ? 0 : slot == ElectricalPanelSlot.THIRD_CENTERED ? 1 : 2;
        return bar == own ? 0 : -1;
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
        double limit = OVERLOAD[settings[1]];
        boolean trip = false;
        double[] readings = new double[poles.length];
        for (int i = 0; i < poles.length; i++) {
            poles[i].measure(this, results);
            strips[i].tick(poles[i].current(), amps());
            trip |= strips[i].heat() >= limit * limit || poles[i].current() >= instant();
            readings[i] = poles[i].rms();
        }
        if (closed && trip) {
            closed = false;
            tripped = true;
            markChanged();
            play(CEESoundEvents.MCB_TRIP.get(), 1, 1);
        }
        for (Pole pole : poles)
            pole.set(this, closed);
        sync(readings);
    }

    private double middle() {
        return 2 + kind.width / 2d;
    }

    @Override
    protected int settingAt(double x, double y) {
        return y > 9.4 ? 0 : y < 6.3 ? 1 : -1;
    }

    @Override
    protected String settingName(int setting) {
        return setting == 0 ? "current" : "curve";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(setting == 0 ? AMPS[choice] + " A" : CURVES[choice]);
    }

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        closed = !closed;
        tripped = false;
        markChanged();
        play((closed ? CEESoundEvents.MCB_CLOSE : CEESoundEvents.MCB_TRIP).get(), 1, 1);
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.breaker.setting", amps(), CURVES[settings[1]], instant());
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
        for (int i = 0; i < poles.length; i++) {
            poles[i].write(tag, "Pole" + i);
            strips[i].write(tag, "Heat" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        closed = tag.getBoolean("Closed");
        tripped = tag.getBoolean("Tripped");
        for (int i = 0; i < poles.length; i++) {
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
        double pitch = (double) kind.width / poles.length;
        for (int i = 0; i < poles.length; i++)
            v.part("lever", 2 + pitch * (i + 0.5), 7.2 + 1.5 * v.animation());
        v.part("button_gray", middle(), 10.3);
        v.text(Integer.toString(amps()), middle(), 10.75, 0.9, tripped ? 0xffff7060 : 0xffffffff, 0.6);
        v.part("button_yellow", middle(), 5.6);
        v.text(CURVES[settings[1]], middle(), 6.1, 0.9, 0xff26282b, 0.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, tripped ? "tripped" : closed ? "on" : "off",
                tripped ? ChatFormatting.RED : closed ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        StringBuilder currents = new StringBuilder();
        boolean high = false;
        for (int i = 0; i < poles.length; i++) {
            currents.append(i == 0 ? "" : " / ").append(String.format("%.1f", shown[i]));
            high |= shown[i] > amps();
        }
        addLine(tooltip, "current", Component.literal(currents + " A").withStyle(high ? ChatFormatting.RED : ChatFormatting.AQUA));
        addValue(tooltip, "setting", CURVES[settings[1]] + amps());
        addValue(tooltip, "instant", instant() + "A");
        addHint(tooltip, "mcb_hint");
    }
}
