package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.client.NamePlateScreen;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorStyle;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The plates of some motors, from near and as a picture. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class NamePlateShots {
    private static final MotorKind[] SCREENS = {MotorKind.KW_10, MotorKind.HV_75, MotorKind.KW_3, MotorKind.SYNCHRONOUS_20, MotorKind.DAHLANDER_10, MotorKind.SINGLE_1_5, MotorKind.SLIP_RING_50};
    private static int ticks = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"plate".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks == 20)
            Shots.server(level -> {
                level.setDayTime(6000);
                // Seen from their side, one above the other
                MotorKind[] kinds = {MotorKind.KW_10, MotorKind.KW_10, MotorKind.KW_10, MotorKind.KW_10, MotorKind.KW_10};
                for (int i = 0; i < 5; i++)
                    level.setBlockAndUpdate(new BlockPos(0, -60 + i % 2, 2 * i), Switchgear.MOTORS.get(kinds[i]).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH).setValue(MotorStyle.PROPERTY, MotorStyle.values()[i]));
                level.setBlockAndUpdate(new BlockPos(0, -60, 14), Switchgear.MOTORS.get(MotorKind.HV_315).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
                level.setBlockAndUpdate(new BlockPos(0, -60, 20), Switchgear.MOTORS.get(MotorKind.SINGLE_1_5).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.SOUTH));
            });
        if (ticks == 30) {
            mc.options.hideGui = true;
            Shots.look(2.2, -61.0, 8.9, 90, 3);
        }
        if (ticks == 50)
            Shots.shot("plaka_1");
        if (ticks == 51)
            Shots.look(1.5, -61.0, 0.55, 90, 2);
        if (ticks == 68)
            Shots.shot("plaka_2");
        if (ticks == 69)
            Shots.look(2.4, -61.0, 15.2, 90, 5);
        if (ticks == 86)
            Shots.shot("plaka_3");
        if (ticks == 87) {
            mc.options.hideGui = false;
            Shots.look(1.7, -61.09, 0.6, 90, 0);
        }
        if (ticks == 100 && mc.hitResult instanceof BlockHitResult hit) {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            LogUtils.getLogger().info("[plaka] a click at {} opens {}", hit.getLocation(), mc.screen);
        }
        int step = ticks - 106;
        if (step >= 0 && step / 6 < SCREENS.length) {
            if (step % 6 == 0 && step > 0)
                mc.setScreen(new NamePlateScreen(SCREENS[step / 6], new BlockPos(step, 3, 7)));
            if (step % 6 == 4)
                Shots.shot("etiket_" + step / 6);
        }
        if (step == 6 * SCREENS.length + 3)
            mc.stop();
    }
}