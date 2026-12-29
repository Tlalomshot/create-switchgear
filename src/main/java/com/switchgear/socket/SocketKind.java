package com.switchgear.socket;

import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import net.minecraft.core.Direction;

public enum SocketKind {
    THREE_PHASE("three_phase", 63, 3, new NodeConfigurator.Builder()
            .add(12, 13.8f, 13).add(10, 13.8f, 13).add(8, 13.8f, 13).add(6, 13.8f, 13).add(4, 13.8f, 13)
            .add(8, 1.2f, 13).add(8, 7, 4.4f).simple(Direction.NORTH)),
    SINGLE_PHASE("single_phase", 16, 2, new NodeConfigurator.Builder()
            .add(10.5f, 12.8f, 14).add(8, 12.8f, 14).add(8, 12.8f, 14).add(8, 12.8f, 14).add(5.5f, 12.8f, 14)
            .add(8, 3.2f, 14).add(8, 8, 7.4f).simple(Direction.NORTH)),
    /** American outlet with its own protection. 7 and 8 are L and N behind it. */
    GFCI("gfci", 20, 2, new NodeConfigurator.Builder()
            .add(10.5f, 14.8f, 15).add(8, 14.8f, 15).add(8, 14.8f, 15).add(8, 14.8f, 15).add(5.5f, 14.8f, 15)
            .add(8, 1.2f, 15).add(8, 11, 9.4f).add(11, 1.2f, 15).add(5, 1.2f, 15).simple(Direction.NORTH));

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

    /** What fits into it. */
    public SocketKind plug() {
        return this == GFCI ? SINGLE_PHASE : this;
    }

    /** The last of its terminals. */
    int lastNode() {
        return this == GFCI ? GfciDevice.LOAD_N : SocketDevice.PLUG;
    }

    /** Core that feeds a terminal of the machine. */
    public int coreFor(int machineNode) {
        if (this == GFCI)
            return machineNode == 0 ? GfciDevice.LOAD_L : GfciDevice.LOAD_N;
        return this == THREE_PHASE || machineNode == 0 ? machineNode : 3;
    }
}