package com.switchgear.mixin;

import com.george_vi.electroenergetics.client.NodeVoltageHolder;
import com.switchgear.device.WaveReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What one reads at a terminal jumped around and was wrong above 40 Hz, the fastest that Electro Energetics itself makes. */
@Mixin(value = NodeVoltageHolder.VoltageEntry.class, remap = false)
public class VoltageEntryMixin {
    @Shadow
    public double rmsVoltage;
    @Shadow
    public double rmsPeakClamped;
    @Shadow
    public double[] voltages;
    @Shadow
    public float frequency;
    @Unique
    private WaveReader switchgear$wave;

    @Inject(method = "recompute", at = @At("TAIL"), require = 0)
    private void switchgear$read(CallbackInfo ci) {
        if (switchgear$wave == null)
            switchgear$wave = new WaveReader();
        if (!switchgear$wave.add(voltages))
            return;
        rmsVoltage = rmsPeakClamped = switchgear$wave.volts();
        frequency = (float) switchgear$wave.hertz();
    }
}