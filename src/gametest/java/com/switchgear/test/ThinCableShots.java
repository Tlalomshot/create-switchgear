package com.switchgear.test;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.switchgear.Switchgear;
import com.switchgear.cable.CableKind;
import com.switchgear.cable.SplitCables;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketDevice;
import com.switchgear.socket.SocketKind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;
import java.util.Optional;

/** Cables with two, three, four and five cores next to each other, from terminal to terminal and from socket to socket. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class ThinCableShots {
    private static int ticks = -1;

    private static BlockPos socket(int i, boolean low) {
        return new BlockPos(3 - 2 * i, low ? -60 : -58, 0);
    }

    private static BlockPos motor(int i) {
        return new BlockPos(3 - 2 * i, -60, -3);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"thin".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -4; x <= 4; x++)
                    for (int y = -60; y <= -57; y++)
                        level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
                for (int i = 0; i < 4; i++) {
                    level.setBlockAndUpdate(socket(i, false), Switchgear.SOCKETS.get(SocketKind.THREE_PHASE).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH));
                    level.setBlockAndUpdate(motor(i), Switchgear.MOTORS.get(i < 2 ? MotorKind.SINGLE_1_5 : MotorKind.THREE_PHASE).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
                    var inventory = level.players().getFirst().getInventory();
                    inventory.setItem(i, Switchgear.CABLE_SPOOLS.get(CableKind.values()[i]).toStack());
                    inventory.setItem(4 + i, Switchgear.CABLE_PIECES.get(CableKind.values()[i]).toStack());
                }
            });
            case 35 -> Shots.server(level -> {
                for (int i = 0; i < 4; i++) {
                    CableKind kind = CableKind.values()[i];
                    int size = Math.min(kind.cores.size(), i < 2 ? 2 : 3);
                    int at = i;
                    List<InWorldNode> from = kind.cores.stream().map(core -> new InWorldNode(core, socket(at, false))).limit(size).toList();
                    List<InWorldNode> to = java.util.stream.IntStream.range(0, size).mapToObj(id -> new InWorldNode(id, motor(at))).toList();
                    System.out.println("THIN " + SplitCables.connect(level, kind, kind.cores.subList(0, size), from, to, Optional.empty(), Optional.empty()));
                }
                // The same from one cable terminal to the next.
                var wires = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(level);
                for (int i = 0; i < 3; i++)
                    wires.connect(new InWorldNode(SocketDevice.CABLE, socket(i, false)), new InWorldNode(SocketDevice.CABLE, socket(i + 1, false)), com.switchgear.cable.PanoWires.WHOLE.get(CableKind.values()[i]).get());
            });
            case 36 -> { mc.options.hideGui = false; Shots.look(0.5, -58.6, -6.6, 0, 8); }
            case 70 -> Shots.shot("ince_1");
            case 71 -> Shots.look(4.6, -58.6, -2.4, 40, 10);
            case 90 -> Shots.shot("ince_2");
            case 91 -> Shots.look(-2.6, -58.9, -1.8, 0, -5);
            case 110 -> Shots.shot("ince_3");
            case 111 -> Shots.look(2.5, -58.9, -1.8, 0, -5);
            case 130 -> Shots.shot("ince_4");
            case 135 -> mc.stop();
            default -> { }
        }
    }
}