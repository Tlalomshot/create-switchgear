package com.switchgear.test;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.switchgear.Switchgear;
import com.switchgear.client.SliderClient;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.DoorStyle;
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

/** A cabinet of two by three doors in every look, closed and open, and the choice. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class DoorStyleShots {
    private static int ticks = -1;

    private static BlockPos door(int cabinet, int x, int y) {
        return new BlockPos(-cabinet % 4 * 3 - x, -59 + y + cabinet / 4 * 4, -1 + cabinet / 4 * 3);
    }

    private static void each(ServerLevel level, java.util.function.BiConsumer<Integer, BlockPos> what) {
        for (int c = 0; c < DoorStyle.values().length; c++)
            for (int x = 0; x < 2; x++)
                for (int y = 0; y < 3; y++)
                    what.accept(c, door(c, x, y));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"doorstyle".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 20 -> Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                each(level, (c, door) -> {
                    level.setBlockAndUpdate(door.south(2), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(door.south(), CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                    for (double at : new double[]{4, 8, 12})
                        Shots.insert(level, player, door.south(), Switchgear.DEVICES.get("mcb_1p").toStack(), at);
                });
                each(level, (c, door) -> level.setBlockAndUpdate(door, Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH)));
                each(level, (c, door) -> level.setBlockAndUpdate(door, Block.updateFromNeighbourShapes(level.getBlockState(door), level, door)));
                player.getInventory().setItem(0, new ItemStack(Switchgear.DOOR.get(), 4));
                player.getInventory().selected = 0;
            });
            case 40 -> Shots.server(level -> each(level, (c, door) -> Switchgear.DOOR.get().dress(level, door, DoorStyle.values()[c].set(new ItemStack(Switchgear.DOOR.get())))));
            case 42 -> { mc.options.hideGui = true; Shots.look(-4.5, -58.0, -7.2, 0, -7); }
            case 70 -> Shots.shot("kapak_1_hepsi");
            case 71 -> Shots.look(-3.5, -59.0, -3.6, 0, 0);
            case 85 -> Shots.shot("kapak_2_yakin");
            case 86 -> Shots.look(-8.0, -59.0, -3.6, 0, 0);
            case 100 -> Shots.shot("kapak_3_yakin");
            case 101 -> Shots.server(level -> { for (int c = 0; c < 8; c++) DoorBlock.toggle(level, door(c, 0, 0), level.getBlockState(door(c, 0, 0))); });
            case 102 -> Shots.look(-4.5, -58.0, -7.2, 0, -7);
            case 125 -> Shots.shot("kapak_4_acik");
            case 126 -> { mc.options.hideGui = false; SliderClient.chooseVariant(mc, () -> ticks < 145); }
            case 135 -> Shots.shot("kapak_5_secim");
            // The same doors with things on them, and dyed where that is possible
            case 150 -> Shots.server(level -> {
                for (int c = 0; c < 8; c++)
                    DoorBlock.toggle(level, door(c, 0, 0), level.getBlockState(door(c, 0, 0)));
                each(level, (c, door) -> {
                    var state = DevicesSavedData.load(level).getDevice(door, DoorDevice.class).state;
                    DoorStyle style = DoorStyle.values()[c];
                    if (style.paintable)
                        state.color = net.minecraft.world.item.DyeColor.RED;
                    if (door.equals(door(c, 0, 1)))
                        state.hasLed = state.hasSwitch = true;
                    if (door.equals(door(c, 1, 1)))
                        state.fan = com.switchgear.door.FanKind.AC_230;
                    if (door.equals(door(c, 0, 2)))
                        state.upper = com.switchgear.door.DoorButton.values()[0];
                    Switchgear.DOOR.get().dress(level, door, style.set(new ItemStack(Switchgear.DOOR.get())));
                });
            });
            case 151 -> { mc.options.hideGui = true; Shots.look(-3.5, -59.0, -3.6, 0, 0); }
            case 180 -> Shots.shot("kapak_6_parcali");
            case 181 -> Shots.look(-4.5, -56.0, -2.2, 0, 0);
            case 195 -> Shots.shot("kapak_7_parcali_ust");
            case 200 -> mc.stop();
            default -> { }
        }
    }
}