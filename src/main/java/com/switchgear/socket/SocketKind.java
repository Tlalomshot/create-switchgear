package com.switchgear.socket;

import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import net.minecraft.core.Direction;

public enum SocketKind {
    THREE_PHASE("three_phase", 63, 3, new NodeConfigurator.Builder()
            .add(12, 14.2f, 13).add(10, 14.2f, 13).add(8, 14.2f, 13).add(6, 14.2f, 13).add(4, 14.2f, 13)
            .add(8, 1.8f, 13).add(8, 6.5f, 8.5f).simple(Direction.NORTH)),
    SINGLE_PHASE("single_phase", 16, 2, new NodeConfigurator.Builder()
            .add(10.5f, 12.2f, 14).add(8, 12.2f, 14).add(8, 12.2f, 14).add(8, 12.2f, 14).add(5.5f, 12.2f, 14)
            .add(8, 3.8f, 14).add(8, 7.8f, 11).simple(Direction.NORTH));

    public final String id;
    /** Rated current. */
    public final int amps;
    /** Of the machines that fit. */
    public final int machineNodes;
    public final NodeConfigurator nodes;

    SocketKind(String id, int amps, int machineNodes, NodeConfigurator nodes) {
        this.id = id;
        this.amps = amps;
        this.machineNodes = machineNodes;
        this.nodes = nodes;
    }

    /** Whether the socket has this core of L1, L2, L3, N, PE. */
    public boolean hasCore(int core) {
        return this == THREE_PHASE || core == 0 || core > 2;
    }

    /** Core that feeds a terminal of the machine. */
    public int coreFor(int machineNode) {
        return this == THREE_PHASE || machineNode == 0 ? machineNode : 3;
    }
}