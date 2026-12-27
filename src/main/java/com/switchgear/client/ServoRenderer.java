package com.switchgear.client;

import com.switchgear.servo.ServoBlock;
import com.switchgear.servo.ServoBlockEntity;
import com.switchgear.servo.ServoKind;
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
import net.minecraft.world.level.block.state.BlockState;

/** The shaft, and the mark that shows the angle. */
public class ServoRenderer extends SafeBlockEntityRenderer<ServoBlockEntity> {
    public ServoRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected void renderSafe(ServoBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        BlockState state = be.getBlockState();
        Direction facing = state.getValue(ServoBlock.FACING);
        Direction.Axis axis = facing.getAxis();
        float degrees = AnimationTickHolder.getRenderTime(be.getLevel()) * be.getSpeed() * 0.3f % 360 + KineticBlockEntityRenderer.getRotationOffsetForPosition(be, be.getBlockPos(), axis);
        SuperByteBuffer shaft = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, facing);
        KineticBlockEntityRenderer.kineticRotationTransform(shaft, be, axis, (float) Math.toRadians(degrees), light);
        shaft.renderInto(ms, buffer.getBuffer(RenderType.solid()));
        if (be.kind() != ServoKind.POSITION)
            return;
        SuperByteBuffer pointer = CachedBuffers.partial(PanoPartialModels.SERVO_POINTER, state);
        if (axis.isVertical())
            pointer.rotateXCenteredDegrees(facing == Direction.UP ? 90 : -90);
        else
            pointer.rotateYCenteredDegrees(180 - facing.toYRot());
        pointer.rotateZCenteredDegrees(be.shownAngle(partialTicks)).light(light).renderInto(ms, buffer.getBuffer(RenderType.solid()));
    }
}