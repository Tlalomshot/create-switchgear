package com.switchgear.client;

import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/** Of clutches and reducers: the two halves of the shaft, which may turn at different speeds. */
public class ClutchRenderer extends SafeBlockEntityRenderer<SplitShaftBlockEntity> {
    public ClutchRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected void renderSafe(SplitShaftBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        Direction.Axis axis = be.getBlockState().getValue(com.simibubi.create.content.kinetics.base.DirectionalKineticBlock.FACING).getAxis();
        float offset = KineticBlockEntityRenderer.getRotationOffsetForPosition(be, be.getBlockPos(), axis);
        for (Direction side : Direction.values()) {
            if (side.getAxis() != axis)
                continue;
            float degrees = AnimationTickHolder.getRenderTime(be.getLevel()) * be.getSpeed() * 0.3f % 360 * be.getRotationSpeedModifier(side) + offset;
            SuperByteBuffer half = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, be.getBlockState(), side);
            KineticBlockEntityRenderer.kineticRotationTransform(half, be, axis, (float) Math.toRadians(degrees), light);
            half.renderInto(ms, buffer.getBuffer(RenderType.solid()));
        }
    }
}