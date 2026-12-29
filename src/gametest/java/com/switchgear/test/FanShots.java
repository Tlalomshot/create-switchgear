package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.switchgear.door.DoorBlockEntity;
import com.switchgear.door.DoorDevice;
import com.switchgear.door.FanKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The fans on doors: the weak one, and the strong ones next to it. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class FanShots {
    private static final FanKind[] SHOWN = {FanKind.AC_400, FanKind.STRONG_DC_24, FanKind.STRONG_AC_120, FanKind.STRONG_AC_230, FanKind.STRONG_AC_400};
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"fans".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks == 20)
            Shots.server(level -> {
                level.setDayTime(6000);
                for (int i = 0; i < SHOWN.length; i++) {
                    BlockPos panel = new BlockPos(-i, -59, 0);
                    level.setBlockAndUpdate(panel.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                    level.setBlockAndUpdate(panel, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, Direction.NORTH));
                    level.setBlockAndUpdate(panel.north(), Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
                }
                var inventory = level.players().getFirst().getInventory();
                int slot = 0;
                for (FanKind kind : SHOWN)
                    inventory.setItem(slot++, Switchgear.FANS.get(kind).toStack());
                inventory.selected = 8;
            });
        if (ticks == 40)
            Shots.server(level -> {
                for (int i = 0; i < SHOWN.length; i++) {
                    BlockPos door = new BlockPos(-i, -59, -1);
                    level.getBlockState(door).useItemOn(Switchgear.FANS.get(SHOWN[i]).toStack(), level, level.players().getFirst(), net.minecraft.world.InteractionHand.MAIN_HAND,
                            new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(door).add(0.5, 0.5, 13 / 16d), Direction.NORTH, door, false));
                    System.out.println("FAN " + SHOWN[i] + " -> " + DevicesSavedData.load(level).getDevice(door, DoorDevice.class).state.fan);
                }
            });
        if (ticks == 42)
            Shots.look(-1.5, -60.1, -3.4, 0, 0);
        if (ticks == 70)
            Shots.shot("fan_1_hepsi");
        if (ticks == 71)
            Shots.look(-3.4, -59.6, -2.5, -20, 18);
        if (ticks == 90) {
            // Turning, which they only do with power.
            for (int i = 0; i < SHOWN.length; i++) {
                DoorBlockEntity door = (DoorBlockEntity) mc.level.getBlockEntity(new BlockPos(-i, -59, -1));
                door.blades = door.prevBlades = 17;
            }
            Shots.shot("fan_2_yakin");
        }
        if (ticks == 95)
            mc.stop();
    }
}