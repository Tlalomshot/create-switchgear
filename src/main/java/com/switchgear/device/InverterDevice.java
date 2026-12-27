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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * Frequency converter. Rectifies whatever it is fed with, DC, one or three phases, into an energy buffer
 * and makes three phases of any frequency out of it.
 */
public class InverterDevice extends PanelDevice {
    public enum Fault {
        NONE, UNDERVOLTAGE, OVERCURRENT, OVERHEAT
    }

    public static final int RUN = 0;
    public static final int COM = 4;
    /** Speed of a motor on this converter. */
    public static final int[] SPEEDS = {16, 32, 48, 64, 80, 96, 112, 128, 160, 192, 224, 256};

    /** [J] */
    private static final double BUFFER = 10_000;
    private static final double MIN_BUFFER = 300;
    /** [W] */
    private static final double MAX_POWER = 75_000;
    private static final double EFFICIENCY = 0.96;
    /** Part of the power that heats the cabinet, the rest of the loss leaves through the heat sink. */
    private static final double CABINET_LOSS = 0.012;
    /** [°C] */
    public static final float MAX_TEMPERATURE = 80;
    /** [A] RMS */
    public static final double MAX_CURRENT = 120;
    /** [V] between two inputs */
    private static final double MIN_INPUT = 170;
    /** RPM per tick, 256 in about three seconds. */
    private static final double ACCELERATION = 4.5;
    private static final double TICK = 0.05;

    private final PhaseSource[] sources = new PhaseSource[3];
    private final RMSHolder[] outputs = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final RmsMeter control = new RmsMeter();
    /** Mean square of the input voltages against their star point, added up. */
    private double inputSquare;
    private double inputResistance = 1_000_000;
    private double buffer;
    private double outputPower;
    private double angle;
    private int samples = 1;
    private int overcurrentTicks;
    /** Started at the front, in addition to the RUN input. */
    public boolean started;
    public double rpm;
    public Fault fault = Fault.NONE;

    public InverterDevice(PanelAttachmentType type) {
        super(type, "inverter", new String[]{"run", "l3_in", "l2_in", "l1_in", "com", "w", "v", "u"},
                new int[]{SPEEDS.length, 2}, new int[]{7, 0}, 5);
    }

    private InWorldNode inner(int index) {
        return new InWorldNode(nodes[0].id() + 1_000_000 + index, nodes[0].sourcePos());
    }

    private double wantedRpm() {
        boolean run = (started || control.get() >= 10) && fault == Fault.NONE;
        return run ? SPEEDS[settings[0]] * (settings[1] == 0 ? 1 : -1) : 0;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        samples = bridges.microTicks();
        bridges.bridge(nodes[RUN], nodes[COM], ElectricalProperties.resistor(10_000));

        InWorldNode in = inner(0);
        bridges.addInternalNode(in);
        for (int phase : LINE)
            bridges.bridge(nodes[phase], in, ElectricalProperties.resistor(inputResistance));

        double wanted = wantedRpm();
        boolean faster = Math.abs(wanted) > Math.abs(rpm) || wanted * rpm < 0;
        // Waits for the buffer to be charged before the start, and for the current to fall while speeding up.
        boolean hold = rpm == 0 && buffer < BUFFER / 2 || faster && outputCurrent() > MAX_CURRENT * 0.85;
        if (!hold)
            rpm += Mth.clamp(wanted - rpm, -ACCELERATION, ACCELERATION);
        boolean running = Math.abs(rpm) > 1 && buffer > MIN_BUFFER && fault == Fault.NONE;
        if (!running) {
            sources[0] = null;
            return;
        }
        InWorldNode out = inner(1);
        bridges.addInternalNode(out);
        bridges.defaultZeroPotential(out, 100);
        // Voltage follows the frequency, with a boost for low speeds.
        double volts = 230 * Math.min(1, Math.abs(rpm) / 256 * 0.95 + 0.05);
        double step = RotatingField.degreesPerTick(rpm, samples);
        for (int i = 0; i < 3; i++) {
            sources[i] = new PhaseSource(volts * Math.sqrt(2), angle - i * 120, step);
            bridges.bridge(nodes[LOAD[i]], out, sources[i]);
        }
        angle = (angle + step) % 360;
    }

