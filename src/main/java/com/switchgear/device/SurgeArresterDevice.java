package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.List;

/**
 * Leads overvoltage on the phases and the neutral to earth: its resistance falls until the voltage behind the impedance
 * of the supply is down at the limit. If the supply gives way to nothing, the current trips a breaker. Every surge wears it down.
 */
public class SurgeArresterDevice extends PanelDevice {
    private static final int[] LINES = {3, 2, 1, 0};
    private static final int EARTH = 4;
    /** [V] between two phases */
    public static final int[] NETS = {400, 690};
    /** [V] RMS between a phase and earth. For 690 V that is 719 V between two phases, below what the devices can stand. */
    public static final double[] LIMITS = {265, 415};
    private static final double LOWEST = 0.25;
    private static final double FIRST = 1;
    private static final double RELEASED = 1_000;
    private static final double BLOCKING = 2_000_000;
    /** From so many samples per tick on they show the RMS voltage. */
    private static final int ENOUGH = 4;

    private final double[] resistance = new double[LINES.length];
    /** 0 = new, 1 = used up and disconnected. */
    public float wear;
    private boolean earthed;
    private boolean threePhases;
    private int ticks;

    public SurgeArresterDevice(PanelAttachmentType type) {
        super(type, "surge_arrester", new String[]{"n", "l3", "l2", "l1", "pe", "pe", "pe", "pe"}, new int[]{NETS.length}, new int[]{1}, 4);
        Arrays.fill(resistance, BLOCKING);
    }

    public boolean dead() {
        return wear >= 1;
    }

    private double limit() {
        return LIMITS[settings[0]];
    }

    /** This is what it is made for. */
    @Override
    protected boolean hasInsulation() {
        return false;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (int i = EARTH + 1; i < nodes.length; i++)
            bridges.bridge(nodes[EARTH], nodes[i], ElectricalProperties.resistor(0.001));
        if (!dead())
            for (int i = 0; i < LINES.length; i++)
                bridges.bridge(nodes[LINES[i]], nodes[EARTH], ElectricalProperties.resistor(resistance[i]));
        if (ticks++ % 20 == 0) {
            earthed = false;
            for (int i = EARTH; i < nodes.length; i++)
                earthed |= isWired(bridges, i);
            threePhases = isWired(bridges, LINES[0]) && isWired(bridges, LINES[1]) && isWired(bridges, LINES[2]);
        }
    }

    private boolean isWired(BridgeCollector bridges, int node) {
        return bridges.getSD().hasNode(nodes[node]) && !bridges.getSD().getConnections(nodes[node]).isEmpty();
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double[] volts = measure(results);
        double highest = 0;
        boolean conducts = false;
        for (int i = 0; i < LINES.length && !dead(); i++) {
            highest = Math.max(highest, volts[i]);
            if (resistance[i] < BLOCKING) {
                wear = (float) Math.min(1, wear + volts[i] / resistance[i] * 2e-5);
                double change = Mth.clamp(Math.pow(limit() / Math.max(1, volts[i]), 1.2), 0.3, 3);
                // The surge is over, or almost.
                if (volts[i] < limit() * 0.985)
                    change = Math.max(change, 1.12);
                resistance[i] = Math.max(LOWEST, resistance[i] * change);
                if (resistance[i] > RELEASED)
                    resistance[i] = BLOCKING;
            } else if (volts[i] > limit()) {
                resistance[i] = FIRST;
                play(CEESoundEvents.SHORT_ARC.get(), 0.6f, 1.4f);
            }
            conducts |= resistance[i] < BLOCKING;
        }
        if (dead() && resistance[0] != Double.MAX_VALUE) {
            Arrays.fill(resistance, Double.MAX_VALUE);
            markChanged();
            play(CEESoundEvents.MCB_TRIP.get(), 0.8f, 0.7f);
        }
        sync(wear * 100, highest, conducts && !dead() ? 1 : 0, earthed ? 1 : 0);
    }

    /** [V] RMS of every line against earth. With few samples per tick this is the least that it can be. */
    private double[] measure(SimulationResults results) {
        double[] earth = results.getVoltages(nodes[EARTH]);
        double[] squares = new double[LINES.length];
        double phases = 0;
        int count = 0;
        for (int i = 0; i < LINES.length; i++) {
            double[] v = results.getVoltages(nodes[LINES[i]]);
            count = Math.min(v.length, earth.length);
            for (int s = 0; s < count; s++)
                squares[i] += (v[s] - earth[s]) * (v[s] - earth[s]) / count;
            if (i < 3)
                phases += squares[i] / 3;
        }
        double[] volts = new double[LINES.length];
        for (int i = 0; i < LINES.length; i++)
            // At any moment, the squares of three phases together are those of their RMS voltage. A single one may be at its peak.
            volts[i] = Math.sqrt(count >= ENOUGH ? squares[i] : i < 3 && threePhases ? phases : squares[i] / 2);
        return volts;
    }

    @Override
    protected int settingAt(double x, double y) {
        return y > 8.8 ? 0 : -1;
    }

    @Override
    protected String settingName(int setting) {
        return "net_voltage";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(NETS[choice] + " V");
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.surge_arrester.setting", NETS[settings[0]], (int) limit());
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putFloat("Wear", wear);
    }

    @Override
    protected void load(CompoundTag tag) {
        wear = tag.getFloat("Wear");
        if (dead())
            Arrays.fill(resistance, Double.MAX_VALUE);
    }

    @Override
    public List<net.minecraft.world.item.ItemStack> getDrops() {
        return dead() ? List.of() : super.getDrops();
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("button_gray", 8, 9.7);
        v.text(Integer.toString(NETS[settings[0]]), 8, 10.1, 0.8, 0xffffffff, 0.6);
        for (int i = 0; i < 4; i++)
            v.part(dead() ? "window_red" : "window_green", 11.5 - i * 2.35, 7.4);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        boolean conducts = shown[2] > 0;
        addState(tooltip, dead() ? "used_up" : shown[3] == 0 ? "not_earthed" : conducts ? "leads_surge" : "ready",
                dead() || shown[3] == 0 ? ChatFormatting.RED : conducts ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        addValue(tooltip, "voltage", Math.round(shown[1]) + " / " + Math.round(limit()) + "V");
        addValue(tooltip, "arrester_wear", "%" + Math.round(shown[0]));
        if (!dead() && shown[3] == 0)
            addHint(tooltip, "arrester_earth_hint");
    }
}
