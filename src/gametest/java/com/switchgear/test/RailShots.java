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
            case 156 -> mc.stop();
            default -> { }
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