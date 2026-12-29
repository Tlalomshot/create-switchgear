package com.switchgear.field;

import com.switchgear.device.RmsMeter;
import com.switchgear.elevator.ElevatorControllerDevice;
import com.switchgear.elevator.Elevators;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.content.cut_off_switch.SwitchingBehaviour;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Electrical side of the sensors, signals and the transfer switch. */
public class FieldDevice extends SimpleElectricalDevice {
    private static final double OPEN_CIRCUIT = 1e+10d;
    private static final double CLOSED = 0.002;
    /** [Ohm] Two thousand times as much as a rod in the ground. Enough for an RCD of 30 mA, and for nothing else. */
    static final double BAG = 2_000;
    /** Part of 230 V that a supply needs. */
    private static final double GOOD = 0.85;
    private static final double TOO_MUCH = 1.15;
    /** [ticks] */
    private static final int LOSS_DELAY = 20;
    private static final int GENERATOR_DELAY = 20;
    private static final int RETURN_DELAY = 100;
    private static final int COOLDOWN = 60;
    /** Both supplies are off for this long, so that they never meet. */
    private static final int PAUSE = 10;
    public static final int MAINS = 1;
    public static final int GENERATOR = 2;

    public final FieldKind kind;
    public int setting = 2;
    /** Shown by the block: contact closed, lamps as bits, or the supply in use. */
    public int signal;
    /** Voltages for the goggles. For sensors, what they sense. */
    final double[] readings = new double[6];
    private final RmsMeter[] inputs = {new RmsMeter(), new RmsMeter(), new RmsMeter()};
    private final RMSHolder[] phases = new RMSHolder[6];
    /** Of the transfer switch: four poles for each supply. The last one starts the generator. */
    private final SwitchingBehaviour[] contacts = new SwitchingBehaviour[9];
    /** [ticks] A sensor stays on or off for this long, so that a PLC notices every item. */
    private static final int HOLD = 3;
    private int held;
    private boolean missed;
    private int timer;
    private int pause;
    private final int[] good = new int[2];
    private int lost;
    private int ticks;
    boolean starting;
    private FieldBlockEntity be;
    /** Of a call station: its floor, and what it shows. */
    private Elevators.Floor floor;
    String shownFloor = "";
    int shownArrow;

