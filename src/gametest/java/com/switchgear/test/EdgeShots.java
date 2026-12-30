package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.switchgear.device.PanelDevice;
import com.switchgear.duct.Edge;
import com.switchgear.duct.PanelDucts;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Ducts at the very edge of a cabinet, where its walls are. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class EdgeShots {
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"edge".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(EdgeShots::build);
            case 30 -> { mc.options.hideGui = true; Shots.look(1.0, -59.1, -1.7, 0, 8); }
            case 40 -> Shots.server(EdgeShots::wire);
            case 65 -> Shots.shot("kenar_1");
            case 66 -> Shots.look(2.9, -59.3, -0.5, 40, 12);
            case 80 -> Shots.shot("kenar_2");
            case 81 -> Shots.look(2.5, -58.3, -0.4, 35, 40);
            case 95 -> Shots.shot("kenar_3");
            case 96 -> { Shots.server(level -> { for (Edge edge : Edge.values()) PanelDucts.cover(PanelDucts.panel(level, at(0, 0)), edge, true, true); }); Shots.look(1.0, -59.1, -1.7, 0, 8); }
            case 115 -> Shots.shot("kenar_4");
            case 116 -> Shots.look(2.5, -59.3, -0.5, 20, 12);
            case 130 -> Shots.shot("kenar_5");
            // Without a rail, every panel has its own walls.
            case 131 -> Shots.look(6.0, -59.1, -1.7, 0, 8);
            case 145 -> Shots.shot("kenar_6");
            case 150 -> mc.stop();
            default -> { }
        }
    }

    static BlockPos at(int column, int row) {
        return new BlockPos(1 - column, -58 - row, 0);
    }

    static void build(ServerLevel level) {
        level.setDayTime(6000);
        for (int column = -5; column < 2; column++)
            for (int row = 0; row < 2; row++)
                if (column < -2 || column >= 0) {
                    level.setBlockAndUpdate(at(column, row).south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(at(column, row), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                }
        DuctShots.insert(level, at(0, 0), "mcb_4p", 8, 8);
        DuctShots.insert(level, at(1, 0), "aux_relay_24v", 8, 8);
        DuctShots.insert(level, at(0, 1), "soft_starter", 8, 8);
        DuctShots.insert(level, at(1, 1), "terminal_block", 8, 8);
        for (int row = 0; row < 2; row++) {
            PanelDucts.put(PanelDucts.panel(level, at(0, row)), Edge.LEFT);
            PanelDucts.put(PanelDucts.panel(level, at(1, row)), Edge.RIGHT);
        }
        for (int column = -5; column < 2; column++)
            if (column < -2 || column >= 0) {
                PanelDucts.put(PanelDucts.panel(level, at(column, 0)), Edge.TOP);
                PanelDucts.put(PanelDucts.panel(level, at(column, 0)), Edge.BOTTOM);
                PanelDucts.put(PanelDucts.panel(level, at(column, 1)), Edge.BOTTOM);
            }
        PanelDucts.put(PanelDucts.panel(level, at(-4, 0)), Edge.LEFT);
    }

    static void wire(ServerLevel level) {
        DyeColor[] colors = {DyeColor.BROWN, DyeColor.BLACK, DyeColor.LIGHT_GRAY, DyeColor.BLUE, DyeColor.RED, DyeColor.LIME};
        PanelDevice breaker = DuctShots.device(level, at(0, 0), true), relay = DuctShots.device(level, at(1, 0), true),
                starter = DuctShots.device(level, at(0, 1), true), terminals = DuctShots.device(level, at(1, 1), true);
        for (int i = 0; i < 4; i++) {
            DuctShots.connect(level, breaker, i, relay, i, colors[i]);
            DuctShots.connect(level, breaker, i, starter, 4 + i, colors[i]);
            DuctShots.connect(level, relay, i, terminals, 6 + i, colors[5 - i]);
            DuctShots.connect(level, starter, 4 + i, terminals, 8 + i, colors[(i + 2) % 6]);
        }
    }
}