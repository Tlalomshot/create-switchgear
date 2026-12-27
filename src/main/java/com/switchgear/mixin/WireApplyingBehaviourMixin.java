package com.switchgear.mixin;

import com.switchgear.motor.MotorBlock;
import com.george_vi.electroenergetics.content.wire_spool.WireApplyingBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The wires of a motor end at its gland, but the frame around a terminal belongs to the stud inside of the box. */
@Mixin(value = WireApplyingBehaviour.class, remap = false)
public class WireApplyingBehaviourMixin {
    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private static void switchgear$begin(CallbackInfo ci) {
        MotorBlock.markingTerminals = true;
    }

    @Inject(method = "tick", at = @At("RETURN"), require = 0)
    private static void switchgear$end(CallbackInfo ci) {
        MotorBlock.markingTerminals = false;
    }
}