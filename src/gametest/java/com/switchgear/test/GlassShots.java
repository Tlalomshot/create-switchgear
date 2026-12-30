package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.switchgear.Switchgear;
import com.switchgear.device.PanelDevice;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Wires, ducts and devices behind doors of glass, from many sides. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class GlassShots {
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"glass".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> { EdgeShots.build(level); more(level); });
            case 30 -> { mc.options.hideGui = true; Shots.look(1.0, -59.1, -3.0, 0, 8); }
            case 40 -> Shots.server(level -> { EdgeShots.wire(level); wire(level); });
            case 60 -> Shots.shot("cam_0");
            case 61 -> Shots.server(GlassShots::doors);
            case 85 -> Shots.shot("cam_1");
            case 86 -> Shots.look(3.4, -59.3, -2.2, 50, 12);
            case 100 -> Shots.shot("cam_2");
            case 101 -> Shots.look(-3.0, -59.6, -3.2, 0, 0);
            case 115 -> Shots.shot("cam_3");
            case 116 -> Shots.look(-1.0, -58.4, -9.5, 0, 6);
            case 130 -> Shots.shot("cam_4");
            case 131 -> { mc.options.hideGui = false; Shots.look(1.0, -59.6, -2.0, 0, 5); }
            case 145 -> Shots.shot("cam_5");
            case 146 -> { mc.options.hideGui = true; Shots.server(level -> { for (BlockPos door : new BlockPos[]{EdgeShots.at(0, 1).north(), EdgeShots.at(3, 1).north()}) DoorBlock.toggle(level, door, level.getBlockState(door)); }); Shots.look(-1.0, -59.4, -4.0, 0, 5); }
            case 170 -> Shots.shot("cam_6");
            case 171 -> Shots.look(3.0, -59.4, -2.6, 60, 8);
            case 185 -> Shots.shot("cam_7");
            case 186 -> { Shots.server(GlassShots::sides); Shots.look(-20.0, -55.0, -7.0, 0, 28); }
            case 205 -> Shots.shot("cam_8a");
            case 206 -> Shots.look(-13.0, -55.0, 2.0, 90, 28);
            case 215 -> Shots.shot("cam_8b");
            case 216 -> Shots.look(-20.0, -55.0, 10.0, 180, 28);
            case 225 -> Shots.shot("cam_8c");
            case 226 -> Shots.server(level -> { for (Direction side : Direction.Plane.HORIZONTAL) DoorBlock.toggle(level, front(side, 0, 0), level.getBlockState(front(side, 0, 0))); });
            case 245 -> Shots.shot("cam_8d");
            case 246 -> Shots.look(-27.0, -55.0, 2.0, -90, 28);
            case 255 -> Shots.shot("cam_8e");
            case 256 -> mc.stop();
            default -> { }
        }
    }

    private static final int[] COLUMNS = {0, 1, 3, 4};

    private static void more(ServerLevel level) {
        for (int column = 3; column < 5; column++)
            for (int row = 0; row < 2; row++) {
                level.setBlockAndUpdate(EdgeShots.at(column, row).south(), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(EdgeShots.at(column, row), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            }
        DuctShots.insert(level, EdgeShots.at(3, 0), "phase_lamps", 8, 8);
        DuctShots.insert(level, EdgeShots.at(4, 0), "plc", 8, 8);
        DuctShots.insert(level, EdgeShots.at(3, 1), "contactor_25a", 8, 8);
        DuctShots.insert(level, EdgeShots.at(4, 1), "thermistor_relay", 8, 8);
    }

    private static void wire(ServerLevel level) {
        PanelDevice[] all = new PanelDevice[4];
        for (int i = 0; i < 4; i++)
            all[i] = DuctShots.device(level, EdgeShots.at(3 + i % 2, i / 2), true);
        for (int i = 0; i < 4; i++) {
            DuctShots.connect(level, all[0], i, all[3], i, DyeColor.byId(i * 3 + 1));
            DuctShots.connect(level, all[1], i, all[3], 4 + i % 3, DyeColor.byId(i * 3 + 2));
        }
    }

    /** One door of a cabinet of two by two that looks to this side. */
    private static BlockPos front(Direction side, int x, int y) {
        return new BlockPos(-20, -60 + y, 2).relative(side, 4).relative(side.getClockWise(), x);
    }

    private static void sides(ServerLevel level) {
        for (int pass = 0; pass < 4; pass++)
            for (Direction side : Direction.Plane.HORIZONTAL)
                for (int i = 0; i < 4; i++) {
                    BlockPos door = front(side, i % 2, i / 2), panel = door.relative(side.getOpposite());
                    if (pass == 0) {
                        level.setBlockAndUpdate(panel.relative(side.getOpposite()), Blocks.SMOOTH_STONE.defaultBlockState());
                        level.setBlockAndUpdate(panel, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, side));
                    } else if (pass == 1)
                        level.setBlockAndUpdate(door, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, side));
                    else if (pass == 2)
                        level.setBlockAndUpdate(door, Block.updateFromNeighbourShapes(level.getBlockState(door), level, door));
                    else
                        Switchgear.DOOR.get().dress(level, door, DoorStyle.GLASS.set(new ItemStack(Switchgear.DOOR.get())));
                }
    }

    private static void doors(ServerLevel level) {
        for (int pass = 0; pass < 3; pass++)
            for (int column : COLUMNS)
                for (int row = 0; row < 2; row++) {
                    BlockPos door = EdgeShots.at(column, row).north();
                    if (pass == 0)
                        level.setBlockAndUpdate(door, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
                    else if (pass == 1)
                        level.setBlockAndUpdate(door, Block.updateFromNeighbourShapes(level.getBlockState(door), level, door));
                    else
                        Switchgear.DOOR.get().dress(level, door, DoorStyle.GLASS.set(new ItemStack(Switchgear.DOOR.get())));
                }
    }
}