    public FieldDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type, FieldKind kind) {
        super(level, pos, deviceSD, type);
        this.kind = kind;
        for (int i = 0; i < contacts.length; i++)
            contacts[i] = new SwitchingBehaviour();
        for (int i = 0; i < phases.length; i++)
            phases[i] = new RMSHolder(10);
    }

    private InWorldNode node(int id) {
        return new InWorldNode(id, pos);
    }

    private void contact(BridgeCollector bridges, int contact, int from, int to) {
        SwitchingBehaviour c = contacts[contact];
        double resistance = c.state == SwitchingBehaviour.SwitchState.CLOSED ? CLOSED : c.resistance();
        if (resistance < OPEN_CIRCUIT)
            bridges.bridge(node(from), node(to), ElectricalProperties.resistor(resistance));
    }

    private void set(SimulationResults results, int contact, int from, int to, boolean closed) {
        contacts[contact].isClosed = closed;
        contacts[contact].postTick(results.getVoltageAt(node(from), node(to)), pos.getCenter(), level);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        switch (kind) {
            case FLOAT_SWITCH, LIMIT_SWITCH, LIGHT_SENSOR, INDUCTIVE_SENSOR, PHOTO_SENSOR, TEMPERATURE_SENSOR -> {
                contact(bridges, 0, 0, 1);
                contact(bridges, 1, 0, 2);
            }
            case SIREN, ELEVATOR_STATION -> bridges.bridge(node(0), node(1), ElectricalProperties.resistor(5_000));
            // It wants siemens.
            case GROUND_BAG -> bridges.ground(node(0), 1 / BAG);
            case SIGNAL_TOWER -> {
                for (int i = 0; i < 3; i++)
                    bridges.bridge(node(i), node(3), ElectricalProperties.resistor(10_000));
            }
            case TRANSFER_SWITCH -> {
                for (int i = 0; i < 8; i++) {
                    contact(bridges, i, i, 8 + i % 4);
                    if (i % 4 != 3)
                        bridges.bridge(node(i), node(i < 4 ? 3 : 7), ElectricalProperties.resistor(200_000));
                }
                contact(bridges, 8, 12, 13);
            }
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        boolean loaded = level.isLoaded(pos);
        if (loaded && (be == null || be.isRemoved()))
            be = level.getBlockEntity(pos) instanceof FieldBlockEntity found ? found : null;
        int before = signal;
        switch (kind) {
            case FLOAT_SWITCH, LIMIT_SWITCH, LIGHT_SENSOR, INDUCTIVE_SENSOR, PHOTO_SENSOR, TEMPERATURE_SENSOR -> {
                if (loaded && be != null && (kind.isQuick() || ++ticks % 4 == 0)) {
                    double value = FieldSense.sense(kind, level, pos, be.getBlockState().getValue(FieldBlock.FACING), setting);
                    readings[0] = value;
                    int now = active(value) ? 1 : 0;
                    if (!kind.isQuick())
                        signal = now;
                    else
                        hold(now);
                }
                set(results, 0, 0, 1, signal == 1);
                set(results, 1, 0, 2, signal == 0);
                if (signal != before && !kind.isQuick())
                    CEESoundEvents.playOnServer(level, pos, (signal == 1 ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.4f, 1.6f);
            }
            case SIREN -> {
                inputs[0].add(results.getVoltageAt(node(0), node(1)));
                readings[0] = inputs[0].get();
                signal = com.switchgear.device.ControlVoltage.isOn(readings[0]) ? 1 : 0;
            }
            case GROUND_BAG -> {
                double[] volts = results.getVoltages(node(0));
                double square = 0;
                for (double v : volts)
                    square += v * v / volts.length;
                phases[0].add(Math.sqrt(square));
                // [mA]
                readings[0] = phases[0].get() / BAG * 1000;
            }
            case SIGNAL_TOWER -> {
                signal = 0;
                for (int i = 0; i < 3; i++) {
                    inputs[i].add(results.getVoltageAt(node(i), node(3)));
                    readings[i] = inputs[i].get();
                    if (com.switchgear.device.ControlVoltage.isOn(readings[i]))
                        signal |= 1 << i;
                }
            }
            case TRANSFER_SWITCH -> transfer(results);
            case ELEVATOR_STATION -> {
                inputs[0].add(results.getVoltageAt(node(0), node(1)));
                readings[0] = inputs[0].get();
                if (loaded && ++ticks % 20 == 1)
                    floor = Elevators.floorAt(level, pos);
                ElevatorControllerDevice controller = controller();
                shownFloor = controller == null ? "" : controller.floor;
                shownArrow = controller == null ? 0 : controller.arrow;
                signal = controller == null ? 0 : (controller.queue.isCalled(floor.contact().getY(), true) ? 1 : 0) | (controller.queue.isCalled(floor.contact().getY(), false) ? 2 : 0);
                // For the goggles: no floor, no controller, or everything fine.
                readings[1] = floor == null ? 0 : controller == null ? 1 : 2;
            }
        }
        if (be != null)
            be.follow(this);
    }

    /** @return the running controller of the elevator, or null */
    private ElevatorControllerDevice controller() {
        return floor == null || !com.switchgear.device.ControlVoltage.isOn(readings[0]) ? null : Elevators.controller(level, floor.column());
    }

    /** A button of a call station. @return what is wrong, or null */
    public String pressCall(boolean up) {
        if (!com.switchgear.device.ControlVoltage.isOn(readings[0]))
            return "no_power";
        if (floor == null)
            return "no_floor";
        ElevatorControllerDevice controller = controller();
        return controller == null ? "no_controller" : controller.call(floor.contact().getY(), up) ? null : "refused";
    }

    private void hold(int now) {
        missed |= now != signal;
        if (held > 0)
            held--;
        if (held > 0 || !missed)
            return;
        signal = 1 - signal;
        missed = now != signal;
        held = HOLD;
    }

    private boolean active(double value) {
        int[] settings = kind.settings();
        if (settings == null || kind == FieldKind.PHOTO_SENSOR)
            return value > 0;
        int threshold = settings[setting];
        // Between the two limits it stays as it is.
        if (kind == FieldKind.TEMPERATURE_SENSOR)
            return signal == 1 ? value > threshold - 5 : value >= threshold;
        if (kind == FieldKind.LIGHT_SENSOR)
            return signal == 1 ? value < threshold + 2 : value <= threshold;
        return signal == 1 ? value > Math.max(1, threshold - 20) : value >= threshold - 0.5;
    }

    private void transfer(SimulationResults results) {
        boolean[] ok = new boolean[2];
        for (int s = 0; s < 2; s++) {
            double[] neutral = results.getVoltages(node(4 * s + 3));
            for (int i = 0; i < 3; i++) {
                double[] phase = results.getVoltages(node(4 * s + i));
                int count = Math.min(neutral.length, phase.length);
                double square = 0;
                for (int k = 0; k < count; k++)
                    square += (phase[k] - neutral[k]) * (phase[k] - neutral[k]) / count;
                phases[3 * s + i].add(Math.sqrt(square));
                readings[3 * s + i] = phases[3 * s + i].get();
            }
            boolean single = readings[3 * s + 1] < 20 && readings[3 * s + 2] < 20;
            ok[s] = good(readings[3 * s]) && (single || good(readings[3 * s + 1]) && good(readings[3 * s + 2]));
            good[s] = ok[s] ? good[s] + 1 : 0;
        }
        lost = ok[0] ? 0 : lost + 1;

        int wanted = signal;
        if (signal == GENERATOR ? good[0] >= RETURN_DELAY || good[0] >= LOSS_DELAY && !ok[1] : signal == 0 && good[0] >= LOSS_DELAY)
            wanted = MAINS;
        else if (lost >= LOSS_DELAY && good[1] >= GENERATOR_DELAY)
            wanted = GENERATOR;
        else if (signal == MAINS && lost >= LOSS_DELAY || signal == GENERATOR && !ok[1] && good[1] == 0)
            wanted = 0;
        if (wanted != signal && pause == 0) {
            // First everything opens, and only after the pause something closes.
            pause = signal == 0 ? 1 : PAUSE;
            signal = 0;
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.CONTACT_OPEN.get(), 0.8f, 0.7f);
            timer = wanted;
        } else if (pause > 0 && --pause == 0 && timer != 0) {
            signal = timer;
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.CONTACT_CLOSE.get(), 0.9f, 0.7f);
        }
        for (int i = 0; i < 8; i++)
            set(results, i, i, 8 + i % 4, signal == (i < 4 ? MAINS : GENERATOR));

        // The generator starts at once and runs on for a while after the mains are back.
        if (lost >= LOSS_DELAY)
            ticks = COOLDOWN;
        else if (signal == MAINS && ticks > 0)
            ticks--;
        starting = lost >= LOSS_DELAY || ticks > 0;
        set(results, 8, 12, 13, starting);
    }

    private static boolean good(double volts) {
        return volts > 230 * GOOD && volts < 230 * TOO_MUCH;
    }

    @Override
    public void read(CompoundTag tag) {
        setting = tag.contains("Setting") ? tag.getInt("Setting") : 2;
        if (kind.settings() != null)
            setting = Math.clamp(setting, 0, kind.settings().length - 1);
        signal = tag.getInt("Signal");
        timer = tag.getInt("Timer");
        pause = tag.getInt("Pause");
        ticks = tag.getInt("Ticks");
        for (int i = 0; i < contacts.length; i++)
            if (tag.contains("Contact" + i))
                contacts[i] = new SwitchingBehaviour(tag.getCompound("Contact" + i));
        for (int i = 0; i < inputs.length; i++)
            inputs[i].read(tag.getCompound("Input" + i));
        for (int i = 0; i < phases.length; i++)
            phases[i].read(tag, "Phase" + i);
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putInt("Setting", setting);
        tag.putInt("Signal", signal);
        tag.putInt("Timer", timer);
        tag.putInt("Pause", pause);
        tag.putInt("Ticks", ticks);
        int used = kind == FieldKind.TRANSFER_SWITCH ? 9 : kind.isSensor() ? 2 : 0;
        for (int i = 0; i < used; i++)
            tag.put("Contact" + i, contacts[i].write());
        for (int i = 0; i < inputs.length; i++)
            tag.put("Input" + i, inputs[i].write());
        for (int i = 0; i < phases.length; i++)
            phases[i].write(tag, "Phase" + i);
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}