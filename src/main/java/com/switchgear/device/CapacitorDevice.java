package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.device.ElectricalDevice;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllSoundEvents;
import com.switchgear.thermal.ThermalModel;
import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
        SMALL("capacitor_2_5kvar", 2_500), MEDIUM("capacitor_5kvar", 5_000), BIG("capacitor_10kvar", 10_000),
        /** With a reactor in front, so that harmonics do not get in. */
        SMALL_DETUNED("capacitor_2_5kvar_detuned", 2_500), MEDIUM_DETUNED("capacitor_5kvar_detuned", 5_000), BIG_DETUNED("capacitor_10kvar_detuned", 10_000);

        public final String id;
        /** At 400 V and 50 Hz. */
        public final int vars;

        Kind(String id, int vars) {
            this.id = id;
            this.vars = vars;
        }

        public boolean detuned() {
            return id.endsWith("detuned");
        }
    }

    /** What its current grows by for every percent of distortion, and how warm it may get. It bursts at about 3 % and more. */
    private static final double STRAIN = 0.25;
    private static final double BURST = 1.3 * 1.3;

    /** L1, L2, L3 */
    public static final int[] PHASES = {1, 0, 3};
    public static final int PE = 2;

    public final Kind kind;
    private final RotatingField field = new RotatingField();
    private final ReactiveLoad load = new ReactiveLoad(12, 0.9955);
    private final RMSHolder volts = new RMSHolder(10);
    private final ThermalModel can = new ThermalModel(1200, 12);
    public boolean burst;

    public CapacitorDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, new String[]{"l2", "l1", "pe", "l3"}, new int[0], new int[0], 3);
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

    public double heat() {
        return can.heat();
    }

    private double siemens() {
        if (burst)
            return 0;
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
        Harmonics harmonics = Harmonics.of(level);
        if (!kind.detuned() && amps > 0.1)
            harmonics.resonate(results, this, PHASES, kind.vars);
        double thd = harmonics.watch(results, this, PHASES).thd();
        double load = amps / (kind.vars / (3 * 230d));
        can.tick(kind.detuned() ? load : load * Math.hypot(1, STRAIN * thd), 1);
        if (!burst && can.heat() > BURST * 0.75 && level.getGameTime() % 10 == 0)
            ElectricalDevice.showOverheatingParticles(level, pos);
        if (!burst && can.heat() > BURST && CEEConfigs.server().componentDamage.get()) {
            burst = true;
            markChanged();
            play(CEESoundEvents.SHORT_ARC.get(), 1, 0.7f);
            play(SoundEvents.GENERIC_EXPLODE.value(), 0.5f, 1.6f);
        }
        sync(volts.get(), amps, thd);
    }

    /** New foil for a burst one. */
    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        if (!burst)
            return;
        if (!AllItems.COPPER_SHEET.isIn(stack)) {
            message(player, "capacitor.burst", ChatFormatting.RED);
            return;
        }
        burst = false;
        can.coolDown();
        if (!player.isCreative())
            stack.shrink(1);
        markChanged();
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 1, 1);
        message(player, "capacitor.repaired", ChatFormatting.GREEN);
    }

    /** Taking it out does not repair it. */
    @Override
    public List<ItemStack> getDrops() {
        return burst ? List.of(AllItems.COPPER_SHEET.asStack()) : super.getDrops();
    }

    @Override
    protected void save(CompoundTag tag) {
        volts.write(tag, "Volts");
        tag.putBoolean("Burst", burst);
        can.write(tag, "Heat");
    }

    @Override
    protected void load(CompoundTag tag) {
        volts.read(tag, "Volts");
        burst = tag.getBoolean("Burst");
        can.read(tag, "Heat");
    }

    @Override
    public void draw(PanelVisuals v) {
        double x = 5;
        v.text(number(kind.vars / 1000d), x, 10.6, 1.3, 0xff26282b);
        v.part(burst ? "lamp_red" : shown[1] > 0.1 ? "lamp_green" : "lamp_off", x, 6.4);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        if (burst) {
            addState(tooltip, "capacitor.burst", ChatFormatting.RED);
            addHint(tooltip, "capacitor_hint");
            return;
        }
        addValue(tooltip, "voltage", Math.round(shown[0]) + "V");
        addValue(tooltip, "current", String.format("%.1fA", shown[1]));
        addValue(tooltip, "reactive_power", String.format("-%.2f kVAr", 3 * shown[0] * shown[1] / 1000));
        if (shown[2] >= 0.1)
            addValue(tooltip, "thd", String.format("%.1f %%", shown[2]));
        if (shown[2] > 3 && !kind.detuned())
            addHint(tooltip, "thd_hint");
    }
}