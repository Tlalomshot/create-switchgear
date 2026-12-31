package com.switchgear.mixin;

import com.george_vi.electroenergetics.content.frequency_meter.FrequencyMeterDevice;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.switchgear.device.WaveReader;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The frequency meter, for the same reason as {@link VoltageEntryMixin}. */
@Mixin(value = FrequencyMeterDevice.class, remap = false)
public class FrequencyMeterDeviceMixin {
    @Shadow
    double[] p;
    @Shadow
    double[] s;
    @Unique
    private WaveReader switchgear$wave;

    @Inject(method = "calculateFrequency", at = @At("RETURN"), cancellable = true, require = 0)
    private void switchgear$read(BlockPos pos, SimulationResults results, CallbackInfoReturnable<Float> cir) {
        if (switchgear$wave == null)
            switchgear$wave = new WaveReader();
        double[] between = new double[Math.min(p.length, s.length)];
        for (int i = 0; i < between.length; i++)
            between[i] = p[i] - s[i];
        if (switchgear$wave.add(between))
            cir.setReturnValue((float) switchgear$wave.hertz());
    }
}