package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Switches up to three capacitor banks. The current of L1 flows through it, and the load is taken as symmetrical.
 * It learns the size of every step when it switches it.
 */
public class PowerFactorRelayDevice extends PanelDevice {
    /** [%] */
    public static final int[] TARGETS = {90, 95, 98};
    private static final int INTERVAL = 50;
    private static final double SHUNT = 0.001;
    /** Upper row L1, L2, L3, C, lower row the output of L1 and the steps. */
    public static final int C = 0;
    public static final int L1 = 3;
    public static final int T1 = 7;
    public static final int[] STEPS = {6, 5, 4};

    private final ThreePhaseMeter meter = new ThreePhaseMeter();
    public final Pole[] contacts = {new Pole(C, STEPS[0]), new Pole(C, STEPS[1]), new Pole(C, STEPS[2])};
    public final boolean[] on = new boolean[3];
    private final double[] learned = new double[3];
    private int timer;
    private int lastStep = -1;
    private double before;

    public PowerFactorRelayDevice(PanelAttachmentType type) {
        super(type, "power_factor_relay", new String[]{"c", "l3", "l2", "l1", "step_3", "step_2", "step_1", "t1"}, new int[]{TARGETS.length}, new int[]{1}, 2);
    }

    private InWorldNode star() {
        return new InWorldNode(nodes[0].id() + 1_000_000, nodes[0].sourcePos());
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        InWorldNode star = star();
        bridges.addInternalNode(star);
        for (int phase : LINE)
            bridges.bridge(nodes[phase], star, ElectricalProperties.resistor(200_000));
        bridges.bridge(nodes[L1], nodes[T1], ElectricalProperties.resistor(SHUNT));
        for (Pole contact : contacts)
            contact.connect(this, bridges, 0.005);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double[] star = results.getVoltages(star());
        double[] out = results.getVoltages(nodes[T1]);
        double[][] v = new double[3][];
        double[][] a = new double[3][];
        for (int i = 0; i < 3; i++) {
            v[i] = results.getVoltages(nodes[LINE[i]]).clone();
            int count = Math.min(v[i].length, Math.min(star.length, out.length));
            a[i] = new double[count];
            for (int s = 0; s < count; s++) {
                if (i == 0)
                    a[0][s] = (v[0][s] - out[s]) / SHUNT;
                v[i][s] -= star[s];
            }
        }
        meter.add(v, a);
        double watts = 3 * meter.watts();
        double vars = 3 * meter.vars();
        if (++timer >= INTERVAL) {
            timer = 0;
            regulate(watts, vars);
        }
        for (int i = 0; i < 3; i++) {
            contacts[i].measure(this, results);
            contacts[i].set(this, on[i]);
        }
        sync(watts, vars);
    }

    private void regulate(double watts, double vars) {
        if (lastStep >= 0 && Math.abs(before - vars) > 100)
            learned[lastStep] = Math.abs(before - vars);
        lastStep = -1;
        double allowed = Math.abs(watts) * Math.tan(Math.acos(TARGETS[settings[0]] / 100d));
        if (meter.volts(0) < 100) {
            for (int i = 0; i < 3; i++)
                if (on[i])
                    turn(i, false, vars);
        } else if (vars > Math.max(allowed, 200)) {
            // The biggest known step that does not overshoot, or one that was never tried.
            int best = -1;
            for (int i = 0; i < 3; i++)
                if (!on[i] && learned[i] * 0.6 < vars && (best < 0 || learned[i] > learned[best] && learned[best] > 0))
                    best = i;
            if (best >= 0)
                turn(best, true, vars);
        } else if (vars < -200) {
            int best = -1;
            for (int i = 0; i < 3; i++)
                if (on[i] && learned[i] * 0.6 < -vars && (best < 0 || learned[i] > learned[best]))
                    best = i;
            if (best >= 0)
                turn(best, false, vars);
        }
    }

    private void turn(int step, boolean closed, double vars) {
        on[step] = closed;
        lastStep = step;
        before = vars;
        markChanged();
        play((closed ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.4f, 1.5f);
    }

    @Override
    protected int settingAt(double x, double y) {
        return 0;
    }

    @Override
    protected String settingName(int setting) {
        return "power_factor";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal("0." + TARGETS[choice]);
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.power_factor_relay.setting", "0." + TARGETS[settings[0]]);
    }

    @Override
    protected void save(CompoundTag tag) {
        for (int i = 0; i < 3; i++) {
            tag.putBoolean("On" + i, on[i]);
            tag.putDouble("Learned" + i, learned[i]);
            contacts[i].write(tag, "Contact" + i);
        }
    }

    @Override
    protected void load(CompoundTag tag) {
        for (int i = 0; i < 3; i++) {
            on[i] = tag.getBoolean("On" + i);
            learned[i] = tag.getDouble("Learned" + i);
            contacts[i].read(tag, "Contact" + i);
        }
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("screen", 8, 9.4);
        v.part("button_gray", 12.7, 6.9);
        v.text(Integer.toString(TARGETS[settings[0]]), 12.7, 7.35, 0.9, 0xffffffff, 0.6);
        v.text(String.format("cos %.2f", ThreePhaseMeter.powerFactor(shown[0], shown[1])), 8, 10.1, 1.4, 0xff8fe8ff, 0.4);
        for (int i = 0; i < 3; i++) {
            v.part(on[i] ? "lamp_green" : "lamp_off", 10.5 - 2.5 * i, 6.9);
            v.text(Integer.toString(i + 1), 10.5 - 2.5 * i, 6, 0.9, 0xffe9e9e9);
        }
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addValue(tooltip, "power", String.format("%.2f kW", shown[0] / 1000));
        addValue(tooltip, "reactive_power", String.format("%.2f kVAr", shown[1] / 1000));
        double factor = ThreePhaseMeter.powerFactor(shown[0], shown[1]);
        addLine(tooltip, "power_factor", Component.literal(String.format("%.2f / 0.%d", factor, TARGETS[settings[0]]))
                .withStyle(factor * 100 >= TARGETS[settings[0]] - 0.5 ? ChatFormatting.GREEN : ChatFormatting.GOLD));
    }
}