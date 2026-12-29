package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.device.FuseBaseDevice;
import com.switchgear.rail.DinRail;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Every device on its rail, some with combs. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class RailShots {
    private static final int TOP = -56;
    /** Rows of panels from left to right. Two names in one panel are neighbours on its rail. */
    private static final String[][] ROWS = {
            {"cable_entry", "rcd", "breaker_3p", "fuse_base", "smps_24v+smps_12v", "surge_arrester", "phase_lamps", "phase_relay"},
            {"contactor0", "contactor1", "contactor2", "thermal", "aux_relay_24v", "time_relay", "transformer_380_220+transformer_220_24", "transformer_380_12"},
            {"mccb", "soft_starter", "inverter", "plc", "busbar", "terminal_block", "transformer_3p_400_690_dry", ""}};
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"rail".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(RailShots::build);
            case 60 -> { mc.options.hideGui = true; Shots.look(-1, TOP - 1.4, -1.6, 0, 0); }
            case 72 -> Shots.shot("r1_sol_ust");
            case 73 -> Shots.look(-5, TOP - 1.4, -1.6, 0, 0);
            case 85 -> Shots.shot("r2_sag_ust");
            case 86 -> Shots.look(-1, TOP - 2.9, -1.6, 0, 0);
            case 98 -> Shots.shot("r3_sol_alt");
            case 99 -> Shots.look(-5, TOP - 2.9, -1.6, 0, 0);
            case 111 -> Shots.shot("r4_sag_alt");
            case 112 -> Shots.look(-0.6, TOP - 0.7, -0.75, -25, 32);
            case 124 -> Shots.shot("r5_tarak");
            case 125 -> Shots.look(-6.4, TOP - 2.9, -0.5, 15, 20);
            case 137 -> Shots.shot("r6_bos_ray");
            case 138 -> { mc.options.hideGui = false; mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); }
            case 150 -> Shots.shot("r7_esya");
            case 151 -> { mc.setScreen(null); mc.options.hideGui = true; Shots.server(RailShots::row); Shots.look(-1.5, -56.9, -2.0 + 20, 0, 0); }
            case 175 -> Shots.shot("r8_yan_yana");
            case 176 -> Shots.look(-3.4, -56.9, 18.6, -30, 15);
            case 188 -> Shots.shot("r9_yandan");
            // The middle one loses its rail, and gets its walls back.
            case 189 -> Shots.server(level -> DinRail.set((ElectricalPanelBlockEntity) level.getBlockEntity(new BlockPos(-1, -56, 20)), false));
            case 190 -> Shots.look(-1.5, -56.9, -2.0 + 20, 0, 0);
            case 205 -> Shots.shot("r10_raysiz");
            case 206 -> { Shots.server(level -> level.setDayTime(6000)); Shots.look(-1.5, -56.9, 23.2, 180, 0); }
            case 220 -> Shots.shot("r11_arka");
            case 221 -> Shots.look(-7.6, -57.6, 20.5 + 0.5, 90, 5);
            case 233 -> Shots.shot("r12_dogu");
            case 234 -> Shots.look(-15.0, -57.6, 22.8, 180, 5);
            case 246 -> Shots.shot("r13_guney");
            case 247 -> Shots.look(-22.2, -57.6, 20.0, -90, 5);
            case 259 -> Shots.shot("r14_bati");
            case 265 -> mc.stop();
            default -> { }
        }
    }

    /** Two rows, the upper one empty and partly painted, the lower one with the big relay. */
    private static void row(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        for (int column = 0; column < 4; column++)
            for (int y = 0; y < 2; y++) {
                BlockPos pos = new BlockPos(-column, -56 - y, 20);
                var panel = column < 2 ? CEEBlocks.ELECTRICAL_PANEL.getDefaultState() : net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("electroenergetics", "blue_electrical_panel")).defaultBlockState();
                level.setBlockAndUpdate(pos, panel.setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                // The other three directions, further away
                for (int d = 0; d < 3 && y == 0 && column < 2; d++) {
                    Direction facing = new Direction[]{Direction.EAST, Direction.SOUTH, Direction.WEST}[d];
                    BlockPos other = new BlockPos(-10 - 5 * d, -57, 20).relative(facing.getClockWise(), column);
                    level.setBlockAndUpdate(other, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, facing));
                    DinRail.set((ElectricalPanelBlockEntity) level.getBlockEntity(other), true);
                }
            }
        for (int column = 0; column < 4; column++)
            for (int y = 0; y < 2; y++) {
                BlockPos pos = new BlockPos(-column, -56 - y, 20);
                DinRail.set((ElectricalPanelBlockEntity) level.getBlockEntity(pos), true);
                if (y == 1)
                    Shots.insert(level, player, pos, Switchgear.DEVICES.get(new String[]{"shunt_reactor_5kvar", "line_reactor_500a", "harmonic_filter", "capacitor_5kvar_detuned"}[column]).toStack(), 5);
                if (y == 1 && column == 2 && DevicesSavedData.load(level).getDevice(pos, ElectricalPanelDevice.class).attachments[com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelSlot.FULL_SLOT.ordinal()] instanceof com.switchgear.device.HarmonicFilterDevice filter) {
                    filter.shown[0] = 7.4;
                    filter.shown[3] = 400;
                    filter.sendData();
                }
            }
    }

    private static ItemStack stack(String id) {
        if (id.startsWith("contactor"))
            return Switchgear.CONTACTORS.values().stream().toList().get(id.charAt(9) - '0').toStack();
        return switch (id) {
            case "rcd" -> Switchgear.RCDS.values().iterator().next().toStack();
            case "thermal" -> Switchgear.THERMAL_RELAY.toStack();
            default -> Switchgear.DEVICES.get(id).toStack();
        };
    }

    private static void build(ServerLevel level) {
        ServerPlayer player = level.players().getFirst();
        level.setDayTime(6000);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().mayfly = player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.getInventory().setItem(9, Switchgear.DIN_RAIL_ITEM.toStack());
        player.getInventory().setItem(10, Switchgear.COMB_BUSBAR.toStack());
        int item = 11;
        for (int x = -9; x <= 2; x++)
            for (int y = -60; y <= TOP + 1; y++)
                level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        for (int row = 0; row < ROWS.length; row++)
            for (int column = 0; column < ROWS[row].length; column++) {
                BlockPos pos = new BlockPos(1 - column, TOP - row, 0);
                level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                String[] ids = ROWS[row][column].split("\\+");
                if (!ROWS[row][column].startsWith("transformer_3p"))
                    DinRail.set((ElectricalPanelBlockEntity) level.getBlockEntity(pos), true);
                for (int i = 0; i < ids.length && !ids[i].isEmpty(); i++) {
                    Shots.insert(level, player, pos, stack(ids[i]), i == 0 && ids.length > 1 ? 11 : 5);
                    if (item < 36)
                        player.getInventory().setItem(item++, stack(ids[i]));
                }
                for (var attachment : DevicesSavedData.load(level).getDevice(pos, ElectricalPanelDevice.class).attachments) {
                    if (attachment instanceof ThreePoleAttachment device && row == 0 && column < 7)
                        device.comb = true;
                    if (attachment instanceof FuseBaseDevice fuses)
                        System.arraycopy(new int[]{63, 100, 160}, 0, fuses.links, 0, 3);
                }
                ((ElectricalPanelBlockEntity) level.getBlockEntity(pos)).sendData();
            }
    }
}