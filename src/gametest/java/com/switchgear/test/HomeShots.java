package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEItems;
import com.switchgear.Switchgear;
import com.switchgear.home.HomePanelBlock;
import com.switchgear.home.HomePanelKind;
import com.switchgear.rcd.RcdType;
import com.switchgear.socket.GfciBlock;
import com.switchgear.socket.SocketBlock;
import com.switchgear.socket.SocketKind;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The panels for homes, empty, with breakers, and closed, and the outlet with the two buttons. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class HomeShots {
    private static int ticks = -1;

    /** @param x of the right column, as one looks at it from the north */
    private static void build(ServerLevel level, HomePanelKind kind, int x, int width, int height) {
        for (int i = 0; i < width; i++)
            for (int y = 0; y < height; y++)
                level.setBlockAndUpdate(new BlockPos(x + i, -59 + y, 0), Switchgear.HOME_PANELS.get(kind).get().defaultBlockState().setValue(HomePanelBlock.FACING, Direction.NORTH));
        for (int i = 0; i < width; i++)
            for (int y = 0; y < height; y++) {
                BlockPos pos = new BlockPos(x + i, -59 + y, 0);
                level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos));
            }
    }

    private static void put(ServerLevel level, int x, int y, ItemStack item, double... at) {
        for (double one : at)
            Shots.insert(level, level.players().getFirst(), new BlockPos(x, -59 + y, 0), item.copy(), one);
    }

    private static void toggle(ServerLevel level, int x) {
        BlockPos pos = new BlockPos(x, -59, 0);
        ((HomePanelBlock) level.getBlockState(pos).getBlock()).toggle(level, pos, level.getBlockState(pos));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"home".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        switch (ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -3; x <= 24; x++)
                    for (int y = -60; y <= -56; y++)
                        level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.WHITE_CONCRETE.defaultBlockState());
                ItemStack theirs = new ItemStack(CEEItems.MINIATURE_CIRCUIT_BREAKER.get()), ours = Switchgear.DEVICES.get("mcb_1p").toStack();
                double[] three = {4, 8, 12};
                build(level, HomePanelKind.CONSUMER_UNIT, 0, 2, 2);
                put(level, 1, 1, Switchgear.RCDS.get(RcdType.LIFE).toStack(), 7.2);
                put(level, 0, 1, ours, three);
                put(level, 1, 0, theirs, three);
                put(level, 0, 0, ours, 12);
                build(level, HomePanelKind.APARTMENT, 6, 2, 2);
                put(level, 7, 1, new ItemStack(CEEBlocks.ENERGY_METER.get()), 7.2);
                put(level, 6, 1, new ItemStack(CEEBlocks.ENERGY_METER.get()), 7.2);
                put(level, 7, 0, ours, three);
                put(level, 6, 0, theirs, three);
                build(level, HomePanelKind.LOAD_CENTER, 12, 1, 2);
                put(level, 12, 1, Switchgear.DEVICES.get("mccb").toStack(), 7.2);
                put(level, 12, 0, theirs, three);
                for (int i = 0; i < 3; i++)
                    level.setBlockAndUpdate(new BlockPos(17 + i, -59, 0), Switchgear.SOCKETS.get(SocketKind.GFCI).get().defaultBlockState()
                            .setValue(SocketBlock.FACING, Direction.NORTH).setValue(GfciBlock.TRIPPED, i == 0));
                var inventory = level.players().getFirst().getInventory();
                int slot = 0;
                for (var panel : Switchgear.HOME_PANELS.values())
                    inventory.setItem(slot++, panel.toStack());
                inventory.setItem(slot++, Switchgear.SOCKETS.get(SocketKind.GFCI).toStack());
                inventory.setItem(slot++, Switchgear.WIRING_GUIDE.toStack());
                inventory.selected = 8;
            });
            case 30 -> mc.options.fov().set(60);
            case 40 -> Shots.look(1.9, -59.3, -1.9, 14, 8);
            case 60 -> Shots.shot("v1_daire");
            case 61 -> Shots.look(7.9, -59.3, -1.9, 14, 8);
            case 75 -> Shots.shot("v2_apartman");
            case 76 -> Shots.look(13.2, -59.4, -1.7, 20, 8);
            case 90 -> Shots.shot("v3_amerikan");
            case 91 -> { mc.options.hideGui = true; Shots.look(18.5, -60.1, -0.9, 0, 0); }
            case 105 -> Shots.shot("v4_gfci");
            case 106 -> Shots.server(level -> { toggle(level, 0); toggle(level, 6); toggle(level, 12); });
            case 107 -> Shots.look(1.9, -59.3, -1.9, 14, 8);
            case 125 -> Shots.shot("v5_daire_kapali");
            case 126 -> Shots.look(7.9, -59.3, -1.9, 14, 8);
            case 140 -> Shots.shot("v6_apartman_kapali");
            case 141 -> Shots.look(13.2, -59.4, -1.7, 20, 8);
            case 155 -> Shots.shot("v7_amerikan_kapali");
            case 156 -> { mc.options.fov().set(70); mc.options.hideGui = false; mc.stop(); }
            default -> { }
        }
    }
}
