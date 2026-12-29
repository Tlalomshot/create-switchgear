package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.device.ElectricalDevice;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllSoundEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Three grids of iron for the rotor of a slip ring motor. Made for starting, not for staying in the circuit. */
public class RotorResistorDevice extends PanelDevice {
    /** [Ohm] of every phase */
    public static final double[] OHMS = {0.1, 0.2, 0.3, 0.5, 0.8, 1, 1.5, 2, 3, 4, 5, 8};
    /** [°C] */
    private static final double AMBIENT = 25;
    public static final double GLOWING = 200;
    public static final double MELTING = 600;
    /** [J/K] and [W/K] of all three grids. The start of 110 kW makes them about 200 degrees hotter, and 15 kW are fine for good. */
    private static final double CAPACITY = 2500;
    private static final double COOLING = 30;
    /** The rest leaves through the grille to the outside. */
    private static final double CABINET = 0.02;

    private final RMSHolder[] currents = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    public double heat = AMBIENT;
    public boolean melted;
    private double watts;

    public RotorResistorDevice(PanelAttachmentType type) {
        super(type, "rotor_resistor", new String[]{"pe", "ring_m", "ring_l", "ring_k", "pe", "rm_out", "rl_out", "rk_out"}, new int[]{OHMS.length}, new int[]{4}, 4);
    }

    public double ohms() {
        return OHMS[settings[0]];
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        for (int i = 0; i < 3 && !melted; i++)
            bridges.bridge(nodes[LINE[i]], nodes[LOAD[i]], ElectricalProperties.resistor(ohms()));
        bridges.bridge(nodes[AUX_TOP], nodes[AUX_BOTTOM], ElectricalProperties.resistor(0.0005));
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double power = 0;
        for (int i = 0; i < 3; i++) {
            double[] in = results.getVoltages(nodes[LINE[i]]), out = results.getVoltages(nodes[LOAD[i]]);
            int count = Math.min(in.length, out.length);
            double square = 0;
            for (int s = 0; s < count && !melted; s++)
                square += (in[s] - out[s]) * (in[s] - out[s]) / count;
            power += square / ohms();
            currents[i].add(Math.sqrt(square) / ohms());
        }
        watts += (power - watts) * 0.2;
        heat += (power - (heat - AMBIENT) * COOLING) / CAPACITY / 20;
        if (!melted && heat > MELTING * 0.7 && level.getGameTime() % 8 == 0)
            ElectricalDevice.showOverheatingParticles(level, pos);
        if (!melted && heat > MELTING && CEEConfigs.server().componentDamage.get()) {
            melted = true;
            markChanged();
            play(CEESoundEvents.SHORT_ARC.get(), 1, 0.6f);
        }
        sync(currents[0].get(), currents[1].get(), currents[2].get(), heat);
    }

    @Override
    protected double heatLoss() {
        return Math.max(0, (heat - AMBIENT) * COOLING) * CABINET;
    }

    @Override
    protected int settingAt(double x, double y) {
        return y < 5.6 && x > 4 && x < 12 ? 0 : -1;
    }

    @Override
    protected String settingName(int setting) {
        return "rotor_resistor";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(number(OHMS[choice]) + " \u03a9");
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.rotor_resistor.setting", number(ohms()));
    }

    /** New iron for a melted grid. */
    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        if (!melted)
            return;
        if (!AllItems.IRON_SHEET.isIn(stack)) {
            message(player, "rotor_resistor.melted", ChatFormatting.RED);
            return;
        }
        melted = false;
        heat = AMBIENT;
        if (!player.isCreative())
            stack.shrink(1);
        markChanged();
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 1, 1);
        message(player, "rotor_resistor.repaired", ChatFormatting.GREEN);
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putDouble("Heat", heat);
        tag.putBoolean("Melted", melted);
        for (int i = 0; i < 3; i++)
            currents[i].write(tag, "Current" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        heat = tag.contains("Heat") ? tag.getDouble("Heat") : AMBIENT;
        melted = tag.getBoolean("Melted");
        for (int i = 0; i < 3; i++)
            currents[i].read(tag, "Current" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        if (!melted && shown[3] > GLOWING)
            for (int i = 0; i < 3; i++)
                v.part(shown[3] > (GLOWING + MELTING) / 2 ? "grid_hot" : "grid_warm", 11.6 - 3.6 * i, 8.8);
        v.part("button_yellow", 8, 4.6);
        v.text(number(ohms()) + "\u03a9", 8, 5, 0.8, 0xff26282b, 0.6);
        v.part(melted ? "lamp_red" : shown[3] > GLOWING ? "lamp_yellow" : "lamp_off", 11.6, 4.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        if (melted) {
            addState(tooltip, "rotor_resistor.melted", ChatFormatting.RED);
            addHint(tooltip, "rotor_resistor_hint");
            return;
        }
        addValue(tooltip, "setting", number(ohms()) + " \u03a9");
        System.arraycopy(shown, 0, shownCurrents, 0, 3);
        addCurrents(tooltip, Double.MAX_VALUE);
        addValue(tooltip, "temperature", Math.round(shown[3]) + " \u00b0C");
    }
}
