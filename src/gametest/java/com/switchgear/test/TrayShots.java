package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.tray.CableTrayBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The outlines of trays at a floor and a wall. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class TrayShots {
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"tray".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -2; x <= 2; x++)
                    for (int y = -60; y <= -58; y++)
                        level.setBlockAndUpdate(new BlockPos(x, y, 2), Blocks.SMOOTH_STONE.defaultBlockState());
                for (int x = -2; x <= 2; x++)
                    level.setBlockAndUpdate(new BlockPos(x, -60, 0), Switchgear.TRAY.get().defaultBlockState().setValue(CableTrayBlock.FACING, Direction.UP));
                level.setBlockAndUpdate(new BlockPos(0, -60, 1), Switchgear.TRAY.get().defaultBlockState().setValue(CableTrayBlock.FACING, Direction.UP));
                for (int y = -59; y <= -58; y++)
                    level.setBlockAndUpdate(new BlockPos(0, y, 1), Switchgear.TRAY.get().defaultBlockState().setValue(CableTrayBlock.FACING, Direction.NORTH));
                for (BlockPos pos : BlockPos.betweenClosed(-2, -60, 0, 2, -58, 1))
                    level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), 3);
            });
            case 25 -> Shots.look(0.2, -59.6, -1.6, 0, 48);
            case 45 -> Shots.shot("tava_1");
            case 46 -> Shots.look(0.5, -59.2, -1.2, 0, 8);
            case 65 -> Shots.shot("tava_2");
            case 70 -> mc.stop();
            default -> { }
        }
    }
}