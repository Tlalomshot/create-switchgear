package com.switchgear.device;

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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.Locale;

/**
 * Uninterruptible power supply. The load always runs from the battery, and the input charges it, so nothing happens
 * at the output when the input fails. The voltage of the input can be chosen, that of the output depends on the item.
 */
public class UpsDevice extends PanelDevice {
    public enum Kind {
        V12("ups_12v", 12, 240), V24("ups_24v", 24, 480), V36("ups_36v", 36, 720), V48("ups_48v", 48, 960),
        V120("ups_120v", 120, 1500), V230("ups_230v", 230, 3000), V400("ups_400v", 400, 10_000);

        public final String id;
        public final int volts;
        public final int watts;

        Kind(String id, int volts, int watts) {
            this.id = id;
            this.volts = volts;
            this.watts = watts;
        }

        public boolean isAc() {
            return volts >= 120;
        }

        public boolean threePhase() {
            return this == V400;
        }

        /** [J] Two minutes at full load. */
        public double capacity() {
            return watts * 120d;
        }

        private String[] nodeNames() {
            return threePhase() ? new String[]{"ups_n", "l3_in", "l2_in", "l1_in", "n_out", "t3", "t2", "t1"}
                    : new String[]{"ups_n", "l3_in", "l2_in", "l1_in", isAc() ? "n_out" : "minus", "14", "11", isAc() ? "l_out" : "plus"};
        }
    }

    public enum State {
        OFF, EMPTY, ONLINE, BATTERY, OVERLOAD, OVERHEAT
    }

    /** The last one is between two of three phases. */
    public static final int[] INPUTS = {12, 24, 36, 48, 120, 230, 400};
    private static final int THREE_PHASE_INPUT = 6;
    public static final int N_IN = 0;
    public static final int N_OUT = 4;
    /** The output, or T1 to T3. */
    public static final int[] OUT = {7, 6, 5};
    /** Closed while it runs from the battery. The one for three phases has no terminals left for it. */
    public static final int ALARM_1 = 6;
    public static final int ALARM_2 = 5;

    private static final double EFFICIENCY = 0.92;
    /** Part of the losses that heats the cabinet, the rest leaves through the fan of the UPS. */
    private static final double CABINET_LOSS = 0.012;
    private static final double MAX_INPUT_AMPS = 150;
    private static final float MAX_TEMPERATURE = 75;
    private static final int OVERLOAD_TICKS = 20;
    private static final int SHORT_TICKS = 4;
    private static final int PAUSE_TICKS = 100;
    private static final double HERTZ_PER_RPM = 0.15625;
    private static final double TICK = 0.05;

    public final Kind kind;
    private final Pole alarm = new Pole(ALARM_1, ALARM_2);
    private final PhaseSource[] phases = new PhaseSource[3];
    private final RMSHolder[] inputs = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final RMSHolder current = new RMSHolder(5);
    private double inputSquare;
    private double inputResistance = 1_000_000;
    private boolean sourcing;
    private double angle;
    private final RMSHolder outputVolts = new RMSHolder(10);
    private double output;
    private double power;
    private int overloadTicks;
    private int pause;
    /** [J] */
    public double charge;
    public boolean inputGood;
    public State state = State.EMPTY;

