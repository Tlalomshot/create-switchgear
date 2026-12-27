package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Switches the fan of a cabinet. 11-14 closes above the set temperature and opens five degrees below it. */
public class ThermostatDevice extends PanelDevice {
    public static final int[] TEMPERATURES = {30, 35, 40, 45, 50, 55, 60, 70};
    private static final int HYSTERESIS = 5;

    public final Pole[] contacts = {new Pole(1, 3), new Pole(0, 2)};
    public boolean hot;

    public ThermostatDevice(PanelAttachmentType type) {
        super(type, "thermostat", new String[]{"21", "11", "22", "14"}, new int[]{TEMPERATURES.length}, new int[]{2}, 0);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        float now = Cabinets.of(level).temperature(pos);
        boolean wanted = now >= TEMPERATURES[settings[0]] - (hot ? HYSTERESIS : 0);
        if (wanted != hot) {
            hot = wanted;
            markChanged();
            play((hot ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.4f, 1.6f);
        }
        for (Pole contact : contacts)
            contact.measure(this, results);
        contacts[0].set(this, hot);
        contacts[1].set(this, !hot);
        sync();
    }

    @Override
    protected boolean feelsHeat() {
        return true;
    }

    @Override
    protected int settingAt(double x, double y) {
        return 0;
    }

    @Override
    protected String settingName(int setting) {
        return "temperature";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(TEMPERATURES[choice] + " \u00b0C");
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.thermostat.setting", TEMPERATURES[settings[0]]);
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Hot", hot);
        for (int i = 0; i < 2; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        hot = tag.getBoolean("Hot");
        for (int i = 0; i < 2; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        // Drawn in the right half, like the housing.
        double x = 5;
        v.part("dial", x, 7, 0, -135 + 270d * settings[0] / (TEMPERATURES.length - 1));
        v.text(TEMPERATURES[settings[0]] + "\u00b0C", x, 10.6, 1.2, 0xff26282b);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addValue(tooltip, "threshold", TEMPERATURES[settings[0]] + " \u00b0C");
        AuxRelayDevice.addContact(tooltip, "contact_11", hot);
        AuxRelayDevice.addContact(tooltip, "contact_21", !hot);
    }
}