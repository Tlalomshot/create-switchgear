package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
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
import java.util.Locale;

/** Timer relay for 24 to 240 V. It starts when voltage appears between A1 and A2. */
public class TimeRelayDevice extends PanelDevice {
    public enum Mode {
        /** Closes after the time. */
        ON_DELAY,
        /** Stays closed for the time after the voltage is gone. */
        OFF_DELAY,
        /** Closes at once, opens after the time. */
        PULSE,
        /** Opens and closes with the time. */
        FLASH
    }

    private static final String[] MODE_SIGNS = {"ON", "OFF", "1x", "~"};
    public static final int A1 = 0;
    public static final int A2 = 4;
    /** [ticks] */
    public static final int[] TIMES = {10, 20, 40, 60, 100, 160, 200, 300, 400, 600, 1200, 2400};

    private final RmsMeter supply = new RmsMeter();
    /** 15-18 closes, 25-26 opens when the output is on. 13-14 follows the supply at once. */
    public final Pole[] contacts = {new Pole(3, 7), new Pole(2, 6), new Pole(1, 5)};
    private int timer;
    public boolean powered;
    public boolean output;

    public TimeRelayDevice(PanelAttachmentType type) {
        super(type, "time_relay", new String[]{"a1", "13", "25", "15", "a2", "14", "26", "18"},
                new int[]{TIMES.length, Mode.values().length}, new int[]{4, 0}, 1);
    }

    public Mode mode() {
        return Mode.values()[settings[1]];
    }

    private int time() {
        return TIMES[settings[0]];
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[A1], nodes[A2], ElectricalProperties.resistor(20_000));
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[A1], nodes[A2]));
        boolean on = ControlVoltage.isOn(supply.get());
        if (on != powered) {
            powered = on;
            timer = 0;
            markChanged();
        } else if (timer < Integer.MAX_VALUE) {
            timer++;
        }

        boolean result = switch (mode()) {
            case ON_DELAY -> powered && timer >= time();
            case OFF_DELAY -> powered || output && timer < time();
            case PULSE -> powered && timer < time();
            case FLASH -> powered && timer / time() % 2 == 0;
        };
        if (result != output) {
            output = result;
            markChanged();
            play((output ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.4f, 1.6f);
        }
        for (Pole contact : contacts)
            contact.measure(this, results);
        contacts[0].set(this, output);
        contacts[1].set(this, !output);
        contacts[2].set(this, powered);
        sync(supply.get());
    }

    @Override
    protected int settingAt(double x, double y) {
        return x < 6.4 ? 1 : 0;
    }

    @Override
    protected String settingName(int setting) {
        return setting == 0 ? "time" : "mode";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return setting == 0 ? Component.literal(number(TIMES[choice] / 20d) + " s")
                : Component.literal(MODE_SIGNS[choice]);
    }

    @Override
    protected Component choiceDetail(int setting, int choice) {
        return setting == 1 ? modeName(Mode.values()[choice]) : null;
    }

    private static Component modeName(Mode mode) {
        return Component.translatable("switchgear.timer." + mode.name().toLowerCase(Locale.ROOT));
    }

    private Component modeName() {
        return modeName(mode());
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.timer.setting", modeName(), number(time() / 20d));
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Powered", powered);
        tag.putBoolean("Output", output);
        tag.putInt("Timer", timer);
        tag.put("Supply", supply.write());
        for (int i = 0; i < 3; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        powered = tag.getBoolean("Powered");
        output = tag.getBoolean("Output");
        timer = tag.getInt("Timer");
        supply.read(tag.getCompound("Supply"));
        for (int i = 0; i < 3; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("dial", 9.7, 7, 0, -135 + 270d * settings[0] / (TIMES.length - 1));
        v.text(number(time() / 20d) + "s", 10, 10.6, 1.3, 0xff26282b);
        v.part(powered ? "lamp_green" : "lamp_off", 6, 9.8);
        v.part(output ? "lamp_red" : "lamp_off", 4, 9.8);
        v.part("button_blue", 5, 7);
        v.text(MODE_SIGNS[settings[1]], 5, 7.45, 0.9, 0xffffffff, 0.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, powered ? "running" : "no_power", powered ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        if (ControlVoltage.isTooHigh(shown[0]))
            addLine(tooltip, "supply", ControlVoltage.warning());
        addLine(tooltip, "mode", modeName().copy().withStyle(ChatFormatting.AQUA));
        addValue(tooltip, "time", number(time() / 20d) + "s");
        AuxRelayDevice.addContact(tooltip, "contact_15", output);
        AuxRelayDevice.addContact(tooltip, "contact_25", !output);
        AuxRelayDevice.addContact(tooltip, "contact_13", powered);
    }
}