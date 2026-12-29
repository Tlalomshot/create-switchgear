package com.switchgear.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import com.switchgear.client.MotorSound;
import com.switchgear.motor.MotorWave;
import net.minecraft.Util;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** The sounds of the motors are calculated. Only streams can do that without help, but there are just eight channels for them. */
@Mixin(SoundBufferLibrary.class)
public class SoundBufferLibraryMixin {
    @Shadow
    @Final
    private Map<ResourceLocation, CompletableFuture<SoundBuffer>> cache;

    @Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
    private void switchgear$motor(ResourceLocation file, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
        MotorWave wave = MotorSound.wave(file);
        if (wave != null)
            cir.setReturnValue(cache.computeIfAbsent(file, key -> CompletableFuture.supplyAsync(() -> MotorSound.buffer(wave), Util.nonCriticalIoPool())));
    }
}
