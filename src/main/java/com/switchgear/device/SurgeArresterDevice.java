package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Leads overvoltage on the phases and the neutral to earth. Every surge wears it down. */
public class SurgeArresterDevice extends PanelDevice {
    private static final int[] LINES = {3, 2, 1, 0};
    private static final int EARTH = 4;
    /** [V] */
    public static final double PROTECTION = 600;
    private static final double RELEASE = 400;
    private static final double CONDUCTING = 0.5;
    private static final double BLOCKING = 2_000_000;

    private final boolean[] conducting = new boolean[LINES.length];
    /** 0 = new, 1 = used up and disconnected. */
    public float wear;

    public SurgeArresterDevice(PanelAttachmentType type) {
        super(type, "surge_arrester", new String[]{"n", "l3", "l2", "l1", "pe", "pe", "pe", "pe"}, new int[0], new int[0], 1);
    }

    public boolean dead() {
        return wear >= 1;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (int i = EARTH + 1; i < nodes.length; i++)
            bridges.bridge(nodes[EARTH], nodes[i], ElectricalProperties.resistor(0.001));
        if (!dead())
            for (int i = 0; i < LINES.length; i++)
                bridges.bridge(nodes[LINES[i]], nodes[EARTH], ElectricalProperties.resistor(conducting[i] ? CONDUCTING : BLOCKING));
    }

    @Override
    public void postTick(SimulationResults results) {
        measureComb(results);
        double highest = 0;
        for (int i = 0; i < LINES.length && !dead(); i++) {
            double volts = volts(results, LINES[i], EARTH);
            highest = Math.max(highest, volts);
            if (conducting[i]) {
                double current = volts / CONDUCTING;
                wear = (float) Math.min(1, wear + current * 2e-5);
                // Lets go to see whether the surge is over.
                conducting[i] = false;
            } else if (volts > PROTECTION) {
                conducting[i] = true;
                play(CEESoundEvents.SHORT_ARC.get(), 0.6f, 1.4f);
            }
            if (dead()) {
                markChanged();
                play(CEESoundEvents.MCB_TRIP.get(), 0.8f, 0.7f);
            }
        }
        sync(wear * 100);
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putFloat("Wear", wear);
    }

    @Override
    protected void load(CompoundTag tag) {
        wear = tag.getFloat("Wear");
    }

    @Override
    public List<net.minecraft.world.item.ItemStack> getDrops() {
        return dead() ? List.of() : super.getDrops();
    }

    @Override
    public void draw(PanelVisuals v) {
        v.text("600V", 8, 10.4, 1.2, 0xff26282b);
        for (int i = 0; i < 4; i++)
            v.part(dead() ? "window_red" : "window_green", 11.5 - i * 2.35, 7.4);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, dead() ? "used_up" : "ready", dead() ? ChatFormatting.RED : ChatFormatting.GREEN);
        addValue(tooltip, "wear", "%" + Math.round(shown[0]));
    }
}