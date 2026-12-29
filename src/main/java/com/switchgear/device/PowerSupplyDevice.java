package com.switchgear.device;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.electrical_panel.attachments.PanelAttachmentType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;

/** Switched mode power supply: steady DC from 100 to 240 V, AC or DC. Switches off for a moment when it is overloaded. */
public class PowerSupplyDevice extends PanelDevice {
    public enum Kind {
        V12("smps_12v", 12, 150), V24("smps_24v", 24, 240), V36("smps_36v", 36, 360), V48("smps_48v", 48, 480);

        public final String id;
        public final int volts;
        public final int watts;

        Kind(String id, int volts, int watts) {
            this.id = id;
            this.volts = volts;
            this.watts = watts;
        }
    }

    public enum State {
        OFF, ON, OVERLOAD, OVERHEAT, INPUT_TOO_HIGH
    }

    public static final int L = 1;
    public static final int N = 0;
    public static final int PLUS = 3;
    public static final int MINUS = 2;
    private static final double MIN_INPUT = 85;
    private static final double MAX_INPUT = 280;
    private static final double EFFICIENCY = 0.9;
    private static final float MAX_TEMPERATURE = 75;
    private static final int OVERLOAD_TICKS = 6;
    private static final int PAUSE_TICKS = 40;

    public final Kind kind;
    private final RmsMeter input = new RmsMeter();
    private final RMSHolder current = new RMSHolder(5);
    private double inputSquare;
    private double inputResistance = 100_000;
    /** [J] */
    private double buffer;
    private int overloadTicks;
    private int pause;
    private boolean sourcing;
    private double volts;
    private double power;
    public State state = State.OFF;

    public PowerSupplyDevice(PanelAttachmentType type, Kind kind) {
        super(type, kind.id, new String[]{"n", "l", "v_minus", "v_plus"}, new int[0], new int[0], 3);
        this.kind = kind;
    }

    /** One percent less voltage at full load. */
    private double resistance() {
        return 0.01 * kind.volts * kind.volts / kind.watts;
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridgeComb(bridges);
        bridges.bridge(nodes[L], nodes[N], ElectricalProperties.resistor(inputResistance));
        sourcing = state == State.ON;
        if (sourcing) {
            bridges.bridge(nodes[PLUS], nodes[MINUS], new DcSource(kind.volts, resistance()));
            bridges.defaultZeroPotential(nodes[MINUS], 100);
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        measureCommon(results);
        double in = results.getVoltageAt(nodes[L], nodes[N]);
        input.add(in);
        inputSquare += (in * in - inputSquare) * 0.2;
        buffer = Math.min(kind.watts, buffer + in * in / inputResistance * EFFICIENCY / 20);

        volts = sourcing ? output(results) : 0;
        double amps = sourcing ? (kind.volts - volts) / resistance() : 0;
        current.add(amps);
        double drawn = Math.max(0, volts * amps);
        power += (drawn - power) * 0.3;
        // Without input it lasts for less than a second, even if nothing is connected.
        buffer = Math.max(0, buffer - (input.get() < MIN_INPUT ? Math.max(drawn / 20, kind.watts / 15d) : drawn / 20));

        double wanted = Mth.clamp(power / EFFICIENCY + (kind.watts - buffer), 1, kind.watts * 1.6);
        inputResistance = input.get() < MIN_INPUT || input.get() > MAX_INPUT ? 1_000_000 : Mth.clamp(inputSquare / wanted, 1, 100_000);

        updateState(amps);
        Harmonics.of(level).emit(results, this, new int[]{L}, input.get() / inputResistance * Harmonics.POWER_SUPPLY);
        sync(input.get(), volts, current.get());
    }

    /** Average over the samples of this tick, because an RMS value would lose the sign. */
    private double output(SimulationResults results) {
        double[] plus = results.getVoltages(nodes[PLUS]);
        double[] minus = results.getVoltages(nodes[MINUS]);
        int count = Math.min(plus.length, minus.length);
        double sum = 0;
        for (int i = 0; i < count; i++)
            sum += plus[i] - minus[i];
        return count == 0 ? kind.volts : sum / count;
    }

    private void updateState(double amps) {
        overloadTicks = amps > 1.2 * kind.watts / kind.volts ? overloadTicks + 1 : 0;
        State next = state;
        if (input.get() > MAX_INPUT)
            next = State.INPUT_TOO_HIGH;
        else if (input.get() < MIN_INPUT && buffer < kind.watts * 0.05)
            next = State.OFF;
        else if (state == State.ON && overloadTicks > OVERLOAD_TICKS) {
            next = State.OVERLOAD;
            pause = PAUSE_TICKS;
        } else if (state == State.OVERLOAD) {
            if (--pause <= 0)
                next = State.ON;
        } else if (temperature > (state == State.OVERHEAT ? MAX_TEMPERATURE - 15 : MAX_TEMPERATURE))
            next = State.OVERHEAT;
        else if (state != State.ON && buffer > kind.watts * 0.5)
            next = State.ON;
        if (next == state)
            return;
        state = next;
        overloadTicks = 0;
        markChanged();
        play(CEESoundEvents.CONTACT_CLOSE.get(), 0.2f, 2);
    }

    @Override
    protected double heatLoss() {
        return state == State.ON ? 2 + power * (1 / EFFICIENCY - 1) : 0;
    }

    @Override
    protected boolean feelsHeat() {
        return true;
    }

    @Override
    protected void save(CompoundTag tag) {
        tag.putInt("State", state.ordinal());
        tag.putDouble("Buffer", buffer);
        tag.putDouble("InputSquare", inputSquare);
        tag.putDouble("InputResistance", inputResistance);
        tag.putDouble("Power", power);
        tag.putInt("Pause", pause);
        tag.put("Input", input.write());
        current.write(tag, "Current");
    }

    @Override
    protected void load(CompoundTag tag) {
        state = State.values()[Mth.clamp(tag.getInt("State"), 0, State.values().length - 1)];
        buffer = tag.getDouble("Buffer");
        inputSquare = tag.getDouble("InputSquare");
        inputResistance = tag.contains("InputResistance") ? tag.getDouble("InputResistance") : 100_000;
        power = tag.getDouble("Power");
        pause = tag.getInt("Pause");
        input.read(tag.getCompound("Input"));
        current.read(tag, "Current");
    }

    @Override
    public void draw(PanelVisuals v) {
        v.part("grille_half", 5.7, 7);
        v.text(kind.volts + "V DC", 5, 10.8, 1.1, 0xff26282b);
        v.part(state == State.ON ? "lamp_green" : state == State.OFF ? "lamp_off" : "lamp_red", 2.9, 7);
    }

    @Override
    protected void describe(List<Component> tooltip) {
        String key = switch (state) {
            case OFF -> "no_power";
            case ON -> "running";
            case OVERLOAD -> "overload";
            case OVERHEAT -> "overheated";
            case INPUT_TOO_HIGH -> "input_too_high";
        };
        addState(tooltip, key, state == State.ON ? ChatFormatting.GREEN : state == State.OFF ? ChatFormatting.GOLD : ChatFormatting.RED);
        addValue(tooltip, "input", Math.round(shown[0]) + "V");
        addValue(tooltip, "output", number(Math.round(shown[1] * 10) / 10d) + "V DC, " + number(Math.round(shown[2] * 10) / 10d) + "A");
        addValue(tooltip, "power", Math.round(shown[1] * shown[2]) + " / " + kind.watts + "W");
    }
}