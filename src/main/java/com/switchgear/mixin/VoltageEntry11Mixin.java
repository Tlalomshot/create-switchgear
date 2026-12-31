package com.switchgear.mixin;

import com.george_vi.electroenergetics.client.NodeVoltageHolder;
import com.switchgear.device.WaveReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** {@link VoltageEntryMixin} for 1.1, which only shows the voltage. */
@Mixin(value = NodeVoltageHolder.VoltageEntry.class, remap = false)
public class VoltageEntry11Mixin {
    @Shadow
    public double rmsVoltage;
    @Shadow
    public double[] voltages;
    @Unique
    private WaveReader switchgear$wave;

    @Inject(method = "recompute", at = @At("TAIL"), require = 0)
    private void switchgear$read(CallbackInfo ci) {
        if (switchgear$wave == null)
            switchgear$wave = new WaveReader();
        if (switchgear$wave.add(voltages))
            rmsVoltage = switchgear$wave.volts();
    }
}