package com.switchgear.motor;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * Sits behind the fan of a motor, and gives a voltage that grows with its speed. It has two terminals of its own next to
 * the terminal box.
 */
public class Encoder {
    /** Terminals, after all those of the motors. */
    public static final int S1 = 8;
    public static final int S2 = 9;
    /** [V/RPM] */
    public static final double VOLTS = 0.1;
    /** [Ohm] */
    static final double RESISTANCE = 100;

    private Encoder() {
    }

    static boolean isTerminal(int id) {
        return id == S1 || id == S2;
    }

    public static boolean isOn(BlockState state) {
        return state.getBlock() instanceof MotorBlock && state.getValue(MotorBlock.ENCODER);
    }

    static void addNodes(MotorKind kind, Direction facing, Map<Integer, Vec3> nodes) {
        for (int i = 0; i < 2; i++)
            nodes.put(S1 + i, com.switchgear.Turned.node(kind.encoder, facing, i));
    }

    static boolean isNear(MotorKind kind, BlockPos pos, BlockState state, BlockHitResult hit) {
        for (int i = 0; i < 2; i++)
            if (hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)).distanceTo(com.switchgear.Turned.node(kind.encoder, state.getValue(MotorBlock.FACING), i)) < 1.6 / 16)
                return true;
        return false;
    }

    static void putOn(ServerLevel level, BlockPos pos, BlockState state, Player player, ItemStack stack) {
        BlockState with = state.setValue(MotorBlock.ENCODER, true);
        level.setBlock(pos, with, Block.UPDATE_ALL);
        ((MotorBlock) with.getBlock()).ensureNodesExist(level, pos, with);
        if (!player.isCreative())
            stack.shrink(1);
        AllSoundEvents.WRENCH_ROTATE.playOnServer(level, pos, 0.7f, 1.4f);
        player.displayClientMessage(Component.translatable("switchgear.encoder.on"), true);
    }

    static void takeOff(ServerLevel level, BlockPos pos, BlockState state, Player player) {
        InfrastructureSavedData wires = InfrastructureSavedData.load(level);
        for (int id : new int[]{S1, S2}) {
            InWorldNode node = new InWorldNode(id, pos);
            if (!wires.hasNode(node))
                continue;
            for (var connection : List.copyOf(wires.getConnections(node)))
                wires.removeAndDropConnection(connection);
            wires.removeNode(node);
        }
        level.setBlock(pos, state.setValue(MotorBlock.ENCODER, false), Block.UPDATE_ALL);
        if (player != null && !player.isCreative())
            player.getInventory().placeItemBackInInventory(Switchgear.ENCODER.toStack());
        AllSoundEvents.WRENCH_REMOVE.playOnServer(level, pos, 0.7f, 1.4f);
    }
}
