package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.switchgear.Switchgear;
import com.switchgear.client.SliderClient;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.socket.GfciBlock;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketKind;
import com.switchgear.socket.SocketStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Both looks of the sockets next to a panel, empty, tripped and with real plugs. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class SocketStyleShots {
    private static int ticks = -1;

    /** The zinc ones are the upper row. */
    private static BlockPos at(SocketStyle style, int i) {
        return new BlockPos(-i, style == SocketStyle.ZINC ? -57 : -58, 0);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"sockets".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                var inventory = level.players().getFirst().getInventory();
                int slot = 0;
                for (SocketStyle style : SocketStyle.values()) {
                    for (int i = -1; i < 5; i++)
                        level.setBlockAndUpdate(at(style, i).south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(at(style, -1), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                    for (SocketKind kind : SocketKind.values()) {
                        var state = Switchgear.SOCKETS.get(kind).get().defaultBlockState().setValue(SocketBlock.FACING, Direction.NORTH).setValue(SocketStyle.PROPERTY, style);
                        level.setBlockAndUpdate(at(style, kind.ordinal()), state);
                        if (kind == SocketKind.GFCI)
                            level.setBlock(at(style, 3), state.setValue(GfciBlock.TRIPPED, true), 2);
                    }
                    for (SocketKind kind : new SocketKind[]{SocketKind.SINGLE_PHASE, SocketKind.THREE_PHASE})
                        inventory.setItem(slot++, style.set(Switchgear.PLUGS.get(kind).toStack()));
                }
                for (SocketStyle style : SocketStyle.values())
                    for (SocketKind kind : SocketKind.values())
                        if (slot < 9)
                            inventory.setItem(slot++, style.set(Switchgear.SOCKETS.get(kind).toStack()));
                inventory.selected = 0;
            });
            case 25 -> { mc.options.hideGui = true; Shots.look(-0.6, -58.6, -2.6, 12, 0); }
            case 50 -> Shots.shot("priz_1_bos");
            case 51 -> Shots.server(level -> {
                var player = level.players().getFirst();
                for (SocketStyle style : SocketStyle.values())
                    for (SocketKind kind : SocketKind.values()) {
                        boolean three = kind == SocketKind.THREE_PHASE;
                        BlockPos motor = new BlockPos(3 - kind.ordinal() * 3, -60, style == SocketStyle.ZINC ? -6 : -3), socket = at(style, kind.ordinal());
                        level.setBlockAndUpdate(motor, Switchgear.MOTORS.get(three ? MotorKind.KW_10 : MotorKind.SINGLE_1_5).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
                        ItemStack plug = Switchgear.PLUGS.get(three ? SocketKind.THREE_PHASE : SocketKind.SINGLE_PHASE).toStack();
                        plug.set(Switchgear.PLUG_MACHINE.get(), motor);
                        level.getBlockState(socket).useItemOn(plug, level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(socket).add(0, 0.3, 0), Direction.NORTH, socket, false));
                    }
            });
            case 80 -> Shots.shot("priz_2_fisli");
            case 81 -> Shots.look(-2.6, -58.3, -1.7, -38, 12);
            case 95 -> Shots.shot("priz_3_yandan");
            case 96 -> { mc.options.hideGui = false; Shots.look(0.5, -58.6, -2.2, 180, 0); }
            case 110 -> Shots.shot("priz_4_elde");
            case 111 -> SliderClient.chooseVariant(mc, () -> ticks < 125);
            case 120 -> Shots.shot("priz_5_secim");
            case 130 -> mc.stop();
            default -> { }
        }
    }
}