    @Override
    public void postTick(SimulationResults results) {
        measureComb(results);
        control.add(results.getVoltageAt(nodes[RUN], nodes[COM]));
        double square = 0;
        for (int phase : LINE) {
            double volts = results.getVoltageAt(nodes[phase], inner(0));
            square += volts * volts;
        }
        inputSquare += (square - inputSquare) * 0.2;
        buffer = Math.min(BUFFER * 1.2, buffer + square / inputResistance * EFFICIENCY * TICK);

        double drawn = measureOutput(results);
        outputPower += (drawn - outputPower) * 0.3;
        buffer = Math.max(0, buffer - Math.max(0, drawn) * TICK);

        double wanted = Mth.clamp(outputPower / EFFICIENCY + (BUFFER - buffer), 20, MAX_POWER);
        inputResistance = inputVoltage() < MIN_INPUT ? 100_000 : Mth.clamp(inputSquare / wanted, 0.2, 100_000);

        checkFaults();
        sync(rpm, outputs[0].get(), outputs[1].get(), outputs[2].get(), inputVoltage());
    }

    /** @return power given to the motor */
    private double measureOutput(SimulationResults results) {
        if (sources[0] == null) {
            for (RMSHolder output : outputs)
                output.add(0);
            return 0;
        }
        double[] star = results.getVoltages(inner(1));
        double power = 0;
        for (int i = 0; i < 3; i++) {
            double[] volts = results.getVoltages(nodes[LOAD[i]]);
            int count = Math.min(star.length, volts.length);
            double square = 0;
            for (int s = 0; s < count; s++) {
                double u = volts[s] - star[s];
                double current = (sources[i].volts(s, count) - u) / PhaseSource.RESISTANCE;
                square += current * current / count;
                power += u * current / count;
            }
            outputs[i].add(Math.sqrt(square));
        }
        return power;
    }

    /** Between two inputs. Three phases give the voltage of the DC link, 1.4 times the line voltage. */
    private double inputVoltage() {
        return Math.sqrt(2 * inputSquare);
    }

    private double outputCurrent() {
        return Math.max(outputs[0].get(), Math.max(outputs[1].get(), outputs[2].get()));
    }

