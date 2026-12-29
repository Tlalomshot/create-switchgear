package com.switchgear.mixin;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.switchgear.door.DoorFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The frame of a door reaches back to the panel. Without this, one could look, click and walk through its sides. */
@Mixin(ElectricalPanelBlock.class)
public class ElectricalPanelBlockMixin {
    @Inject(method = "getShape", at = @At("RETURN"), cancellable = true, require = 0)
    private void switchgear$frame(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        cir.setReturnValue(DoorFrame.with(cir.getReturnValue(), level, pos, state));
    }
}