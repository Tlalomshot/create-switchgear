package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.Locale;

/** Watches a supply with 400 or 690 V. The contact 11-14 is closed only while all three phases are fine. */
public class PhaseRelayDevice extends PanelDevice {
    public enum Fault {
        NO_POWER, PHASE_LOSS, UNDERVOLTAGE, OVERVOLTAGE, SEQUENCE, OK
    }

    private static final int[] PHASES = {3, 2, 1};
    /** [V] between two phases */
    public static final int[] NETS = {400, 690};
    private static final double LOWEST = 0.85;
    private static final double HIGHEST = 1.15;
    private static final int FAULT_TICKS = 10;
    private static final int RECOVERY_TICKS = 40;

    private final RotatingField field = new RotatingField();
    private final RMSHolder[] phases = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    /** 11-14 and 21-22. */
    public final Pole[] contacts = {new Pole(0, 4), new Pole(7, 6)};
    private Fault seen = Fault.NO_POWER;
    private int seenTicks;
    public Fault fault = Fault.NO_POWER;

    public PhaseRelayDevice(PanelAttachmentType type) {
        super(type, "phase_relay", new String[]{"11", "l3", "l2", "l1", "14", "n_opt", "22", "21"}, new int[]{NETS.length}, new int[]{0}, 4);
    }

    private InWorldNode star() {
        return new InWorldNode(nodes[0].id() + 1_000_000, nodes[0].sourcePos());
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        InWorldNode star = star();
        bridges.addInternalNode(star);
        for (int phase : PHASES)
            bridges.bridge(nodes[phase], star, ElectricalProperties.resistor(200_000));
        bridges.bridge(nodes[5], star, ElectricalProperties.resistor(200_000));
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double[] star = results.getVoltages(star());
        double[][] v = new double[3][];
        for (int i = 0; i < 3; i++) {
            v[i] = results.getVoltages(nodes[PHASES[i]]).clone();
            double sum = 0;
            for (int s = 0; s < v[i].length; s++) {
                v[i][s] -= star[s];
                sum += v[i][s] * v[i][s];
            }
            phases[i].add(v[i].length == 0 ? 0 : Math.sqrt(sum / v[i].length));
        }
        field.add(v[0], v[1], v[2]);

        Fault now = judge();
        seenTicks = now == seen ? seenTicks + 1 : 0;
        seen = now;
        if (now != fault && seenTicks >= (now == Fault.OK ? RECOVERY_TICKS : FAULT_TICKS)) {
            boolean contactMoves = now == Fault.OK || fault == Fault.OK;
            fault = now;
            markChanged();
            if (contactMoves)
                play((fault == Fault.OK ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.4f, 1.5f);
        }
        for (Pole contact : contacts)
            contact.measure(this, results);
        contacts[0].set(this, fault == Fault.OK);
        contacts[1].set(this, fault != Fault.OK);
        sync(phases[0].get(), phases[1].get(), phases[2].get(), field.rpm());
    }

    private Fault judge() {
        double min = Math.min(phases[0].get(), Math.min(phases[1].get(), phases[2].get()));
        double max = Math.max(phases[0].get(), Math.max(phases[1].get(), phases[2].get()));
        if (max < 20)
            return Fault.NO_POWER;
        double nominal = NETS[settings[0]] / Math.sqrt(3);
        if (min < max * 0.7 || !field.rotates())
            return Fault.PHASE_LOSS;
        if (min < nominal * LOWEST)
            return Fault.UNDERVOLTAGE;
        if (max > nominal * HIGHEST)
            return Fault.OVERVOLTAGE;
        return field.rpm() > 0 ? Fault.OK : Fault.SEQUENCE;
    }

    @Override
    protected int settingAt(double x, double y) {
        return 0;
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
        int net = NETS[settings[0]];
        return Component.translatable("switchgear.phase_relay.setting", net, Math.round(net * LOWEST), Math.round(net * HIGHEST));
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putInt("Fault", fault.ordinal());
        for (int i = 0; i < 3; i++)
            phases[i].write(tag, "Phase" + i);
        for (int i = 0; i < 2; i++)
            contacts[i].write(tag, "Contact" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        fault = Fault.values()[Math.min(tag.getInt("Fault"), Fault.values().length - 1)];
        for (int i = 0; i < 3; i++)
            phases[i].read(tag, "Phase" + i);
        for (int i = 0; i < 2; i++)
            contacts[i].read(tag, "Contact" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        String[] lamps = {"lamp_red", "lamp_yellow", "lamp_blue"};
        for (int i = 0; i < 3; i++)
            v.part(shown[i] > 50 ? lamps[i] : "lamp_off", 11.4 - i * 2.2, 8.3);
        v.part(fault == Fault.OK ? "window_green" : fault == Fault.NO_POWER ? "lamp_off" : "window_red", 4.2, 8.3);
        v.part("button_gray", 8, 6);
        v.text(Integer.toString(NETS[settings[0]]), 8, 6.4, 0.8, 0xffffffff, 0.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, "phase." + fault.name().toLowerCase(Locale.ROOT), fault == Fault.OK ? ChatFormatting.GREEN : ChatFormatting.RED);
        addValue(tooltip, "voltage", String.format("%d / %d / %dV, %d V", Math.round(shown[0]), Math.round(shown[1]), Math.round(shown[2]), NETS[settings[0]]));
        AuxRelayDevice.addContact(tooltip, "contact_11", fault == Fault.OK);
        AuxRelayDevice.addContact(tooltip, "contact_21", fault != Fault.OK);
        if (fault == Fault.PHASE_LOSS && !RotatingField.showsRealAc())
            addHint(tooltip, "real_ac_hint");
    }
}