package com.switchgear.device;

import net.minecraft.network.chat.MutableComponent;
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

    /** What sets the big one apart. */
    public enum Size {
        SMALL("inverter", 10_000, 75_000, 0.012, 120, 170, 4.5, PhaseSource.RESISTANCE),
        /** Up to 160 kW with 400 V and 315 kW with 690 V. Its heat sink is outside of the cabinet. */
        BIG("inverter_big", 60_000, 450_000, 0.0015, 500, 450, 2.5, 0.005);

        public final String id;
        /** [J] */
        final double buffer;
        /** [W] */
        final double maxPower;
        /** Part of the power that heats the cabinet, the rest of the loss leaves through the heat sink. */
        final double cabinetLoss;
        /** [A] RMS */
        public final double maxCurrent;
        /** [V] between two inputs. The big one does not run with a single phase. */
        final double minInput;
        /** RPM per tick, 256 in about three or five seconds. */
        final double acceleration;
        /** [Ohm] of an output */
        final double resistance;

        Size(String id, double buffer, double maxPower, double cabinetLoss, double maxCurrent, double minInput, double acceleration, double resistance) {
            this.id = id;
            this.buffer = buffer;
            this.maxPower = maxPower;
            this.cabinetLoss = cabinetLoss;
            this.maxCurrent = maxCurrent;
            this.minInput = minInput;
            this.acceleration = acceleration;
            this.resistance = resistance;
        }
    }

    /** Setting of the big one. */
    public static final int OUTPUT = 2;
    /** [V] between two outputs */
    public static final int[] OUTPUTS = {400, 690};

    public static final int RUN = 0;
    public static final int COM = 4;
    /** Speed of a motor on this converter. */
    public static final int[] SPEEDS = {16, 32, 48, 64, 80, 96, 112, 128, 160, 192, 224, 256};

    /** Part of the energy buffer that it needs to run. */
    private static final double MIN_BUFFER = 0.03;
    private static final double EFFICIENCY = 0.96;
    /** [°C] */
    public static final float MAX_TEMPERATURE = 80;
    private static final double TICK = 0.05;

    public final Size size;
    private final PhaseSource[] sources = new PhaseSource[3];
    private final RMSHolder[] outputs = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final RmsMeter control = new RmsMeter();
    /** Mean square of the input voltages against their star point, added up. */
    private double inputSquare;
    /** Whether all three inputs have a voltage, and not just two of them. */
    private boolean threePhases;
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

    public InverterDevice(PanelAttachmentType type, Size size) {
        super(type, size.id, new String[]{"run", "l3_in", "l2_in", "l1_in", "com", "w", "v", "u"},
                size == Size.BIG ? new int[]{SPEEDS.length, 2, OUTPUTS.length} : new int[]{SPEEDS.length, 2}, size == Size.BIG ? new int[]{7, 0, 0} : new int[]{7, 0}, 6);
        this.size = size;
    }

    /** The comb is too thin for the big one. */
    @Override
    public int combTerminal(int bar) {
        return size == Size.BIG ? -1 : super.combTerminal(bar);
    }

    /** [V] between a phase and the star point, at full speed */
    private double phaseVolts() {
        return size == Size.BIG && settings[OUTPUT] == 1 ? 398 : 230;
    }

    private InWorldNode inner(int index) {
        return new InWorldNode(nodes[0].id() + 1_000_000 + index, nodes[0].sourcePos());
    }

    private double wantedRpm() {
        boolean run = (started || ControlVoltage.isOn(control.get(), 10)) && fault == Fault.NONE;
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
        boolean hold = rpm == 0 && (buffer < size.buffer / 2 || inputVoltage() < size.minInput) || faster && outputCurrent() > size.maxCurrent * 0.85;
        if (!hold)
            rpm += Mth.clamp(wanted - rpm, -size.acceleration, size.acceleration);
        boolean running = Math.abs(rpm) > 1 && buffer > MIN_BUFFER * size.buffer && fault == Fault.NONE;
        if (!running) {
            sources[0] = null;
            return;
        }
        InWorldNode out = inner(1);
        bridges.addInternalNode(out);
        bridges.defaultZeroPotential(out, 100);
        // Voltage follows the frequency, with a boost for low speeds.
        double volts = phaseVolts() * Math.min(1, Math.abs(rpm) / 256 * 0.95 + 0.05);
        double step = RotatingField.degreesPerTick(rpm, samples);
        for (int i = 0; i < 3; i++) {
            sources[i] = new PhaseSource(volts * Math.sqrt(2), angle - i * 120, step, size.resistance);
            bridges.bridge(nodes[LOAD[i]], out, sources[i]);
        }
        angle = (angle + step) % 360;
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        control.add(results.getVoltageAt(nodes[RUN], nodes[COM]));
        double square = 0, lowest = Double.MAX_VALUE;
        for (int phase : LINE) {
            double volts = results.getVoltageAt(nodes[phase], inner(0));
            square += volts * volts;
            lowest = Math.min(lowest, volts * volts);
        }
        // An input without a wire is at the star point.
        threePhases = lowest > square * 0.01;
        inputSquare += (square - inputSquare) * 0.2;
        buffer = Math.min(size.buffer * 1.2, buffer + square / inputResistance * EFFICIENCY * TICK);

        double drawn = measureOutput(results);
        outputPower += (drawn - outputPower) * 0.3;
        // Without input it lasts for two seconds, even if the motor has nothing to do.
        buffer = Math.max(0, buffer - Math.max(inputVoltage() < size.minInput ? size.buffer / 40 : 0, drawn * TICK));

        double wanted = Mth.clamp(outputPower / EFFICIENCY + (size.buffer - buffer), 20, size.maxPower);
        inputResistance = inputVoltage() < size.minInput ? 100_000 : Mth.clamp(inputSquare / wanted, size == Size.BIG ? 0.05 : 0.2, 100_000);

        if (Math.abs(rpm) > 1)
            Harmonics.of(level).emit(results, this, LINE, Math.sqrt(inputSquare / 3) / inputResistance * Harmonics.CONVERTER);
        checkFaults();
        sync(rpm, outputs[0].get(), outputs[1].get(), outputs[2].get(), lineVoltage(), inputVoltage() < size.minInput ? 0 : 1);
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
                double current = (sources[i].volts(s, count) - u) / size.resistance;
                square += current * current / count;
                power += u * current / count;
            }
            outputs[i].add(Math.sqrt(square));
        }
        return power;
    }

    /** What a meter shows between two inputs. */
    private double lineVoltage() {
        return threePhases ? Math.sqrt(inputSquare) : inputVoltage();
    }

    /** Of the DC link. With two inputs it is their voltage, with three phases 1.4 times as much as between two of them. */
    private double inputVoltage() {
        return Math.sqrt(2 * inputSquare);
    }

    private double outputCurrent() {
        return Math.max(outputs[0].get(), Math.max(outputs[1].get(), outputs[2].get()));
    }

    private void checkFaults() {
        Fault now = fault;
        overcurrentTicks = outputCurrent() > size.maxCurrent ? overcurrentTicks + 1 : 0;
        if (overcurrentTicks > 6)
            now = Fault.OVERCURRENT;
        else if (fault == Fault.NONE && temperature > MAX_TEMPERATURE)
            now = Fault.OVERHEAT;
        else if (fault == Fault.NONE && Math.abs(rpm) > 1 && buffer < MIN_BUFFER * size.buffer && inputVoltage() < size.minInput)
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
    protected int settingAt(double x, double y) {
        return y > 8.8 ? 1 : x > 11 && size == Size.BIG ? OUTPUT : x > 7.8 ? 0 : -1;
    }

    @Override
    protected String settingName(int setting) {
        return setting == 0 ? "speed" : setting == OUTPUT ? "output_voltage" : "direction";
    }

    @Override
    protected Component choiceDetail(int setting, int choice) {
        return setting == 0 ? Component.literal(SPEEDS[choice] + " RPM") : null;
    }

    @Override
    protected MutableComponent choiceText(int setting, int choice) {
        return setting == 0 ? Component.literal(hertz(SPEEDS[choice]) + " Hz")
                : setting == OUTPUT ? Component.literal(OUTPUTS[choice] + " V")
                : Component.translatable("switchgear.inverter." + (choice == 0 ? "forward" : "reverse"));
    }

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        started = x > 5.2;
        markChanged();
        play(CEESoundEvents.CONTACT_CLOSE.get(), 0.3f, 1.8f);
        message(player, started ? "inverter.start" : "inverter.stop", started ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private String hertz(double speed) {
        return String.format("%.1f", Math.abs(speed) * 0.15625);
    }

    @Override
    protected Component describeSetting(int setting) {
        if (setting == OUTPUT)
            return Component.translatable("switchgear.inverter.output", OUTPUTS[settings[OUTPUT]]);
        int speed = SPEEDS[settings[0]];
        return Component.translatable("switchgear.inverter.setting", hertz(speed), speed,
                Component.translatable("switchgear.inverter." + (settings[1] == 0 ? "forward" : "reverse")));
    }

    @Override
    protected double heatLoss() {
        return Math.abs(rpm) > 1 ? 10 + Math.max(0, outputPower) * size.cabinetLoss : 0;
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
        double speed = size == Size.BIG ? 9.6 : 10.2;
        v.part("button_gray", speed, 6.8);
        v.text(Integer.toString(SPEEDS[settings[0]]), speed, 7.2, 0.8, 0xffffffff, 0.6);
        if (size == Size.BIG) {
            v.part("button_yellow", 12.3, 6.8);
            v.text(Integer.toString(OUTPUTS[settings[OUTPUT]]), 12.3, 7.2, 0.8, 0xff26282b, 0.6);
        }
        v.part("button_green", 6.5, 6.8, started ? 0.35 : 0, 0);
        v.part("button_red", 4.1, 6.8);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        boolean running = Math.abs(shown[0]) > 1;
        if (fault != Fault.NONE)
            addState(tooltip, "inverter." + fault.name().toLowerCase(Locale.ROOT), ChatFormatting.RED);
        else
            addState(tooltip, running ? "running" : shown[5] < 0.5 ? "no_power" : "ready",
                    running ? ChatFormatting.GREEN : ChatFormatting.GOLD);
        addValue(tooltip, "frequency", hertz(shown[0]) + "Hz (" + Math.round(Math.abs(shown[0])) + " RPM)");
        addValue(tooltip, "input", Math.round(shown[4]) + "V");
        System.arraycopy(shown, 1, shownCurrents, 0, 3);
        addCurrents(tooltip, size.maxCurrent);
        if (fault != Fault.NONE)
            addHint(tooltip, "inverter_hint");
    }
}