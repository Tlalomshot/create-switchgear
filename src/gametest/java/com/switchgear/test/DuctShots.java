package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.client.WireDucts;
import com.switchgear.device.PanelDevice;
import com.switchgear.duct.Edge;
import com.switchgear.duct.PanelDucts;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Arrays;

/** A panel of three by three blocks with ducts, and the wires in them. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class DuctShots {
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"duct".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(DuctShots::build);
            case 30 -> { mc.options.hideGui = true; Shots.look(1.5, -58.2, -2.6, 0, 8); }
            case 40 -> Shots.server(DuctShots::wire);
            case 65 -> { LogUtils.getLogger().info("[kanal] {}", WireDucts.version); Shots.shot("kanal_1"); }
            case 66 -> Shots.server(level -> cover(level, true));
            case 80 -> Shots.shot("kanal_2");
            case 81 -> Shots.look(2.2, -58.6, -0.9, 0, -5);
            case 95 -> Shots.shot("kanal_3");
            case 96 -> { Shots.server(level -> cover(level, false)); Shots.look(3.4, -57.0, -0.9, 30, 30); }
            case 112 -> Shots.shot("kanal_4");
            case 113 -> { mc.options.hideGui = false; mc.player.getInventory().selected = 8; Shots.look(1.5, -58.4, -0.7, 0, 15); }
            case 128 -> Shots.shot("kanal_5");
            case 132 -> mc.stop();
            default -> { }
        }
    }

    private static BlockPos at(int column, int row) {
        // Seen from the front, the first column is on the left.
        return new BlockPos(2 - column, -58 - row + 1, 0);
    }

    static void insert(ServerLevel level, BlockPos pos, String id, double x, double y) {
        var stack = Switchgear.DEVICES.get(id).toStack();
        level.getBlockState(pos).useItemOn(stack, level, level.players().getFirst(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(pos).add(x / 16, y / 16, 11 / 16d), Direction.NORTH, pos, false));
    }

    static PanelDevice device(ServerLevel level, BlockPos pos, boolean upper) {
        return (PanelDevice) Arrays.stream(((ElectricalPanelBlockEntity) level.getBlockEntity(pos)).getAttachments())
                .filter(a -> a instanceof PanelDevice && (!a.slot.isHorizontal || upper == (a.slot.center.y > 0.5))).findFirst().orElseThrow();
    }

    private static void cover(ServerLevel level, boolean off) {
        PanelDucts.cover(PanelDucts.panel(level, at(0, 0)), Edge.BOTTOM, off, true);
        PanelDucts.cover(PanelDucts.panel(level, at(0, 0)), Edge.TOP, off, true);
    }

    private static void build(ServerLevel level) {
        level.setDayTime(6000);
        for (int column = 0; column < 4; column++)
            for (int row = 0; row < 3; row++) {
                level.setBlockAndUpdate(at(column, row).south(), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(at(column, row), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
            }
        for (int column = 0; column < 3; column++) {
            insert(level, at(column, 0), column == 2 ? "busbar_slim" : "terminal_block_slim", 8, 11);
            insert(level, at(column, 0), column == 2 ? "busbar_slim" : "terminal_block_slim", 8, 5);
            insert(level, at(column, 1), column == 0 ? "mcb_4p" : column == 1 ? "aux_relay_24v" : "soft_starter", 8, 8);
            insert(level, at(column, 2), column == 0 ? "cable_entry_slim" : column == 1 ? "terminal_block_slim" : "busbar_slim", 8, 11);
            insert(level, at(column, 2), "terminal_block_slim", 8, 5);
        }
        insert(level, at(3, 0), "aux_relay_24v", 8, 8);
        insert(level, at(3, 1), "smps_24v", 5, 8);
        insert(level, at(3, 2), "mcb_4p", 8, 8);
        // In all gaps, and up between the last two columns
        for (int column = 0; column < 4; column++) {
            PanelDucts.put(PanelDucts.panel(level, at(column, 0)), Edge.TOP);
            PanelDucts.put(PanelDucts.panel(level, at(column, 0)), Edge.BOTTOM);
            PanelDucts.put(PanelDucts.panel(level, at(column, 1)), Edge.BOTTOM);
        }
        for (int row = 0; row < 3; row++)
            PanelDucts.put(PanelDucts.panel(level, at(2, row)), Edge.RIGHT);
        PanelDucts.put(PanelDucts.panel(level, at(0, 1)), Edge.LEFT);        var inventory = level.players().getFirst().getInventory();
        inventory.setItem(8, new net.minecraft.world.item.ItemStack(Switchgear.WIRE_DUCT.get()));
        int slot = 0;
        for (String id : new String[]{"terminal_block", "terminal_block_slim", "busbar", "busbar_slim", "cable_entry", "cable_entry_slim", "cable_duct"})
            inventory.setItem(slot++, Switchgear.DEVICES.get(id).toStack());

    }

    private static void wire(ServerLevel level) {
        DyeColor[] colors = {DyeColor.BROWN, DyeColor.BLACK, DyeColor.LIGHT_GRAY, DyeColor.BLUE, DyeColor.LIME, DyeColor.RED};
        PanelDevice left = device(level, at(0, 0), true), middle = device(level, at(1, 0), true), bar = device(level, at(2, 0), true),
                breaker = device(level, at(0, 1), true), relay = device(level, at(1, 1), true), starter = device(level, at(2, 1), true),
                entry = device(level, at(0, 2), true), low = device(level, at(1, 2), true), lowBar = device(level, at(2, 2), true);
        for (int i = 0; i < 6; i++) {
            connect(level, left, 6 + i, i < 4 ? starter : relay, i % 4, colors[i]);
            connect(level, middle, 6 + i, low, i, colors[5 - i]);
        }
        for (int i = 0; i < 4; i++) {
            connect(level, breaker, 4 + i, entry, i + 1, colors[i]);
            connect(level, relay, 4 + i, lowBar, i, colors[3 + i % 3]);
        }
        connect(level, bar, 7, lowBar, 4, colors[3]);
        connect(level, bar, 9, breaker, 0, colors[3]);
    }

    static void connect(ServerLevel level, PanelDevice a, int i, PanelDevice b, int k, DyeColor color) {
        InfrastructureSavedData.load(level).connect(a.node(i), b.node(k), CEEWireTypes.COLORED_WIRES[color.ordinal()].get());
    }
}