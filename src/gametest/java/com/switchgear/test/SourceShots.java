package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The three phase source next to the battery it is modelled on. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class SourceShots {
    private static final BlockPos SOURCE = new BlockPos(0, -60, 0);
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"source".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        switch (++ticks) {
            case 40 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -5; x <= 4; x++)
                    for (int z = -4; z <= 4; z++)
                        level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.players().getFirst().setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
                level.setBlockAndUpdate(SOURCE, Switchgear.SOURCE.get().defaultBlockState());
                level.setBlockAndUpdate(SOURCE.east(2), CEEBlocks.CREATIVE_BATTERY.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.UP));
                level.setBlockAndUpdate(SOURCE.offset(-3, 0, 2), Switchgear.MOTORS.get(MotorKind.KW_10).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
            });
            case 50 -> Shots.server(level -> {
                for (int i = 0; i < 4; i++)
                    Shots.connect(level, new InWorldNode(i == 3 ? 4 : i, SOURCE), new InWorldNode(i, SOURCE.offset(-3, 0, 2)));
            });
            case 60 -> { mc.options.hideGui = true; Shots.look(0.6, -59.4, -2.6, 5, 38); }
            case 80 -> Shots.shot("y1_kaynak");
            case 81 -> { mc.options.hideGui = false; Shots.look(0.5, -60.9, -1.6, 0, 0); }
            case 100 -> Shots.shot("y2_voltaj");
            case 101 -> Shots.look(0.5, -61.3, -1.6, 0, 0);
            case 120 -> Shots.shot("y3_frekans");
            case 126 -> mc.stop();
            default -> { }
        }
    }
}