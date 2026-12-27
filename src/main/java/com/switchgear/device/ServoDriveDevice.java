package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
import com.switchgear.servo.ServoDevice;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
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

/**
 * Drive for servos, fed with 230 V. The voltage at its control input decides, as it is or as the mean of a PWM signal:
 * for an angle the field of the three phases stands still in that direction, for a speed it rotates.
 */
public class ServoDriveDevice extends PanelDevice {
    /** [V] of the control input at full scale */
    public static final int[] RANGES = {5, 10, 24};
    /** [degrees] and [RPM] at full scale */
    public static final int[] ANGLES = {45, 90, 135, 180};
    public static final int[] SPEEDS = {32, 64, 128, 256};
    public static final int COM = 0;
    public static final int IN = 1;
    public static final int N = 2;
    public static final int L = 3;
    public static final int DIR = 4;
    /** U, V, W */
    public static final int[] OUT = {7, 6, 5};

    private static final int MODE = 0;
    private static final int SCALE = 1;
    private static final int RANGE = 2;
    private static final double MIN_INPUT = 170;
    private static final double MAX_INPUT = 280;
    private static final double MAX_AMPS = 12;
    private static final int OVERLOAD_TICKS = 4;
    private static final double DIR_VOLTAGE = 4;
    /** [V] of a phase */
    private static final double OUTPUT = 100;
    private static final double EFFICIENCY = 0.9;
    /** [ticks] of the mean. PWM may be this slow. */
    private static final int WINDOW = 20;
    /** So long the input has to be steady to be taken at once. */
    private static final int STEADY = 3;

    private final RmsMeter supply = new RmsMeter();
    private final RMSHolder current = new RMSHolder(10);
    private final PhaseSource[] phases = new PhaseSource[3];
    private final double[] samples = new double[WINDOW];
    private int sample;
    private int steady;
    private double angle;
    private double power;
    private int overloadTicks;
    private boolean sourcing;
    public boolean fault;
    /** [degrees] or [RPM] */
    public double setpoint;

    public ServoDriveDevice(PanelAttachmentType type) {
        super(type, "servo_drive", new String[]{"com", "control", "n", "l", "dir", "w", "v", "u"},
                new int[]{2, ANGLES.length, RANGES.length}, new int[]{0, 3, 1}, 5);
    }

    private boolean speedMode() {
        return settings[MODE] == 1;
    }

    private double fullScale() {
        return speedMode() ? SPEEDS[settings[SCALE]] : ANGLES[settings[SCALE]];
    }

