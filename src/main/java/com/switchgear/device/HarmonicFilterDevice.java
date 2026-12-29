package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Active filter: feeds the opposite of the harmonics into the line, up to its rated current. */
public class HarmonicFilterDevice extends PanelDevice {
    /** [A] of harmonics, enough for the biggest converter */
    public static final double AMPS = 150;
    /** [V] between two phases */
    private static final double MIN_VOLTS = 300;
    /** Of the first five bars, compared with the distortion. The first one is the current that is wanted. */
    private static final double[] ORDERS = {0, 1, 0.7, 0.45, 0.3};
    private static final int HEIGHT = 5;

    private final RmsMeter supply = new RmsMeter();
    public boolean on = true;

    public HarmonicFilterDevice(PanelAttachmentType type) {
        super(type, "harmonic_filter", new String[]{"pe", "l3", "l2", "l1", "pe", "t3", "t2", "t1"}, new int[0], new int[0], 4);
    }

    /** The converters behind it need more than a comb can carry. */
    @Override
    public int combTerminal(int bar) {
        return -1;
    }

    public boolean running() {
        return on && supply.get() >= MIN_VOLTS;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        for (int i = 0; i < 3; i++)
            bridges.bridge(nodes[LINE[i]], nodes[LOAD[i]], ElectricalProperties.resistor(ShuntReactorDevice.THROUGH));
        bridges.bridge(nodes[AUX_TOP], nodes[AUX_BOTTOM], ElectricalProperties.resistor(ShuntReactorDevice.THROUGH));
        bridges.bridge(nodes[LINE[0]], nodes[LINE[1]], ElectricalProperties.resistor(20_000));
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[LINE[0]], nodes[LINE[1]]));
        Harmonics harmonics = Harmonics.of(level);
        if (running())
            harmonics.absorb(results, this, LINE, AMPS);
        Harmonics.Reading line = harmonics.watch(results, this, LINE);
        sync(line.thd(), line.unfiltered(), running() ? line.absorbed() * 100 : 0, supply.get());
    }

    @Override
    protected double heatLoss() {
        return running() ? 20 + 3 * shown[2] : 0;
    }

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        if (y > 8 || x > 7.2)
            return;
        on = x > 4.6;
        markChanged();
        play(CEESoundEvents.CONTACT_CLOSE.get(), 0.3f, 1.8f);
        message(player, on ? "inverter.start" : "inverter.stop", on ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("On", on);
        tag.put("Supply", supply.write());
    }

    @Override
    protected void load(CompoundTag tag) {
        on = !tag.contains("On") || tag.getBoolean("On");
        supply.read(tag.getCompound("Supply"));
    }

    private static String color(double thd) {
        return thd > 8 ? "pixel_red" : thd > 3 ? "pixel_yellow" : "pixel_green";
    }

    @Override
    public void draw(PanelVisuals v) {
        if (shown[3] < 100)
            return;
        v.text(String.format("%.1f%%", shown[0]), 9, 10.35, 1.1, shown[0] > 8 ? 0xffff7060 : shown[0] > 3 ? 0xffffc040 : 0xff5ad16a, 0.45);
        for (int i = 0; i < ORDERS.length; i++) {
            int height = i == 0 ? HEIGHT : (int) Math.min(HEIGHT, Math.ceil(ORDERS[i] * shown[0] / 2.4 - 0.05));
            for (int k = 0; k < height; k++)
                v.part(i == 0 ? "pixel_green" : color(shown[0] * ORDERS[i]), 12.3 - 0.95 * i, 6.95 + 0.48 * k);
        }
        v.part(running() ? "lamp_green" : "lamp_off", 3.9, 4.4);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        boolean powered = shown[3] >= MIN_VOLTS;
        addState(tooltip, !powered ? "no_power" : on ? "running" : "off", powered && on ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        addValue(tooltip, "thd", String.format("%.1f %%", shown[0]));
        addValue(tooltip, "thd_unfiltered", String.format("%.1f %%", shown[1]));
        addValue(tooltip, "load", "%" + Math.round(shown[2]));
    }
}
