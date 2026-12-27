package com.switchgear.tray;

import com.switchgear.cable.CableCores;
import com.switchgear.cable.CableEnd;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.RMSHolder;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/** A piece of a cable that lies in a tray. All pieces of a run share the terminals of one of them, the leader. */
public class CableTrayDevice extends SimpleElectricalDevice implements CableEnd {
    /** The nodes 0 to 4 are the cores, which cannot be reached. */
    public static final int CABLE = 5;
    private static final int INTERVAL = 20;
    private static final int MAX_PIECES = 4096;

    /** Directions in which the tray goes on, as bits. Saved, because the neighbours may not be loaded. */
    private int sides;
    private BlockPos leader;
    int pieces = 1;
    private int timer;
    private final CableCores cables = new CableCores();
    private final RMSHolder[] volts = {new RMSHolder(10), new RMSHolder(10), new RMSHolder(10)};
    private CableTrayBlockEntity be;

    public CableTrayDevice(Level level, BlockPos pos, DevicesSavedData deviceSD, SimulatedDeviceType<?> type) {
        super(level, pos, deviceSD, type);
        leader = pos;
    }

    private InWorldNode core(int core) {
        return new InWorldNode(core, leader);
    }

    @Override
    public InWorldNode cableNode() {
        return new InWorldNode(CABLE, pos);
    }

    @Override
    public InWorldNode[] cores() {
        InWorldNode[] cores = new InWorldNode[CORES];
        for (int i = 0; i < CORES; i++)
            cores[i] = core(i);
        return cores;
    }

    private void findPieces() {
        Map<BlockPos, CableTrayDevice> found = new LinkedHashMap<>();
        ArrayDeque<CableTrayDevice> todo = new ArrayDeque<>();
        found.put(pos, this);
        todo.add(this);
        BlockPos first = pos;
        while (!todo.isEmpty() && found.size() < MAX_PIECES) {
            CableTrayDevice piece = todo.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = piece.pos.relative(direction);
                if ((piece.sides >> direction.ordinal() & 1) == 0 || found.containsKey(next)
                        || !(deviceSD.getDevice(next) instanceof CableTrayDevice other) || (other.sides >> direction.getOpposite().ordinal() & 1) == 0)
                    continue;
                found.put(next, other);
                todo.add(other);
                if (next.compareTo(first) < 0)
                    first = next;
            }
        }
        for (CableTrayDevice piece : found.values()) {
            piece.leader = first;
            piece.pieces = found.size();
            piece.timer = INTERVAL;
        }
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        if (--timer <= 0)
            findPieces();
        cables.connect(this, (ServerLevel) level, bridges);
    }

    @Override
    public void postTick(SimulationResults results) {
        cables.measure(this, (ServerLevel) level, results);
        if (!level.isLoaded(pos))
            return;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CableTrayBlock) {
            int now = CableTrayBlock.sides(state);
            if (now != sides) {
                sides = now;
                timer = 0;
            }
        }
        for (int i = 0; i < 3; i++)
            volts[i].add(results.getVoltageAt(core(i), core(3)));
        if (be == null || be.isRemoved())
            be = level.getBlockEntity(pos) instanceof CableTrayBlockEntity found ? found : null;
        if (be != null)
            be.follow(new double[]{volts[0].get(), volts[1].get(), volts[2].get(), cables.count(), pieces});
    }

    @Override
    public void read(CompoundTag tag) {
        sides = tag.getInt("Sides");
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putInt("Sides", sides);
    }

    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}