package com.switchgear.door;

import com.switchgear.device.Cabinets;
import com.switchgear.device.RmsMeter;
import com.switchgear.device.ThreePhaseMeter;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.content.cut_off_switch.SwitchingBehaviour;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Electrical side of a door: the switch or lower button between the nodes 0 and 1, the LED or upper button between 2 and 3,
 * the fan or the operator panel between 4 and 5. What is turned has a third terminal: 15 for the lower one, 16 for the upper one. The energy meter has L1, L2, L3, N at 6 to 9 and its outputs at 10 to 12, the lamp is between 13 and 14.
 */
public class DoorDevice extends SimpleElectricalDevice {
    private static final int BURNING_TICKS = 40;
    /** [ticks] a button stays pressed, long enough for every contactor */
    private static final int PRESS_TICKS = 20;
    private static final double SHUNT = 0.001;
    private static final double LAMP_VOLTAGE = 18;

    public final DoorState state = new DoorState();
    /** Whether air gets in and out, see Cabinets. */
    public boolean open;
    private SwitchingBehaviour contact = new SwitchingBehaviour();
    private SwitchingBehaviour upperContact = new SwitchingBehaviour();
    /** The other positions of the selectors. */
    private SwitchingBehaviour lowerSecond = new SwitchingBehaviour();
    private SwitchingBehaviour upperSecond = new SwitchingBehaviour();
    private final RmsMeter meter = new RmsMeter();
    private final RmsMeter lampVolts = new RmsMeter();
    private final ThreePhaseMeter power = new ThreePhaseMeter();
    private final OperatorPanel panel = new OperatorPanel();
    private int lowerTicks;
    private int upperTicks;
    private int meterCooldown;
    private int overvoltageTicks;
    private DoorBlockEntity be;
    /** Follows the kind in the state. */
    private FanMotor fan;
    private Direction facing = Direction.NORTH;

    private FanMotor fan() {
        if (fan == null || fan.kind != state.fan)
            fan = state.fan == null ? null : new FanMotor(state.fan);
        return fan;
    }

    /** After a burnt fan was replaced by one of the same kind. */
    void renewFan() {
        fan = null;
    }

    private BlockPos panel() {
        return pos.relative(facing.getOpposite());
    }