    public UpsDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, kind.nodeNames(), new int[]{INPUTS.length, 2, 101}, new int[]{5, 1, 0}, 5);
        this.kind = kind;
    }

    private InWorldNode star() {
        return new InWorldNode(nodes[0].id() + 1_000_000, nodes[0].sourcePos());
    }

    private boolean threePhaseInput() {
        return settings[0] == THREE_PHASE_INPUT;
    }

    /** Of one phase. About one percent less voltage at full load. */
    private double resistance() {
        double volts = kind.threePhase() ? kind.volts / Math.sqrt(3) : kind.volts;
        return 0.01 * volts * volts / (kind.watts / (kind.threePhase() ? 3d : 1));
    }

    private double ratedAmps() {
        return kind.threePhase() ? kind.watts / (Math.sqrt(3) * kind.volts) : (double) kind.watts / kind.volts;
    }

    // ---- simulation

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        if (threePhaseInput()) {
            bridges.addInternalNode(star());
            for (int phase : LINE)
                bridges.bridge(nodes[phase], star(), ElectricalProperties.resistor(inputResistance));
        } else {
            bridges.bridge(nodes[LINE[0]], nodes[N_IN], ElectricalProperties.resistor(inputResistance));
        }
        if (!kind.threePhase())
            alarm.connect(this, bridges, 0.005);
        // As in a real one, the neutral goes straight through.
        if (kind.isAc() && INPUTS[settings[0]] >= 120)
            bridges.bridge(nodes[N_IN], nodes[N_OUT], ElectricalProperties.resistor(0.002));

        sourcing = state == State.ONLINE || state == State.BATTERY;
        if (!sourcing)
            return;
        bridges.defaultZeroPotential(nodes[N_OUT], 100);
        if (!kind.isAc()) {
            bridges.bridge(nodes[OUT[0]], nodes[N_OUT], new DcSource(kind.volts, resistance()));
            return;
        }
        double step = RotatingField.degreesPerTick(50 / HERTZ_PER_RPM, CEEConfigs.server().simulationConfig.microTicks.get());
        double amplitude = Math.sqrt(2) * kind.volts / (kind.threePhase() ? Math.sqrt(3) : 1);
        for (int i = 0; i < (kind.threePhase() ? 3 : 1); i++) {
            phases[i] = new PhaseSource(amplitude, angle - i * 120, step, resistance());
            bridges.bridge(nodes[OUT[i]], nodes[N_OUT], phases[i]);
        }
        angle = (angle + step) % 360;
    }

    @Override
    public void postTick(SimulationResults results) {
        measureComb(results);
        double received = measureInput(results);
        double drawn = sourcing ? measureOutput(results) : 0;
        if (!sourcing) {
            output = 0;
            outputVolts.add(0);
            current.add(0);
        }
        power += (drawn - power) * 0.15;
        charge = Mth.clamp(charge + (received * EFFICIENCY - Math.max(0, drawn)) * TICK, 0, kind.capacity());
        settings[2] = (int) (100 * charge / kind.capacity());

        double missing = kind.capacity() - charge;
        double wanted = Mth.clamp(power / EFFICIENCY + Math.min(missing, kind.watts * 0.5), 1, kind.watts * 1.7);
        int branches = threePhaseInput() ? 3 : 1;
        double volts = Math.sqrt(inputSquare / branches);
        inputResistance = !inputGood ? 1_000_000 : Mth.clamp(inputSquare / wanted, volts / MAX_INPUT_AMPS, 1_000_000);

        updateState();
        if (!kind.threePhase()) {
            alarm.measure(this, results);
            alarm.set(this, state == State.BATTERY);
        }
        sync(inputVolts(), output, current.get(), power, 100 * charge / kind.capacity());
    }

    /** @return [W] */
    private double measureInput(SimulationResults results) {
        int branches = threePhaseInput() ? 3 : 1;
        double[] zero = results.getVoltages(threePhaseInput() ? star() : nodes[N_IN]);
        double sum = 0;
        double lowest = Double.MAX_VALUE;
        for (int i = 0; i < branches; i++) {
            double[] v = results.getVoltages(nodes[LINE[i]]);
            int count = Math.min(v.length, zero.length);
            double square = 0;
            for (int s = 0; s < count; s++)
                square += (v[s] - zero[s]) * (v[s] - zero[s]) / count;
            inputs[i].add(Math.sqrt(square));
            lowest = Math.min(lowest, inputs[i].get());
            sum += square;
        }
        inputSquare += (sum - inputSquare) * 0.2;
        double nominal = INPUTS[settings[0]] / (threePhaseInput() ? Math.sqrt(3) : 1);
        double highest = 0;
        for (int i = 0; i < branches; i++)
            highest = Math.max(highest, inputs[i].get());
        inputGood = lowest > nominal * 0.8 && highest < nominal * 1.25;
        return sum / inputResistance;
    }

    private double inputVolts() {
        double sum = 0;
        for (int i = 0; i < (threePhaseInput() ? 3 : 1); i++)
            sum += inputs[i].get();
        return threePhaseInput() ? sum / Math.sqrt(3) : sum;
    }

    /** @return [W] */
    private double measureOutput(SimulationResults results) {
        double[] zero = results.getVoltages(nodes[N_OUT]);
        double watts = 0;
        double amps = 0;
        double square = 0;
        int branches = kind.threePhase() ? 3 : 1;
        for (int i = 0; i < branches; i++) {
            double[] v = results.getVoltages(nodes[OUT[i]]);
            int count = Math.min(v.length, zero.length);
            double currents = 0;
            for (int s = 0; s < count; s++) {
                double u = v[s] - zero[s];
                double source = kind.isAc() ? phases[i].volts(s, count) : kind.volts;
                double a = (source - u) / resistance();
                watts += u * a / count;
                currents += a * a / count;
                square += u * u / count / branches;
            }
            amps = Math.max(amps, Math.sqrt(currents));
        }
        current.add(amps);
        // One sample per tick says little about a sine, so this is an average over several.
        outputVolts.add(Math.sqrt(square));
        output = outputVolts.get() * (kind.threePhase() ? Math.sqrt(3) : 1);
        return watts;
    }

    private void updateState() {
        double amps = current.get();
        overloadTicks = sourcing && amps > 1.2 * ratedAmps() ? overloadTicks + (amps > 4 * ratedAmps() ? OVERLOAD_TICKS / SHORT_TICKS : 1) : 0;
        State next = state;
        State running = inputGood ? State.ONLINE : State.BATTERY;
        if (settings[1] == 0) {
            next = State.OFF;
        } else if (temperature > (state == State.OVERHEAT ? MAX_TEMPERATURE - 15 : MAX_TEMPERATURE)) {
            next = State.OVERHEAT;
        } else if (state == State.OVERLOAD) {
            if (--pause <= 0)
                next = running;
        } else if (overloadTicks > OVERLOAD_TICKS) {
            next = State.OVERLOAD;
            pause = PAUSE_TICKS;
        } else if (charge <= 0) {
            next = State.EMPTY;
        } else if (state != State.EMPTY || inputGood && charge > kind.capacity() * 0.02) {
            next = running;
        }
        if (next == state)
            return;
        state = next;
        overloadTicks = 0;
        markChanged();
        play((state == State.BATTERY ? CEESoundEvents.CONTACT_OPEN : CEESoundEvents.CONTACT_CLOSE).get(), 0.4f, 1.8f);
    }

    @Override
    protected double heatLoss() {
        return sourcing ? 2 + Math.max(0, power) * CABINET_LOSS : 0;
    }

    @Override
    protected boolean feelsHeat() {
        return true;
    }

    // ---- interaction

    @Override
    protected void onClick(Player player, ItemStack stack, double x, double y) {
        if (x > 7.5) {
            change(player, 0, player.isShiftKeyDown() ? -1 : 1, true);
        } else {
            change(player, 1, 1, true);
            markChanged();
        }
    }

    private String inputName() {
        return threePhaseInput() ? "400 V 3~" : INPUTS[settings[0]] + " V";
    }

    @Override
    protected Component describeSetting(int setting) {
        return setting == 0 ? Component.translatable("switchgear.ups.input", inputName())
                : Component.translatable("switchgear.ups." + (settings[1] == 1 ? "on" : "off")).withStyle(settings[1] == 1 ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    /** The battery keeps its charge on the item. */
    @Override
    public void onInserted(ItemStack stack, Player player, InteractionHand hand, BlockHitResult hitResult) {
        super.onInserted(stack, player, hand, hitResult);
        charge = kind.capacity() * settings[2] / 100;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putInt("State", state.ordinal());
        tag.putDouble("Charge", charge);
        tag.putDouble("InputSquare", inputSquare);
        tag.putDouble("InputResistance", inputResistance);
        tag.putDouble("Power", power);
        tag.putDouble("Angle", angle);
        tag.putInt("Pause", pause);
        tag.putBoolean("InputGood", inputGood);
        for (int i = 0; i < 3; i++)
            inputs[i].write(tag, "Input" + i);
        current.write(tag, "Current");
        outputVolts.write(tag, "OutputVolts");
        alarm.write(tag, "Alarm");
    }

    @Override
    protected void load(CompoundTag tag) {
        state = State.values()[Mth.clamp(tag.getInt("State"), 0, State.values().length - 1)];
        charge = tag.getDouble("Charge");
        inputSquare = tag.getDouble("InputSquare");
        inputResistance = tag.contains("InputResistance") ? tag.getDouble("InputResistance") : 1_000_000;
        power = tag.getDouble("Power");
        angle = tag.getDouble("Angle");
        pause = tag.getInt("Pause");
        inputGood = tag.getBoolean("InputGood");
        for (int i = 0; i < 3; i++)
            inputs[i].read(tag, "Input" + i);
        current.read(tag, "Current");
        outputVolts.read(tag, "OutputVolts");
        alarm.read(tag, "Alarm");
    }

    // ---- looks

    @Override
    public void draw(PanelVisuals v) {
        v.part("screen", 8, 9.4);
        boolean running = state == State.ONLINE || state == State.BATTERY;
        v.text("%" + Math.round(shown[4]), 8, 10.1, 1.4, state == State.BATTERY ? 0xffffc040 : running ? 0xff8fe8ff : 0xffff7060, 0.4);
        v.part("button_gray", 10.5, 6.8);
        v.text(settings[0] == THREE_PHASE_INPUT ? "3~" : Integer.toString(INPUTS[settings[0]]), 10.5, 7.2, 0.8, 0xffffffff, 0.6);
        v.part(state == State.ONLINE ? "lamp_green" : state == State.BATTERY ? "lamp_yellow" : state == State.OFF || state == State.EMPTY ? "lamp_off" : "lamp_red", 7.9, 6.8);
        v.part("button_green", 5.2, 6.8, settings[1] == 1 ? 0.35 : 0, 0);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        addState(tooltip, "ups." + state.name().toLowerCase(Locale.ROOT), state == State.ONLINE ? ChatFormatting.GREEN
                : state == State.BATTERY ? ChatFormatting.YELLOW : state == State.OFF || state == State.EMPTY ? ChatFormatting.GOLD : ChatFormatting.RED);
        String left = state == State.BATTERY && shown[3] > 1 ? " (" + Math.round(kind.capacity() * shown[4] / 100 / shown[3]) + " s)" : "";
        addValue(tooltip, "charge", "%" + Math.round(shown[4]) + left);
        addValue(tooltip, "output", Math.round(shown[1]) + "V " + (kind.isAc() ? "AC" : "DC") + ", " + String.format("%.1fA", shown[2]));
        addLine(tooltip, "input", Component.literal(Math.round(shown[0]) + "V / " + inputName())
                .withStyle(inputGood ? ChatFormatting.AQUA : shown[0] > 5 ? ChatFormatting.RED : ChatFormatting.GOLD));
        addValue(tooltip, "power", Math.round(shown[3]) + " / " + kind.watts + "W");
        if (!inputGood && shown[0] > 5)
            addHint(tooltip, "ups_input_hint");
    }
}