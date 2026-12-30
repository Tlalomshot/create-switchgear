package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.switchgear.Switchgear;
import com.switchgear.cable.CableDraft;
import com.switchgear.cable.SplitCables;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketKind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Five core cables between single terminals: from a contactor to a motor and from there to a socket, and one that is being connected. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class SplitCableShots {
    private static final BlockPos PANEL = new BlockPos(1, -59, 0), SOCKET = new BlockPos(-3, -59, 0), MOTOR = new BlockPos(-1, -60, -2);
    private static int ticks = -1;

    /** The lower terminals of the contactor, from the left */
    private static List<InWorldNode> lower(ServerLevel level) {
        var state = level.getBlockState(PANEL);
        Map<Integer, Vec3> nodes = ((ElectricalDeviceBlock<?>) state.getBlock()).getNodePositions(level, PANEL, state);
        double low = nodes.values().stream().mapToDouble(at -> at.y).min().orElseThrow();
        return nodes.entrySet().stream().filter(e -> e.getValue().y < low + 0.05).sorted(Comparator.comparingDouble(e -> -e.getValue().x)).limit(3).map(e -> new InWorldNode(e.getKey(), PANEL)).toList();
    }

    private static List<InWorldNode> nodes(BlockPos pos, int... ids) {
        return java.util.Arrays.stream(ids).mapToObj(id -> new InWorldNode(id, pos)).toList();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"split".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -4; x <= 2; x++)
                    for (int y = -60; y <= -58; y++)
                        level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                Shots.insert(level, level.players().getFirst(), PANEL, Switchgear.CONTACTORS.get(com.switchgear.contactor.ContactorSize.A25).toStack(), 8);
                level.setBlockAndUpdate(SOCKET, Switchgear.SOCKETS.get(SocketKind.THREE_PHASE).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(MOTOR, Switchgear.MOTORS.get(MotorKind.KW_10).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
            });
            case 35 -> Shots.server(level -> {
                var motor = nodes(MOTOR, 0, 1, 2);
                System.out.println("SPLIT " + SplitCables.connect(level, com.switchgear.cable.CableKind.FIVE, List.of(0, 1, 2), lower(level), motor, Optional.empty(), Optional.empty())
                        + " " + SplitCables.connect(level, com.switchgear.cable.CableKind.FIVE, List.of(0, 1, 2, 3, 4), nodes(SOCKET, 0, 1, 2, 3, 4), nodes(new BlockPos(MOTOR), 0, 1, 2, 3, 4), Optional.empty(), Optional.empty()));
                MotorBlockEntity be = (MotorBlockEntity) level.getBlockEntity(MOTOR);
                be.boxOpen = true;
                be.sendData();
                ItemStack spool = Switchgear.CABLE_SPOOL.toStack();
                spool.set(Switchgear.CABLE_DRAFT.get(), new CableDraft(Optional.empty(), nodes(MOTOR, 0, 1), List.of(0, 1), false, List.of(), List.of(), com.switchgear.cable.CableKind.FIVE));
                level.players().getFirst().getInventory().setItem(0, spool);
                level.players().getFirst().getInventory().selected = 0;
            });
            case 36 -> { mc.options.hideGui = true; Shots.look(-0.6, -58.6, -4.6, 0, 18); }
            case 70 -> Shots.shot("damar_1_genel");
            case 71 -> Shots.look(1.5, -59.6, -1.5, 0, 8);
            case 90 -> Shots.shot("damar_2_kontaktor");
            case 91 -> Shots.look(-2.4, -58.9, -1.2, 0, 15);
            case 110 -> Shots.shot("damar_3_priz");
            case 111 -> { mc.options.hideGui = false; Shots.look(-0.5, -60.0, -0.9, 180, 55); }
            case 130 -> Shots.shot("damar_4_motor");
            case 135 -> mc.stop();
            default -> { }
        }
    }
}