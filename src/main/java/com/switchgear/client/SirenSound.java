package com.switchgear.client;

import com.switchgear.Switchgear;
import com.switchgear.field.SirenWave;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;

/** Wails while the siren has power. After that its rotor runs down. */
public class SirenSound extends AbstractTickableSoundInstance {
    private static final ResourceLocation ID = Switchgear.rl("siren");
    /** [blocks] */
    private static final int RANGE = 48;
    /** [ticks] */
    private static final int RUN_DOWN = 32;

    private int sinceAlive;
    private int age;
    private int ending;

    private SirenSound(BlockPos pos) {
        super(SoundEvent.createVariableRangeEvent(ID), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        x = pos.getX() + 0.5;
        y = pos.getY() + 0.5;
        z = pos.getZ() + 0.5;
        volume = 1;
    }

    /** Called in every tick with power. @return the sound to call it with next time */
    public static Object keepAlive(Level level, BlockPos pos, Object before) {
        Minecraft mc = Minecraft.getInstance();
        // The worlds in the Ponder scenes are somewhere else.
        if (level != mc.level || !mc.gameRenderer.getMainCamera().getPosition().closerThan(Vec3.atCenterOf(pos), RANGE + 8))
            return before;
        SirenSound sound = (SirenSound) before;
        // It is gone when all sounds were stopped, or when there were too many.
        if (sound == null || sound.isStopped() || sound.ending > 0 || sound.age++ > 20 && !mc.getSoundManager().isActive(sound)) {
            sound = new SirenSound(pos);
            mc.getSoundManager().play(sound);
        }
        sound.sinceAlive = 0;
        return sound;
    }

    @Override
    public void tick() {
        if (ending == 0 && ++sinceAlive < 4)
            return;
        float part = ++ending / (float) RUN_DOWN;
        volume = Math.max(0, 1 - part);
        pitch = 1 - part * 0.5f;
        if (part >= 1)
            stop();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        sound = new Sound(ID, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, RANGE);
        return new WeighedSoundEvents(ID, "switchgear.subtitle.siren");
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return CompletableFuture.completedFuture(new Stream());
    }

    private static class Stream implements AudioStream {
        private static final AudioFormat FORMAT = new AudioFormat(SirenWave.RATE, 16, 1, true, false);
        private final SirenWave wave = new SirenWave();

        @Override
        public AudioFormat getFormat() {
            return FORMAT;
        }

        @Override
        public ByteBuffer read(int size) {
            ByteBuffer buffer = BufferUtils.createByteBuffer(size & ~1).order(ByteOrder.nativeOrder());
            while (buffer.hasRemaining())
                buffer.putShort((short) (wave.next() * 32_000));
            return buffer.flip();
        }

        @Override
        public void close() {
        }
    }
}
