package com.switchgear.client;

import com.switchgear.cable.PanoWires;
import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.WireType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.Map;

/** Takes cables off the screen whose end is gone for a while, so that none is left hanging in the air. */
public class CableSweeper {
    private static final int INTERVAL = 20;
    /** Block entities may arrive later than the cables. */
    private static final int PATIENCE = 3;
    private static final Map<InWorldNodeConnection, Integer> suspects = new HashMap<>();

    public static void tick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            suspects.clear();
            return;
        }
        if (level.getGameTime() % INTERVAL != 0)
            return;
        Map<InWorldNodeConnection, Integer> before = new HashMap<>(suspects);
        suspects.clear();
        for (var wire : WireRenderer.getAllConnections()) {
            WireType type = wire.getSecond().wireType();
            if (type != PanoWires.FIVE_CORE.get() && type != PanoWires.CORD.get())
                continue;
            InWorldNodeConnection connection = wire.getFirst();
            if (isThere(level, connection.node1()) && isThere(level, connection.node2()))
                continue;
            int checks = before.getOrDefault(connection, 0) + 1;
            if (checks < PATIENCE)
                suspects.put(connection, checks);
            else
                WireRenderer.removeConnections(connection);
        }
    }

    private static boolean isThere(ClientLevel level, InWorldNode node) {
        BlockPos pos = node.sourcePos();
        if (!level.isLoaded(pos))
            return true;
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof ElectricalDeviceBlock<?> block && block.getNodePositions(level, pos, state).containsKey(node.id());
    }
}