package com.switchgear.test;

import com.mojang.logging.LogUtils;
import com.switchgear.Switchgear;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldKind;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/** Sirens on a wall, a floor and a ceiling, with their terminals and shapes, and whether the sound plays. */
@EventBusSubscriber(modid = TestMod.ID, value = Dist.CLIENT)
public class SirenShots {
    private static final BlockPos WALL = new BlockPos(0, -58, 0);
    private static final BlockPos FLOOR = new BlockPos(-2, -59, 0);
    private static final BlockPos CEILING = new BlockPos(-4, -58, 0);
    private static SoundInstance sound;
    private static int ticks = -1;

    @SubscribeEvent
    public static void played(PlaySoundEvent event) {
        if (event.getOriginalSound().getLocation().equals(Switchgear.rl("siren")))
            sound = event.getOriginalSound();
    }

    private static void place(net.minecraft.world.level.Level level, BlockPos pos, Direction facing, int signal) {
        level.setBlock(pos, Switchgear.FIELD.get(FieldKind.SIREN).get().defaultBlockState().setValue(FieldBlock.FACING, facing).setValue(FieldBlock.SIGNAL, signal), 3);
    }

    /** The client of the tests is silent, and nothing plays then. */
    private static void volume(double volume) {
        Minecraft.getInstance().options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(volume);
    }

    private static void sound(String when, boolean expected) {
        boolean active = sound != null && Minecraft.getInstance().getSoundManager().isActive(sound);
        LogUtils.getLogger().info("[siren] {} {}: {}", active == expected ? "ok" : "WRONG", when, active);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!"siren".equals(System.getProperty("switchgear.shots")) || !Shots.ready())
            return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks > 60 && ticks < 90)
            for (BlockPos pos : new BlockPos[]{WALL, FLOOR, CEILING}) {
                var state = mc.level.getBlockState(pos);
                if (!(state.getBlock() instanceof FieldBlock block))
                    continue;
                for (var node : block.getNodePositions(mc.level, pos, state).entrySet())
                    Outliner.getInstance().showAABB(pos + "n" + node.getKey(), AABB.ofSize(node.getValue().add(Vec3.atLowerCornerOf(pos)), 0.1, 0.1, 0.1)).colored(node.getKey() == 0 ? 0xffff40 : 0x40ffff).lineWidth(1 / 128f);
            }
        switch (ticks) {
            case 20 -> volume(0.02);
            case 30 -> Shots.server(level -> {
                for (BlockPos support : new BlockPos[]{WALL.south(), FLOOR.below(), CEILING.above()})
                    level.setBlockAndUpdate(support, Blocks.SMOOTH_STONE.defaultBlockState());
                place(level, WALL, Direction.NORTH, 0);
                place(level, FLOOR, Direction.UP, 0);
                place(level, CEILING, Direction.DOWN, 0);
            });
            case 50 -> { mc.options.hideGui = false; Shots.look(-1.5, -56.6, -2.2, 0, 38); }
            case 80 -> Shots.shot("sr_uclar");
            case 81 -> Shots.look(-2.6, -57.4, 1.2, 160, 38);
            case 88 -> Shots.shot("sr_arka");
            // Only here, the server would switch it off again.
            case 95 -> place(mc.level, WALL, Direction.NORTH, 1);
            case 125 -> { sound("with power", true); Shots.shot("sr_oterken"); }
            // Longer than the first four buffers
            case 260 -> { sound("after 8 s", true); place(mc.level, WALL, Direction.NORTH, 0); }
            case 275 -> sound("running down", true);
            case 330 -> { sound("without power", false); LogUtils.getLogger().info("[siren] done"); }
            case 332 -> volume(0);
            case 335 -> mc.stop();
            default -> { }
        }
    }
}
