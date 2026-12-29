package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The bag of soil on a wall and on the side of a panel, as an item, and with goggles. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class GroundBagShots {
    private static final BlockPos PANEL = new BlockPos(0, -59, 0);
    private static final BlockPos ON_WALL = new BlockPos(-2, -59, 0);
    private static final BlockPos ON_PANEL = PANEL.east();
    private static final BlockPos BATTERY = new BlockPos(3, -60, 0);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"groundbag".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 30 -> Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
                player.getInventory().setItem(8, new ItemStack(Switchgear.FIELD.get(FieldKind.GROUND_BAG).get()));
                for (int x = -3; x <= 0; x++)
                    for (int y = -60; y <= -58; y++)
                        level.setBlockAndUpdate(new BlockPos(x, y, 1), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState());
                level.setBlockAndUpdate(PANEL, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                Shots.insert(level, player, PANEL, Switchgear.DEVICES.get("inverter").toStack(), 8);
                level.setBlockAndUpdate(ON_WALL, Switchgear.FIELD.get(FieldKind.GROUND_BAG).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(ON_PANEL, Switchgear.FIELD.get(FieldKind.GROUND_BAG).get().defaultBlockState().setValue(FieldBlock.FACING, Direction.EAST));
                level.setBlockAndUpdate(BATTERY, CEEBlocks.CREATIVE_BATTERY.getDefaultState());
            });
            case 45 -> Shots.server(level -> {
                DevicesSavedData.load(level).getDevice(BATTERY, CreativeBatteryDevice.class).voltage = 230;
                BlockPos rod = BATTERY.north(2);
                level.setBlockAndUpdate(rod.below(), Blocks.DIRT.defaultBlockState());
                level.setBlockAndUpdate(rod, CEEBlocks.GROUND_ROD.getDefaultState());
                ((com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock<?>) level.getBlockState(rod).getBlock()).ensureNodesExist(level, rod, level.getBlockState(rod));
                Shots.connect(level, new InWorldNode(0, BATTERY), new InWorldNode(0, rod));
                Shots.connect(level, new InWorldNode(1, BATTERY), new InWorldNode(0, ON_PANEL));
            });
            case 50 -> { mc.options.hideGui = true; Shots.look(-1.5, -60.05, -0.75, 0, 2); }
            case 80 -> Shots.shot("g1_duvar");
            case 81 -> Shots.look(2.1, -59.7, -1.0, 48, 14);
            case 95 -> Shots.shot("g2_pano");
            case 96 -> { mc.options.hideGui = false; mc.player.getInventory().selected = 8; Shots.look(2.4, -60.1, 0.5, 90, 2); }
            case 112 -> Shots.shot("g3_gozluk");
            case 113 -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            case 122 -> Shots.shot("g4_esya");
            case 126 -> mc.stop();
            default -> { }
        }
    }
}
