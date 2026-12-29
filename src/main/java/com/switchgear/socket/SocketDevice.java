package com.switchgear.socket;

import com.switchgear.Switchgear;
import com.switchgear.cable.CableCores;
import com.switchgear.cable.CableEnd;
import com.switchgear.cable.PanoWires;
import com.switchgear.motor.MotorDevice;
import com.switchgear.thermal.ThermalModel;
import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.config.CEEConfigs;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.device.ElectricalDevice;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A socket, and the cord of the machine that is plugged in. */
public class SocketDevice extends SimpleElectricalDevice implements CableEnd {
    /** The nodes 0 to 4 are the cores L1, L2, L3, N, PE. */
    public static final int EARTH = 4;
    public static final int CABLE = 5;
    public static final int PLUG = 6;
    /** [Ohm] per block and core */
    private static final double CORD_RESISTANCE = 0.004;
    private static final double MELTING_HEAT = 1.3 * 1.3;

    public final SocketKind kind;
    private final CableCores cables = new CableCores();
    private final ThermalModel contacts = new ThermalModel();
    private final RMSHolder[] volts = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private final RMSHolder current = new RMSHolder(10);
    /** Null while nothing is plugged in. */
    private BlockPos machine;
    private int[] machineNodes = new int[0];
    private double cordResistance = 0.01;
    private SocketBlockEntity be;

    public SocketDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type, SocketKind kind) {
        super(level, pos, deviceSD, type);
        this.kind = kind;
    }

    protected InWorldNode node(int id) {
        return new InWorldNode(id, pos);
    }

    @Override
    public InWorldNode cableNode() {
        return node(CABLE);
    }

    @Override
    public InWorldNode[] cores() {
        InWorldNode[] cores = new InWorldNode[CORES];
        for (int i = 0; i < CORES; i++)
            cores[i] = kind.hasCore(i) ? node(i) : null;
        return cores;
    }

    public BlockPos machine() {
        return machine;
    }

    /** Terminal that carries the visible cord. */
    private InWorldNode cordEnd() {
        return new InWorldNode(machineNodes[machineNodes.length / 2], machine);
    }

    void plugIn(BlockPos machine, int[] nodes) {
        this.machine = machine;
        this.machineNodes = nodes;
        contacts.coolDown();
        InfrastructureSavedData wires = InfrastructureSavedData.load((ServerLevel) level);
        cordResistance = Math.max(1, Math.sqrt(machine.distSqr(pos))) * CORD_RESISTANCE;
        wires.connect(node(PLUG), cordEnd(), PanoWires.CORD.get());
    }

    private boolean allThere(InfrastructureSavedData wires) {
        for (int id : machineNodes)
            if (!wires.hasNode(new InWorldNode(id, machine)))
                return false;
        return true;
    }

    /** Removes the cord. The caller takes care of the plug. */
    void pull() {
        if (machine == null)
            return;
        InfrastructureSavedData wires = InfrastructureSavedData.load((ServerLevel) level);
        if (wires.hasNode(node(PLUG)) && wires.hasNode(cordEnd()) && wires.isConnected(node(PLUG), cordEnd()))
            wires.removeConnection(new InWorldNodeConnection(node(PLUG), cordEnd()));
        machine = null;
    }

    private void fallOut() {
        pull();
        if (level.isLoaded(pos))
            Block.popResource(level, pos, SocketBlock.plug(level.getBlockState(pos), kind));
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        cables.connect(this, (ServerLevel) level, bridges);
        if (machine == null)
            return;
        InfrastructureSavedData wires = bridges.getSD();
        // The machine is gone, or somebody has cut the cord.
        if (deviceSD.getDevice(machine) == null || !wires.hasNode(node(PLUG)) || !allThere(wires) || !wires.isConnected(node(PLUG), cordEnd())) {
            fallOut();
            return;
        }
        for (int i = 0; i < machineNodes.length; i++)
            bridges.bridge(node(kind.coreFor(i)), new InWorldNode(machineNodes[i], machine), ElectricalProperties.resistor(cordResistance));
        if (deviceSD.getDevice(machine) instanceof MotorDevice motor)
            bridges.bridge(node(EARTH), new InWorldNode(motor.kind.earthNode(), machine), ElectricalProperties.resistor(cordResistance));
    }

    @Override
    public void postTick(SimulationResults results) {
        cables.measure(this, (ServerLevel) level, results);
        double strongest = 0;
        if (machine != null)
            for (int i = 0; i < machineNodes.length; i++)
                strongest = Math.max(strongest, Math.abs(results.getVoltageAt(node(kind.coreFor(i)), new InWorldNode(machineNodes[i], machine))) / cordResistance);
        current.add(strongest);
        for (int i = 0; i < 3; i++)
            volts[i].add(kind.hasCore(i) ? results.getVoltageAt(node(i), node(3)) : 0);

        contacts.tick(strongest, kind.amps);
        if (contacts.heat() > MELTING_HEAT * 0.6)
            ElectricalDevice.showOverheatingParticles(level, pos);
        if (machine != null && contacts.heat() > MELTING_HEAT && CEEConfigs.server().componentDamage.get()) {
            CEESoundEvents.playOnServer(level, pos, CEESoundEvents.SHORT_ARC.get(), 0.8f, 1);
            fallOut();
        }
        updateBlock();
    }

    private void updateBlock() {
        if (!level.isLoaded(pos))
            return;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SocketBlock && state.getValue(SocketBlock.PLUGGED) != (machine != null))
            level.setBlock(pos, state.setValue(SocketBlock.PLUGGED, machine != null), Block.UPDATE_ALL);
        if (be == null || be.isRemoved())
            be = level.getBlockEntity(pos) instanceof SocketBlockEntity found ? found : null;
        if (be != null)
            be.follow(new double[]{volts[0].get(), volts[1].get(), volts[2].get(), current.get()});
    }

    @Override
    public void read(CompoundTag tag) {
        machine = NbtUtils.readBlockPos(tag, "Machine").orElse(null);
        machineNodes = tag.getIntArray("MachineNodes");
        if (machineNodes.length != kind.machineNodes)
            machine = null;
        cordResistance = Math.max(CORD_RESISTANCE, tag.getDouble("CordResistance"));
        contacts.read(tag, "Heat");
    }

    @Override
    public void write(CompoundTag tag) {
        if (machine != null)
            tag.put("Machine", NbtUtils.writeBlockPos(machine));
        tag.putIntArray("MachineNodes", machineNodes);
        tag.putDouble("CordResistance", cordResistance);
        contacts.write(tag, "Heat");
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}