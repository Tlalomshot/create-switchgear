package com.switchgear.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorWave;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;

/** One of the layers of a motor. It only takes a channel while it can be heard. */
public class MotorSound extends AbstractTickableSoundInstance {
    private static final float SILENT = 0.004f;

    private final int range;
    private float wantedVolume;
    private float wantedPitch;
    private int sinceAlive;
    private int age;

    private MotorSound(MotorWave wave, BlockPos pos, int range, float pitch) {
        super(SoundEvent.createVariableRangeEvent(id(wave)), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.range = range;
        x = pos.getX() + 0.5;
        y = pos.getY() + 0.5;
        z = pos.getZ() + 0.5;
        looping = wave.loops();
        delay = 0;
        volume = 0;
        this.pitch = pitch;
    }

    private static ResourceLocation id(MotorWave wave) {
        return Switchgear.rl("motor/" + wave.name().toLowerCase(Locale.ROOT));
    }

    /** Called in every tick. @param sounds one for every wave, or null */
    public static void tick(MotorBlockEntity be, Object[] sounds) {
        Minecraft mc = Minecraft.getInstance();
        double watts = be.kind().watts;
        int range = MotorWave.range(watts);
        // The worlds in the Ponder scenes are somewhere else.
        if (be.getLevel() != mc.level || !mc.gameRenderer.getMainCamera().getPosition().closerThan(Vec3.atCenterOf(be.getBlockPos()), range + 2))
            return;
        // The speed arrives a few times in a second, but nobody should hear the steps.
        double target = Math.abs(be.getSpeed()) / 256;
        be.heardSpeed += Math.copySign(Math.min(Math.abs(target - be.heardSpeed), Math.max(0.004, Math.abs(target - be.heardSpeed) * 0.15)), target - be.heardSpeed);
        double speed = be.heardSpeed;
        kick(be, sounds, range, speed);
        // No two of them are the same.
        float own = 1 + (be.getBlockPos().hashCode() * 0x9E3779B9 >> 24) / 128f * 0.025f;
        for (MotorWave wave : MotorWave.values()) {
            if (!wave.loops())
                continue;
            float volume = wave.volume(watts, be.humming(), speed, be.strain());
            if (volume < SILENT)
                continue;
            float pitch = wave.pitch(watts, be.frequency(), speed);
            if (wave != MotorWave.HUM && wave != MotorWave.STRAIN)
                pitch = Math.max(0.5f, Math.min(2, pitch * own));
            MotorSound sound = (MotorSound) sounds[wave.ordinal()];
            // It is gone when all sounds were stopped, or when there were too many.
            if (sound == null || sound.isStopped() || sound.age++ > 20 && !mc.getSoundManager().isActive(sound)) {
                sound = new MotorSound(wave, be.getBlockPos(), range, pitch);
                sounds[wave.ordinal()] = sound;
                mc.getSoundManager().play(sound);
            }
            sound.wantedVolume = volume;
            sound.wantedPitch = pitch;
            sound.sinceAlive = 0;
        }
    }

    /** Once, when a motor that stands gets its voltage */
    private static void kick(MotorBlockEntity be, Object[] sounds, int range, double speed) {
        int i = MotorWave.KICK.ordinal();
        if (be.humming() <= 0)
            sounds[i] = null;
        else if (sounds[i] == null) {
            MotorSound sound = new MotorSound(MotorWave.KICK, be.getBlockPos(), range, MotorWave.KICK.pitch(be.kind().watts, 1, speed));
            sounds[i] = sound;
            // Otherwise it was running already when somebody came near.
            if (speed < 0.1) {
                sound.volume = MotorWave.KICK.volume(be.kind().watts, be.humming(), speed, be.strain());
                Minecraft.getInstance().getSoundManager().play(sound);
            }
        }
    }

    @Override
    public void tick() {
        if (!looping)
            return;
        if (++sinceAlive > 3)
            wantedVolume = 0;
        else
            pitch += (wantedPitch - pitch) * 0.5f;
        volume += (wantedVolume - volume) * 0.25f;
        if (sinceAlive > 3 && volume < SILENT)
            stop();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        sound = new Sound(getLocation(), ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, range);
        return new WeighedSoundEvents(getLocation(), "switchgear.subtitle.motor");
    }

    // ---- instead of the files

    /** @return the wave that the game looks for in this file, or null */
    public static MotorWave wave(ResourceLocation file) {
        if (file.getNamespace().equals(Switchgear.ID) && file.getPath().startsWith("sounds/motor/"))
            for (MotorWave wave : MotorWave.values())
                if (file.getPath().equals("sounds/" + id(wave).getPath() + ".ogg"))
                    return wave;
        return null;
    }

    public static SoundBuffer buffer(MotorWave wave) {
        float[] samples = wave.samples();
        ByteBuffer buffer = BufferUtils.createByteBuffer(samples.length * 2).order(ByteOrder.nativeOrder());
        for (float sample : samples)
            buffer.putShort((short) (sample * 32_000));
        return new SoundBuffer(buffer.flip(), new AudioFormat(MotorWave.RATE, 16, 1, true, false));
    }
}
