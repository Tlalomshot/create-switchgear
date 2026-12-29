package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Raises the motor voltage slowly while S1-S2 is powered, which keeps the starting current low. */
public class SoftStarterDevice extends PanelDevice {
    public static final int S1 = 0;
    public static final int S2 = 4;
    /** [s] */
    public static final int[] RAMPS = {1, 2, 3, 5, 8, 12, 20};
    /** [%] of the supply voltage */
    public static final int[] START_VOLTAGES = {30, 40, 50, 60};
    /** [A] for good. Three and a half times as much is fine for the longest start. */
    public static final int AMPS = 100;
    public static final int BIG_AMPS = 500;
    private static final double TRIP_HEAT = 1.3 * 1.3;
    private static final double RESET_HEAT = 0.8;
    private static final double MAX_RESISTANCE = 200;

    public final Pole[] poles = {new Pole(LINE[0], LOAD[0]), new Pole(LINE[1], LOAD[1]), new Pole(LINE[2], LOAD[2])};
    private final RmsMeter control = new RmsMeter();
    private final ThermalModel[] strips = {new ThermalModel(4000, 12), new ThermalModel(4000, 12), new ThermalModel(4000, 12)};
    public final boolean big;
    public final int amps;
    /** [Ohm] of the contacts that take over at full voltage */
    private final double bypass;
    /** Stays until the signal at S1 is gone and the thyristors are cooler. */
    public boolean overload;
    private double resistance = 10;
    /** 0 = off, 1 = full voltage. */
    public double progress;

    public SoftStarterDevice(PanelAttachmentType type, boolean big) {
        super(type, big ? "soft_starter_big" : "soft_starter", new String[]{"s1", "l3", "l2", "l1", "s2", "t3", "t2", "t1"},
                new int[]{RAMPS.length, START_VOLTAGES.length}, new int[]{2, 1}, 4);
        this.big = big;
        amps = big ? BIG_AMPS : AMPS;
        bypass = big ? 0.0003 : 0.002;
    }

    /** The comb is too thin for the big one. */
    @Override
    public int combTerminal(int bar) {
        return big ? -1 : super.combTerminal(bar);
    }

    public double heat() {
        return Math.max(strips[0].heat(), Math.max(strips[1].heat(), strips[2].heat()));
    }

    public void coolDown() {
        for (ThermalModel strip : strips)
            strip.coolDown();
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[S1], nodes[S2], ElectricalProperties.resistor(20_000));
        for (Pole pole : poles)
            pole.connect(this, bridges, resistance);
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        control.add(results.getVoltageAt(nodes[S1], nodes[S2]));
        boolean signal = control.get() >= 18;
        if (!overload && heat() >= TRIP_HEAT) {
            overload = true;
            progress = 0;
            markChanged();
            play(CEESoundEvents.MCB_TRIP.get(), 0.7f, 1.2f);
        } else if (overload && !signal && heat() < RESET_HEAT) {
            overload = false;
            markChanged();
        }
        boolean run = signal && !overload;
        double before = progress;
        double step = 1d / (RAMPS[settings[0]] * 20);
        progress = Mth.clamp(progress + (run ? step : -2 * step), 0, 1);
        if (before == 0 != (progress == 0) || before == 1 != (progress == 1)) {
            markChanged();
            play((progress > 0 ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.5f, 1.2f);
        }

        for (int i = 0; i < 3; i++) {
            poles[i].measure(this, results);
            strips[i].tick(poles[i].current(), amps);
        }
        adjust(lineVoltage(results, LINE), lineVoltage(results, LOAD));
        for (Pole pole : poles)
            pole.set(this, progress > 0);
        if (progress > 0 && progress < 1)
            Harmonics.of(level).emit(results, this, LINE, poles[0].rms() * Harmonics.THYRISTORS);
        sync(poles[0].rms(), poles[1].rms(), poles[2].rms(), progress * 100);
    }

    private double lineVoltage(SimulationResults results, int[] row) {
        double a = volts(results, row[0], row[1]);
        double b = volts(results, row[1], row[2]);
        double c = volts(results, row[2], row[0]);
        return Math.sqrt(a * a + b * b + c * c);
    }

    /** Estimates the load from the last tick and picks the resistance that leaves the wanted voltage for it. */
    private void adjust(double supply, double load) {
        if (progress == 1) {
            resistance = bypass;
            return;
        }
        double start = START_VOLTAGES[settings[1]] / 100d;
        double wanted = Mth.lerp(progress, start, 0.995);
        double share = supply < 1 || progress == 0 ? 0.5 : Mth.clamp(load / supply, 0.001, 0.9999);
        double impedance = resistance * share / (1 - share);
        resistance = Mth.clamp(impedance * (1 / wanted - 1), bypass, MAX_RESISTANCE);
        if (progress == 0)
            resistance = 10;
    }

    @Override
    protected int settingAt(double x, double y) {
        return x < 6.4 ? 1 : 0;
    }

    @Override
    protected String settingName(int setting) {
        return setting == 0 ? "ramp" : "start_voltage";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return Component.literal(setting == 0 ? RAMPS[choice] + " s" : "%" + START_VOLTAGES[choice]);
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.soft_starter.setting", RAMPS[settings[0]], START_VOLTAGES[settings[1]]);
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putDouble("Progress", progress);
        tag.putDouble("Resistance", resistance);
        tag.putBoolean("Overload", overload);
        for (int i = 0; i < 3; i++)
            strips[i].write(tag, "Heat" + i);
        tag.put("Control", control.write());
        for (int i = 0; i < 3; i++)
            poles[i].write(tag, "Pole" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        progress = tag.getDouble("Progress");
        resistance = tag.contains("Resistance") ? tag.getDouble("Resistance") : 10;
        overload = tag.getBoolean("Overload");
        for (int i = 0; i < 3; i++)
            strips[i].read(tag, "Heat" + i);
        control.read(tag.getCompound("Control"));
        for (int i = 0; i < 3; i++)
            poles[i].read(tag, "Pole" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("dial", 9.7, 7, 0, -135 + 270d * settings[0] / (RAMPS.length - 1));
        v.text(RAMPS[settings[0]] + "s", 10, 10.6, 1.3, 0xff26282b);
        v.part(overload ? "lamp_red" : progress > 0 && progress < 1 ? "lamp_yellow" : "lamp_off", 7, 9.8);
        v.part(progress == 1 ? "lamp_green" : "lamp_off", 4.8, 9.8);
        v.part("button_blue", 5, 7);
        v.text("%" + START_VOLTAGES[settings[1]], 5, 7.45, 0.9, 0xffffffff, 0.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        String state = overload ? "soft_starter.overload" : progress == 0 ? "off" : progress == 1 ? "running" : "ramp";
        addState(tooltip, state, overload ? ChatFormatting.RED : progress == 0 ? ChatFormatting.GOLD : progress == 1 ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
        addValue(tooltip, "ramp", "%" + Math.round(shown[3]));
        System.arraycopy(shown, 0, shownCurrents, 0, 3);
        addCurrents(tooltip, amps);
        if (overload)
            addHint(tooltip, "soft_starter_hint");
    }
}