package com.switchgear.servo;

import com.switchgear.device.RmsMeter;
import com.switchgear.device.RotatingField;
import com.george_vi.electroenergetics.content.cut_off_switch.SwitchingBehaviour;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Electrical side of a servo: L, N, PE, the signal between S1 and S2, a contact that reports that it is done, and U, V, W
 * for a drive. The drive takes over: the angle of its field sets the angle of the shaft, or its rotation the speed.
 */
public class ServoDevice extends SimpleElectricalDevice {
    private static final double MIN_VOLTAGE = 170;
    private static final double SIGNAL_VOLTAGE = 10;
    /** [Ohm] 750 W while it moves, 10 W otherwise. */
    private static final double MOVING = 230 * 230 / 750d;
    private static final double RESTING = 230 * 230 / 10d;

    private final RmsMeter supply = new RmsMeter();
    private final RmsMeter signal = new RmsMeter();
    private SwitchingBehaviour contact = new SwitchingBehaviour();
    private ServoBlockEntity be;
    private boolean moving;
    /** The first terminal for the drive. */
    private static final int U = 7;
    /** [V] of a phase that make it follow the drive */
    private static final double DRIVE_VOLTAGE = 30;
    /** Degrees of the shaft for one of the field, so that both directions together stay within one turn of it. */
    public static final double SHAFT_PER_FIELD = 2;
    /** Without memory: a speed that creeps to its new value would change in every tick, and Create breaks shafts that do so. */
    private final RotatingField field = new RotatingField(0);
    private boolean drive;
    private double fieldAngle;

    public ServoDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type) {
        super(level, pos, deviceSD, type);
    }

    private InWorldNode node(int id) {
        return new InWorldNode(id, pos);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridges.bridge(node(0), node(1), ElectricalProperties.resistor(moving ? MOVING : RESTING));
        drive = false;
        for (int i = 0; i < 3; i++)
            drive |= bridges.getSD().hasNode(node(U + i)) && !bridges.getSD().getConnections(node(U + i)).isEmpty();
        if (drive) {
            bridges.addInternalNode(node(1_000));
            for (int i = 0; i < 3; i++)
                bridges.bridge(node(U + i), node(1_000), ElectricalProperties.resistor(moving ? 60 : 300));
        }
        bridges.bridge(node(3), node(4), ElectricalProperties.resistor(20_000));
        double resistance = contact.state == SwitchingBehaviour.SwitchState.CLOSED ? 0.005 : contact.resistance();
        if (resistance < 1e+10d)
            bridges.bridge(node(5), node(6), ElectricalProperties.resistor(resistance));
    }

    @Override
    public void postTick(SimulationResults results) {
        supply.add(results.getVoltageAt(node(0), node(1)));
        signal.add(results.getVoltageAt(node(3), node(4)));
        if (be == null || be.isRemoved())
            be = level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ServoBlockEntity found ? found : null;
        boolean driven = drive && measureField(results);
        boolean powered = driven || supply.get() >= MIN_VOLTAGE;
        boolean done = false;
        moving = false;
        if (be != null) {
            be.follow(powered, com.switchgear.device.ControlVoltage.isOn(signal.get(), SIGNAL_VOLTAGE), driven ? field.volts() : supply.get());
            be.followDrive(driven, fieldAngle * SHAFT_PER_FIELD, field.rotates(), field.rpm());
            moving = powered && be.isMoving();
            done = powered && be.isDone();
        }
        contact.isClosed = done;
        contact.postTick(results.getVoltageAt(node(5), node(6)), pos.getCenter(), level);
    }

    /** @return whether a drive is feeding it */
    private boolean measureField(SimulationResults results) {
        double[] star = results.getVoltages(node(1_000));
        double[][] v = new double[3][];
        for (int i = 0; i < 3; i++) {
            v[i] = results.getVoltages(node(U + i)).clone();
            for (int s = 0; s < Math.min(v[i].length, star.length); s++)
                v[i][s] -= star[s];
        }
        field.add(v[0], v[1], v[2]);
        int last = Math.min(v[0].length, Math.min(v[1].length, v[2].length)) - 1;
        if (last < 0 || field.volts() < DRIVE_VOLTAGE)
            return false;
        double alpha = (2 * v[0][last] - v[1][last] - v[2][last]) / 3;
        double beta = (v[1][last] - v[2][last]) / Math.sqrt(3);
        if (Math.hypot(alpha, beta) < DRIVE_VOLTAGE)
            return false;
        fieldAngle = Math.toDegrees(Math.atan2(beta, alpha));
        return true;
    }

    @Override
    public void read(CompoundTag tag) {
        supply.read(tag.getCompound("Supply"));
        signal.read(tag.getCompound("Signal"));
        if (tag.contains("Contact"))
            contact = new SwitchingBehaviour(tag.getCompound("Contact"));
    }

    @Override
    public void write(CompoundTag tag) {
        tag.put("Supply", supply.write());
        tag.put("Signal", signal.write());
        tag.put("Contact", contact.write());
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}