    public DoorDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type) {
        super(level, pos, deviceSD, type);
    }

    private InWorldNode node(int id) {
        return new InWorldNode(id, pos);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        connectTurned(bridges, state.lower, state.lowerPosition, lowerSecond, 0, 15);
        connectTurned(bridges, state.upper, state.upperPosition, upperSecond, 2, 16);
        if (!state.lowerFree() && state.lower != DoorButton.POTENTIOMETER && contact.resistance() < 1e+10d)
            bridges.bridge(node(0), node(1), ElectricalProperties.resistor(contact.resistance()));
        if (state.upper != null && state.upper != DoorButton.POTENTIOMETER && upperContact.resistance() < 1e+10d)
            bridges.bridge(node(2), node(3), ElectricalProperties.resistor(upperContact.resistance()));
        if (state.hasLamp)
            bridges.bridge(node(13), node(14), ElectricalProperties.resistor(5_300)); // 10 W at 230 V
        if (state.hasHmi)
            bridges.bridge(node(4), node(5), ElectricalProperties.resistor(5_300));
        if (state.hasMeter)
            for (int i = 0; i < 3; i++) {
                bridges.bridge(node(6 + i), node(10 + i), ElectricalProperties.resistor(SHUNT));
                bridges.bridge(node(6 + i), node(9), ElectricalProperties.resistor(1_000_000));
            }
        if (state.hasLed && !state.ledBurnt)
            bridges.bridge(node(2), node(3), ElectricalProperties.resistor(state.ledVolts() * state.ledVolts())); // 1 W
        if (fan() != null)
            fan().connect(bridges, node(4), node(5));
    }

    /** The part of a selector or potentiometer that needs the third terminal. */
    private void connectTurned(BridgeCollector bridges, DoorButton button, int position, SwitchingBehaviour second, int first, int third) {
        if (button == DoorButton.SELECTOR && second.resistance() < 1e+10d)
            bridges.bridge(node(first), node(third), ElectricalProperties.resistor(second.resistance()));
        if (button == DoorButton.POTENTIOMETER) {
            bridges.bridge(node(first), node(first + 1), ElectricalProperties.resistor(DoorButton.track(position, true)));
            bridges.bridge(node(first + 1), node(third), ElectricalProperties.resistor(DoorButton.track(position, false)));
        }
    }

    @Override
    public void postTick(SimulationResults results) {
        if (level.isLoaded(pos)) {
            BlockState block = level.getBlockState(pos);
            if (block.getBlock() instanceof DoorBlock)
{
                open = block.getValue(DoorBlock.OPEN);
                facing = block.getValue(DoorBlock.FACING);
            }
            if (be == null || be.isRemoved())
                be = level.getBlockEntity(pos) instanceof DoorBlockEntity found ? found : null;
        }

        boolean changed = releaseButtons();
        if (!state.lowerFree()) {
            contact.isClosed = state.lower != null ? state.lower.closed(state.lowerPressed, state.lowerPosition) : state.switchOn;
            contact.postTick(results.getVoltageAt(node(0), node(1)), pos.getCenter(), level);
        }
        if (state.upper != null) {
            upperContact.isClosed = state.upper.closed(state.upperPressed, state.upperPosition);
            upperContact.postTick(results.getVoltageAt(node(2), node(3)), pos.getCenter(), level);
        }
        if (state.lower == DoorButton.SELECTOR) {
            lowerSecond.isClosed = state.lower.secondClosed(state.lowerPosition);
            lowerSecond.postTick(results.getVoltageAt(node(0), node(15)), pos.getCenter(), level);
        }
        if (state.upper == DoorButton.SELECTOR) {
            upperSecond.isClosed = state.upper.secondClosed(state.upperPosition);
            upperSecond.postTick(results.getVoltageAt(node(2), node(16)), pos.getCenter(), level);
        }
        if (state.hasLamp)
            lampVolts.add(results.getVoltageAt(node(13), node(14)));
        boolean lamp = state.hasLamp && lampVolts.get() > LAMP_VOLTAGE;
        changed |= lamp != state.lampOn;
        state.lampOn = lamp;
        if (state.hasMeter)
            changed |= measure(results);
        if (state.hasHmi && level instanceof net.minecraft.server.level.ServerLevel server) {
            panel.supply.add(results.getVoltageAt(node(4), node(5)));
            if (level.getGameTime() % 2 == 0) {
                CompoundTag now = panel.look(server, panel(), state.hmiChoice);
                if (!now.equals(state.hmi)) {
                    state.hmi = now;
                    changed = true;
                }
            }
        }
        if (state.hasLed) {
            meter.add(results.getVoltageAt(node(2), node(3)));
            double share = meter.get() / state.ledVolts();
            overvoltageTicks = !state.ledBurnt && share > 1.5 ? overvoltageTicks + 1 : 0;
            if (overvoltageTicks > BURNING_TICKS && CEEConfigs.server().componentDamage.get()) {
                state.ledBurnt = true;
                changed = true;
                CEESoundEvents.playOnServer(level, pos, CEESoundEvents.SHORT_ARC.get(), 0.4f, 1.8f);
            }
            float brightness = state.ledBurnt || share < DoorState.LED_MINIMUM ? 0 : Math.round(Math.min(1, share) * 10) / 10f;
            changed |= brightness != state.ledBrightness || Math.abs(state.ledInput - meter.get()) > Math.max(0.5, state.ledInput * 0.03);
            if (changed) {
                state.ledBrightness = brightness;
                state.ledInput = (float) meter.get();
            }
        }
        if (fan() != null)
            changed |= tickFan(results);
        if (be != null)
            be.follow(state, changed);
    }

    /** @param upper which of the two buttons */
    void press(boolean upper) {
        DoorButton button = upper ? state.upper : state.lower;
        boolean pressed = !button.latching || !(upper ? state.upperPressed : state.lowerPressed);
        if (upper) {
            state.upperPressed = pressed;
            upperTicks = PRESS_TICKS;
        } else {
            state.lowerPressed = pressed;
            lowerTicks = PRESS_TICKS;
        }
    }

    /** @return the key of a message, or null if it did something. */
    String touch(double x, double y, boolean sneaking) {
        if (!panel.isOn())
            return "no_supply";
        if (sneaking) {
            if (panel.found < 2)
                return "only_one";
            state.hmiChoice = (state.hmiChoice + 1) % panel.found;
            panel.searchAgain();
            return "changed";
        }
        int key = state.hmiPage == 0 ? OperatorPanel.keyAt(x, y) : -1;
        if (key < 0) {
            state.hmiPage = (state.hmiPage + 1) % OperatorPanel.PAGES;
            return null;
        }
        return panel.press(key) ? null : "unused_key";
    }

    private boolean releaseButtons() {
        boolean released = false;
        if (state.lower != null && !state.lower.latching && state.lowerPressed && --lowerTicks <= 0) {
            state.lowerPressed = false;
            released = true;
        }
        if (state.upper != null && !state.upper.latching && state.upperPressed && --upperTicks <= 0) {
            state.upperPressed = false;
            released = true;
        }
        if (released)
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.CONTACT_OPEN.get(), 0.3f, 1.8f);
        return released;
    }

    /** @return whether the display has to be updated */
    private boolean measure(SimulationResults results) {
        double[] neutral = results.getVoltages(node(9));
        double[][] volts = new double[3][];
        double[][] amps = new double[3][];
        for (int i = 0; i < 3; i++) {
            volts[i] = results.getVoltages(node(6 + i)).clone();
            double[] out = results.getVoltages(node(10 + i));
            int count = Math.min(volts[i].length, Math.min(out.length, neutral.length));
            amps[i] = new double[count];
            for (int s = 0; s < count; s++) {
                amps[i][s] = (volts[i][s] - out[s]) / SHUNT;
                volts[i][s] -= neutral[s];
            }
        }
        power.add(volts, amps);
        for (int i = 0; i < 3; i++) {
            state.meter[i] = power.volts(i);
            state.meter[3 + i] = power.amps(i);
        }
        state.meter[6] = power.watts();
        state.meter[7] = power.vars();
        state.meter[8] = power.hertz();
        state.meter[10] = com.switchgear.device.Harmonics.of(level).watch(results, node(6), node(7), node(8)).thd();
        state.meter[9] += Math.max(0, power.watts()) / 20 / 3_600_000;
        if (--meterCooldown > 0)
            return false;
        meterCooldown = 10;
        return true;
    }

    private boolean tickFan(SimulationResults results) {
        if (fan.tick(results, node(4), node(5)))
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.SHORT_ARC.get(), 0.6f, 1.5f);
        Cabinets cabinets = Cabinets.of(level);
        // Through an open door it blows into the room.
        if (!open)
            cabinets.report(panel(), 0, fan.cooling());
        float speed = Math.round(fan.speed * 20) / 20f;
        float temperature = cabinets.temperature(panel());
        if (state.fanBurnt == fan.burnt && state.fanSpeed == speed && Math.abs(state.temperature - temperature) < 0.5f
                && Math.abs(state.fanInput - fan.volts()) <= Math.max(0.5, state.fanInput * 0.03))
            return false;
        state.fanBurnt = fan.burnt;
        state.fanSpeed = speed;
        state.fanInput = (float) fan.volts();
        state.temperature = temperature;
        return true;
    }

    @Override
    public void read(CompoundTag tag) {
        state.read(tag.getCompound("Door"));
        open = tag.getBoolean("Open");
        facing = Direction.from2DDataValue(tag.getInt("Facing"));
        if (fan() != null)
            fan.read(tag.getCompound("FanMotor"));
        contact = new SwitchingBehaviour(tag.getCompound("Contact"));
        if (tag.contains("UpperContact"))
            upperContact = new SwitchingBehaviour(tag.getCompound("UpperContact"));
        if (tag.contains("LowerSecond")) {
            lowerSecond = new SwitchingBehaviour(tag.getCompound("LowerSecond"));
            upperSecond = new SwitchingBehaviour(tag.getCompound("UpperSecond"));
        }
        lampVolts.read(tag.getCompound("LampVolts"));
        if (tag.contains("PanelVolts"))
            panel.supply.read(tag.getCompound("PanelVolts"));
        meter.read(tag.getCompound("Meter"));
    }

    @Override
    public void write(CompoundTag tag) {
        tag.put("Door", state.write());
        tag.putBoolean("Open", open);
        tag.putInt("Facing", facing.get2DDataValue());
        if (fan() != null)
            tag.put("FanMotor", fan.write());
        tag.put("Contact", contact.write());
        tag.put("UpperContact", upperContact.write());
        tag.put("LowerSecond", lowerSecond.write());
        tag.put("UpperSecond", upperSecond.write());
        tag.put("LampVolts", lampVolts.write());
        if (state.hasHmi)
            tag.put("PanelVolts", panel.supply.write());
        tag.put("Meter", meter.write());
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}