    private InWorldNode star() {
        return new InWorldNode(nodes[0].id() + 1_000_000, nodes[0].sourcePos());
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[L], nodes[N], ElectricalProperties.resistor(230 * 230 / (10 + Math.max(0, power) / EFFICIENCY)));
        bridges.bridge(nodes[IN], nodes[COM], ElectricalProperties.resistor(50_000));
        bridges.bridge(nodes[DIR], nodes[COM], ElectricalProperties.resistor(50_000));
        sourcing = !fault && supply.get() > MIN_INPUT && supply.get() < MAX_INPUT;
        if (!sourcing)
            return;
        bridges.addInternalNode(star());
        bridges.defaultZeroPotential(star(), 100);
        double step = 0;
        if (speedMode())
            step = RotatingField.degreesPerTick(setpoint, CEEConfigs.server().simulationConfig.microTicks.get());
        else // a sine is a cosine 90 degrees earlier
            angle = setpoint / ServoDevice.SHAFT_PER_FIELD + 90;
        for (int i = 0; i < 3; i++) {
            phases[i] = new PhaseSource(OUTPUT * Math.sqrt(2), angle - i * 120, step);
            bridges.bridge(nodes[OUT[i]], star(), phases[i]);
        }
        angle = (angle + step) % 360;
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        supply.add(results.getVoltageAt(nodes[L], nodes[N]));
        measureOutput(results);
        double control = mean(results, IN);
        readControl(control, mean(results, DIR) > DIR_VOLTAGE);
        sync(supply.get(), control, setpoint, current.get(), sourcing ? 1 : 0);
    }

    /** [V] against COM within this tick, with its sign */
    private double mean(SimulationResults results, int node) {
        double[] v = results.getVoltages(nodes[node]);
        double[] zero = results.getVoltages(nodes[COM]);
        int count = Math.min(v.length, zero.length);
        double sum = 0;
        for (int s = 0; s < count; s++)
            sum += (v[s] - zero[s]) / count;
        return sum;
    }

    /** A steady voltage counts at once. If it goes up and down, like PWM does, the mean of a second counts. */
    private void readControl(double volts, boolean reversed) {
        double range = RANGES[settings[RANGE]];
        double before = samples[Math.floorMod(sample - 1, WINDOW)];
        samples[sample] = volts;
        sample = (sample + 1) % WINDOW;
        steady = Math.abs(volts - before) < range * 0.004 ? steady + 1 : 0;
        boolean pulsed = pulsed(range);
        double value = 0;
        if (steady >= WINDOW || steady >= STEADY && !pulsed)
            value = volts;
        else if (pulsed && sample == 0)
            for (double v : samples)
                value += v / WINDOW;
        else
            return;
        double wanted = Mth.clamp(value / range, -1, 1) * fullScale() * (reversed ? -1 : 1);
        wanted = speedMode() ? Math.round(wanted / 2) * 2 : Math.round(wanted * 2) / 2d;
        if (wanted != setpoint) {
            setpoint = wanted;
            markChanged();
        }
    }

    /** Whether it turned around more than once within the window. */
    private boolean pulsed(double range) {
        int turns = 0;
        int last = 0;
        for (int i = 1; i < WINDOW; i++) {
            double change = samples[(sample + i) % WINDOW] - samples[(sample + i - 1) % WINDOW];
            if (Math.abs(change) < range * 0.1)
                continue;
            int sign = change > 0 ? 1 : -1;
            if (last != 0 && sign != last)
                turns++;
            last = sign;
        }
        return turns >= 2;
    }

    private void measureOutput(SimulationResults results) {
        double watts = 0;
        double amps = 0;
        if (sourcing) {
            double[] star = results.getVoltages(star());
            for (int i = 0; i < 3; i++) {
                double[] v = results.getVoltages(nodes[OUT[i]]);
                int count = Math.min(v.length, star.length);
                double square = 0;
                for (int s = 0; s < count; s++) {
                    double u = v[s] - star[s];
                    double a = (phases[i].volts(s, count) - u) / PhaseSource.RESISTANCE;
                    watts += u * a / count;
                    square += a * a / count;
                }
                amps = Math.max(amps, Math.sqrt(square));
            }
        }
        current.add(amps);
        power += (watts - power) * 0.3;
        overloadTicks = amps > MAX_AMPS ? overloadTicks + 1 : 0;
        if (overloadTicks > OVERLOAD_TICKS) {
            overloadTicks = 0;
            fault = true;
            markChanged();
            play(CEESoundEvents.MCB_TRIP.get(), 0.5f, 1.6f);
        }
    }

    @Override
    protected double heatLoss() {
        return sourcing ? 5 + Math.max(0, power) * 0.05 : 0;
    }

    @Override
    protected int settingAt(double x, double y) {
        return fault ? -1 : x > 9.4 ? MODE : x > 6.6 ? SCALE : RANGE;
    }

    @Override
    protected String settingName(int setting) {
        return setting == MODE ? "servo_mode" : setting == SCALE ? "servo_scale" : "servo_range";
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return setting == MODE ? Component.translatable("switchgear.servo_drive." + (choice == 1 ? "speed" : "angle"))
                : Component.literal(setting == RANGE ? RANGES[choice] + " V" : speedMode() ? SPEEDS[choice] + " RPM" : ANGLES[choice] + "\u00b0");
    }

    /** Clears a fault. */
    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        fault = false;
        markChanged();
        play(CEESoundEvents.CONTACT_CLOSE.get(), 0.4f, 1.8f);
    }

    private String unit(double value) {
        return speedMode() ? Math.round(value) + " RPM" : number(value) + "\u00b0";
    }

    @Override
    protected Component describeSetting(int setting) {
        return Component.translatable("switchgear.servo_drive.setting", Component.translatable("switchgear.servo_drive." + (speedMode() ? "speed" : "angle")),
                RANGES[settings[RANGE]], unit(fullScale()));
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.put("Supply", supply.write());
        current.write(tag, "Current");
        tag.putDouble("Setpoint", setpoint);
        tag.putDouble("Angle", angle);
        tag.putDouble("Power", power);
        tag.putBoolean("Fault", fault);
    }

    @Override
    protected void load(CompoundTag tag) {
        supply.read(tag.getCompound("Supply"));
        current.read(tag, "Current");
        setpoint = tag.getDouble("Setpoint");
        angle = tag.getDouble("Angle");
        power = tag.getDouble("Power");
        fault = tag.getBoolean("Fault");
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("screen", 8, 9.4);
        boolean on = shown[4] > 0;
        v.text(fault ? "E1 OC" : on ? unit(shown[2]) : "----", 8, 10.1, 1.4, fault ? 0xffff7060 : 0xff8fe8ff, 0.4);
        v.part("button_gray", 11, 6.8);
        v.text(speedMode() ? "n" : "\u00b0", 11, 7.4, 1.1, 0xffffffff, 0.6);
        v.part("button_blue", 8, 6.8);
        v.text(Integer.toString((int) fullScale()), 8, 7.2, 0.8, 0xffffffff, 0.6);
        v.part("button_yellow", 5, 6.8);
        v.text(RANGES[settings[RANGE]] + "V", 5, 7.2, 0.8, 0xff26282b, 0.6);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        boolean on = shown[4] > 0;
        addState(tooltip, fault ? "inverter.overcurrent" : on ? "running" : "no_power", fault ? ChatFormatting.RED : on ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        addValue(tooltip, "input", Math.round(shown[0]) + "V");
        addValue(tooltip, "control", String.format("%.2f / %dV", shown[1], RANGES[settings[RANGE]]));
        addValue(tooltip, "output", unit(shown[2]) + String.format(", %.1fA", shown[3]));
        if (fault)
            addHint(tooltip, "servo_drive_fault");
    }
}
