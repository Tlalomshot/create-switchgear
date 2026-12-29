package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.ArrayList;
import java.util.List;

/** Motors that strain: they shake, are never gone, and are a part of the terrain again later. And their sounds. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class ShakeShots {
    private static final BlockPos SOURCE = new BlockPos(3, -60, 2);
    /** Gets two phases only, so it strains until the end. */
    private static final BlockPos STUCK = new BlockPos(0, -60, 0);
    /** With 400 V it needs a long time to start. Three blocks long. */
    private static final BlockPos LONG = new BlockPos(-2, -60, 0);
    private static final BlockPos NORMAL = new BlockPos(-4, -60, 0);
    private static final List<SoundInstance> SOUNDS = new ArrayList<>();
    private static int ticks = -1;

    @SubscribeEvent
    public static void played(PlaySoundEvent event) {
        if (event.getOriginalSound().getLocation().getPath().startsWith("motor/"))
            SOUNDS.add(event.getOriginalSound());
    }

    private static MotorBlockEntity be(BlockPos pos) {
        return (MotorBlockEntity) Minecraft.getInstance().level.getBlockEntity(pos);
    }

    private static void report(String when) {
        StringBuilder text = new StringBuilder();
        for (BlockPos pos : new BlockPos[]{STUCK, LONG, NORMAL})
            text.append(String.format(java.util.Locale.ROOT, " | strain %.2f shake %.2f hidden %s speed %.0f", be(pos).strain(), be(pos).shake, be(pos).hidden, be(pos).getSpeed()));
        LogUtils.getLogger().info("[shake] {}{}", when, text);
        for (SoundInstance sound : SOUNDS)
            if (Minecraft.getInstance().getSoundManager().isActive(sound))
                LogUtils.getLogger().info("[shake] {} plays at {}, volume {}, pitch {}", sound.getLocation().getPath(), (int) Math.floor(sound.getX()), sound.getVolume(), sound.getPitch());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"shake".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        switch (ticks) {
            // The client of the tests is silent, and nothing plays then.
            case 20 -> mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.02);
            case 30 -> Shots.server(level -> {
                level.setDayTime(6000);
                for (int x = -7; x <= 5; x++)
                    for (int z = -4; z <= 5; z++)
                        level.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(SOURCE, Switchgear.SOURCE.get().defaultBlockState());
                MotorKind[] kinds = {MotorKind.KW_50, MotorKind.HV_132, MotorKind.KW_10};
                BlockPos[] places = {STUCK, LONG, NORMAL};
                for (int i = 0; i < 3; i++)
                    level.setBlockAndUpdate(places[i], Switchgear.MOTORS.get(kinds[i]).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH));
            });
            case 50 -> { mc.options.hideGui = true; Shots.look(-0.6, -57.9, 5.4, 160, 32); }
            case 78 -> { report("without power"); Shots.shot("t1_duran"); }
            case 80 -> Shots.server(level -> {
                for (int i = 0; i < 3; i++) {
                    if (i < 2)
                        Shots.connect(level, new InWorldNode(i, SOURCE), new InWorldNode(i, STUCK));
                    Shots.connect(level, new InWorldNode(i, SOURCE), new InWorldNode(i, LONG));
                    Shots.connect(level, new InWorldNode(i, SOURCE), new InWorldNode(i, NORMAL));
                }
            });
            case 110 -> { report("starting"); Shots.shot("t2_kalkis"); }
            case 111 -> Shots.shot("t3_kalkis");
            case 112 -> Shots.shot("t4_kalkis");
            case 330 -> { report("later"); Shots.shot("t5_calisiyor"); }
            // Removed while it shakes: the place has to be empty, and a new motor visible.
            case 331 -> Shots.server(level -> level.destroyBlock(STUCK, false));
            case 345 -> Shots.server(level -> level.setBlockAndUpdate(STUCK, Switchgear.MOTORS.get(MotorKind.KW_50).get().defaultBlockState().setValue(MotorBlock.FACING, Direction.NORTH)));
            case 365 -> { report("a new motor"); Shots.shot("t6_yeni"); }
            case 370 -> mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            case 374 -> mc.stop();
            default -> { }
        }
    }
}
