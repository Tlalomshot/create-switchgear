package com.switchgear.test;

import com.switchgear.Switchgear;
import com.switchgear.client.SliderClient;
import com.switchgear.client.VariantScreen;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorStyle;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Every look of the motors, one row for each, and the button that chooses between them. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class MotorStyleShots {
    private static final MotorKind[] KINDS = {MotorKind.KW_3, MotorKind.KW_10, MotorKind.KW_50, MotorKind.SINGLE_1_5, MotorKind.SLIP_RING_50, MotorKind.DAHLANDER_10, MotorKind.HV_315};
    private static int ticks = -1;

    private static BlockPos pos(int style, int i) {
        return new BlockPos(12 - 2 * i, -60, 14 * style);
    }

    private static void at(double x, double y, double z, double a, double b, double c) {
        double dx = a - x, dy = b - y, dz = c - z;
        Shots.look(x, y - 1.62, z, (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"motorstyle".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks == 20)
            Shots.server(level -> {
                level.setDayTime(6000);
                var player = level.players().getFirst();
                player.getInventory().setItem(8, Switchgear.MOTORS.get(MotorKind.KW_20).toStack(4));
                for (int x = -4; x <= 16; x++)
                    for (int z = -8; z <= 64; z++)
                        level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
                for (MotorStyle style : MotorStyle.values())
                    for (int i = 0; i < KINDS.length; i++) {
                        level.setBlockAndUpdate(pos(style.ordinal(), i), Switchgear.MOTORS.get(KINDS[i]).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH)
                                .setValue(MotorStyle.PROPERTY, style).setValue(MotorBlock.ENCODER, i == 2));
                        if (i == 1 || i == 6) {
                            var be = (MotorBlockEntity) level.getBlockEntity(pos(style.ordinal(), i));
                            be.boxOpen = true;
                            be.sendData();
                        }
                    }
            });
        if (ticks == 30) {
            mc.options.hideGui = true;
            mc.options.fov().set(38);
        }
        int step = ticks - 50, shot = step / 12;
        if (step >= 0 && shot < 10) {
            int style = shot / 2;
            double z = 14 * style;
            if (step % 12 == 0 && shot % 2 == 0)
                at(8.4, -55.6, z - 7.6, 6.4, -59.7, z + 1);
            else if (step % 12 == 0)
                at(4.6, -55.6, z + 9.6, 6.4, -59.7, z + 1.2);
            if (step % 12 == 11)
                Shots.shot("n" + style + (shot % 2 == 0 ? "_on" : "_arka"));
        }
        if (step == 125) {
            mc.options.fov().set(70);
            mc.options.hideGui = false;
            mc.player.getInventory().selected = 8;
        }
        if (step == 130)
            SliderClient.chooseVariant(mc, () -> true);
        if (step > 131 && step < 175 && mc.screen instanceof VariantScreen screen) {
            var button = screen.lookButton();
            if (step == 134) {
                screen.mouseMoved(1, 1);
                screen.mouseMoved(screen.positionOf(2).x, screen.positionOf(2).y);
                LogUtils.getLogger().info("[style] over a motor: {}", screen.selected());
            }
            if (step == 138) {
                screen.mouseMoved(button.x, button.y);
                screen.mouseClicked(button.x, button.y, 0);
                LogUtils.getLogger().info("[style] over the button: {} {}", screen.selected(), screen.style());
            }
            if (step == 144)
                Shots.shot("n5_secim");
            if (step == 146) {
                for (int i = 0; i < 2; i++)
                    screen.mouseClicked(button.x, button.y, 0);
                screen.mouseMoved(screen.positionOf(4).x, screen.positionOf(4).y);
            }
            if (step == 152)
                Shots.shot("n6_secim");
            if (step == 154)
                screen.mouseClicked(screen.positionOf(4).x, screen.positionOf(4).y, 0);
        }
        if (step == 165)
            LogUtils.getLogger().info("[style] in the hand: {} {}", mc.player.getMainHandItem(), MotorStyle.of(mc.player.getMainHandItem()));
        if (step == 168)
            mc.stop();
    }
}