    private void checkFaults() {
        Fault now = fault;
        overcurrentTicks = outputCurrent() > MAX_CURRENT ? overcurrentTicks + 1 : 0;
        if (overcurrentTicks > 6)
            now = Fault.OVERCURRENT;
        else if (fault == Fault.NONE && temperature > MAX_TEMPERATURE)
            now = Fault.OVERHEAT;
        else if (fault == Fault.NONE && Math.abs(rpm) > 1 && buffer < MIN_BUFFER && inputVoltage() < MIN_INPUT)
            now = Fault.UNDERVOLTAGE;
        else if (fault != Fault.NONE && (fault != Fault.OVERHEAT || temperature < MAX_TEMPERATURE - 15) && !started && control.get() < 10)
            now = Fault.NONE; // switching it off resets it
        if (now == fault)
            return;
        fault = now;
        if (fault != Fault.NONE) {
            rpm = 0;
            play(CEESoundEvents.MCB_TRIP.get(), 0.5f, 1.6f);
        }
        overcurrentTicks = 0;
        markChanged();
    }

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        if (y > 8.8) {
            change(player, 1, 1, true);
        } else if (x > 7.8) {
            change(player, 0, x > 10.2 ? -1 : 1, false);
        } else {
            started = x > 5.2;
            markChanged();
            play(CEESoundEvents.CONTACT_CLOSE.get(), 0.3f, 1.8f);
            message(player, started ? "inverter.start" : "inverter.stop", started ? ChatFormatting.GREEN : ChatFormatting.RED);
        }
    }

    private String hertz(double speed) {
        return String.format("%.1f", Math.abs(speed) * 0.15625);
    }

    @Override
    protected Component describeSetting(int setting) {
        int speed = SPEEDS[settings[0]];
        return Component.translatable("switchgear.inverter.setting", hertz(speed), speed,
                Component.translatable("switchgear.inverter." + (settings[1] == 0 ? "forward" : "reverse")));
    }

    @Override
    protected double heatLoss() {
        return Math.abs(rpm) > 1 ? 10 + Math.max(0, outputPower) * CABINET_LOSS : 0;
    }

    @Override
    protected boolean feelsHeat() {
        return true;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putBoolean("Started", started);
        tag.putInt("Fault", fault.ordinal());
        tag.putDouble("Rpm", rpm);
        tag.putDouble("Buffer", buffer);
        tag.putDouble("InputSquare", inputSquare);
        tag.putDouble("InputResistance", inputResistance);
        tag.putDouble("OutputPower", outputPower);
        tag.putDouble("Angle", angle);
        tag.put("Control", control.write());
        for (int i = 0; i < 3; i++)
            outputs[i].write(tag, "Output" + i);
    }

    @Override
    protected void load(CompoundTag tag) {
        started = tag.getBoolean("Started");
        fault = Fault.values()[Math.min(tag.getInt("Fault"), Fault.values().length - 1)];
        rpm = tag.getDouble("Rpm");
        buffer = tag.getDouble("Buffer");
        inputSquare = tag.getDouble("InputSquare");
        inputResistance = tag.contains("InputResistance") ? tag.getDouble("InputResistance") : 1_000_000;
        outputPower = tag.getDouble("OutputPower");
        angle = tag.getDouble("Angle");
        control.read(tag.getCompound("Control"));
        for (int i = 0; i < 3; i++)
            outputs[i].read(tag, "Output" + i);
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("screen", 8, 9.7);
        String arrow = settings[1] == 0 ? "> " : "< ";
        String text = fault != Fault.NONE ? (fault == Fault.OVERCURRENT ? "E1 OC" : fault == Fault.UNDERVOLTAGE ? "E2 UV" : "E3 OH")
                : Math.abs(shown[0]) > 1 ? arrow + hertz(shown[0]) + " Hz" : arrow + "[" + hertz(SPEEDS[settings[0]]) + "]";
        v.text(text, 8, 10.4, 1.4, fault != Fault.NONE ? 0xffff7060 : 0xff8fe8ff, 0.05);
        v.part("button_gray", 11.4, 6.8);
        v.part("button_gray", 9, 6.8);
        v.text("-", 11.4, 7.4, 1.2, 0xffffffff, 0.5);
        v.text("+", 9, 7.4, 1.2, 0xffffffff, 0.5);
        v.part("button_green", 6.5, 6.8, started ? 0.35 : 0, 0);
        v.part("button_red", 4.1, 6.8);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        boolean running = Math.abs(shown[0]) > 1;
        if (fault != Fault.NONE)
            addState(tooltip, "inverter." + fault.name().toLowerCase(Locale.ROOT), ChatFormatting.RED);
        else
            addState(tooltip, running ? "running" : shown[4] < MIN_INPUT ? "no_power" : "ready",
                    running ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        addValue(tooltip, "frequency", hertz(shown[0]) + "Hz (" + Math.round(Math.abs(shown[0])) + " RPM)");
        addValue(tooltip, "input", Math.round(shown[4]) + "V");
        System.arraycopy(shown, 1, shownCurrents, 0, 3);
        addCurrents(tooltip, MAX_CURRENT);
        if (fault != Fault.NONE)
            addHint(tooltip, "inverter_hint");
    }
}