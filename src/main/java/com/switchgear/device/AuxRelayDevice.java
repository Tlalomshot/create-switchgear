package com.switchgear.device;

import com.switchgear.contactor.ContactorCoil;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Control relay with two normally open and one normally closed contact, used for sealing and interlocks. */
public class AuxRelayDevice extends PanelDevice {
    public static final int A1 = 0;
    public static final int A2 = 4;

    private final int coilVolts;
    private final ContactorCoil coil;
    public final Pole[] contacts = {new Pole(3, 7), new Pole(2, 6), new Pole(1, 5)};
    public boolean pulled;

    public AuxRelayDevice(PanelAttachmentType type, String id, int coilVolts) {
        super(type, id, new String[]{"a1", "31", "23", "13", "a2", "32", "24", "14"}, new int[0], new int[0], 1);
        this.coilVolts = coilVolts;
        this.coil = new ContactorCoil(coilVolts);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[A1], nodes[A2], ElectricalProperties.resistor(coilVolts * coilVolts / 2d)); // 2 W
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        coil.tick(results.getVoltageAt(nodes[A1], nodes[A2]));
        boolean pull = coil.energized() && (coilVolts > 24 || !ControlVoltage.isTooHigh(coil.voltage()));
        if (pull != pulled) {
            pulled = pull;
            markChanged();
            play((pulled ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.4f, 1.5f);
        }
        for (int i = 0; i < 3; i++) {
            contacts[i].measure(this, results);
            contacts[i].set(this, pulled ^ i == 2);
        }
        sync(coil.voltage());
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Pulled", pulled);
        tag.put("Coil", coil.write());
        for (int i = 0; i < 3; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        pulled = tag.getBoolean("Pulled");
        coil.read(tag.getCompound("Coil"));
        for (int i = 0; i < 3; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.text(coilVolts + "V", 9.5, 10.6, 1.3, 0xff26282b);
        v.part(pulled ? "lamp_green" : "lamp_off", 4.8, 9.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, pulled ? "pulled" : "released", pulled ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        if (coilVolts == 24 && ControlVoltage.isTooHigh(shown[0]))
            addLine(tooltip, "supply", ControlVoltage.warning());
        addValue(tooltip, "coil", number(Math.round(shown[0] * 10) / 10d) + "V");
        addContact(tooltip, "contact_13", pulled);
        addContact(tooltip, "contact_23", pulled);
        addContact(tooltip, "contact_31", !pulled);
    }

    static void addContact(List<Component> tooltip, String key, boolean closed) {
        addLine(tooltip, key, Component.translatable("switchgear.goggles.state." + (closed ? "closed" : "open"))
                .withStyle(closed ? ChatFormatting.GREEN : ChatFormatting.GOLD));
    }
}