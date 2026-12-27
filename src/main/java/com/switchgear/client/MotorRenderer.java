package com.switchgear.client;

import com.switchgear.cable.PanoWires;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The shaft, the lid of the terminal box, and the cores between the studs and the gland. */
public class MotorRenderer extends KineticBlockEntityRenderer<MotorBlockEntity> {
    private static final float OPEN_ANGLE = -108;
    private static final int[] THREE_PHASE = {0xff7a4a30, 0xff3a3a3e, 0xffa4a2a2, 0xff8fae2c, 0xff7a4a30, 0xff3a3a3e, 0xffa4a2a2};
    private static final int[] SINGLE_PHASE = {0xff7a4a30, 0xff3b65af, 0xff8fae2c};

    public MotorRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected SuperByteBuffer getRotatedModel(MotorBlockEntity be, BlockState state) {
        return CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state);
    }

    /** @return the terminals with a wire, as bits. A plug uses all of them. */
    public static int wiredTerminals(MotorBlockEntity be) {
        if (be.getLevel() != net.minecraft.client.Minecraft.getInstance().level)
            return be.wired;
        BlockPos pos = be.getBlockPos();
        MotorKind kind = be.kind();
        int wired = 0;
        for (var wire : WireRenderer.getAllConnections()) {
            InWorldNode a = wire.getFirst().node1();
            InWorldNode b = wire.getFirst().node2();
            InWorldNode node = a.sourcePos().equals(pos) ? a : b.sourcePos().equals(pos) ? b : null;
            if (node != null)
                wired |= wire.getSecond().wireType() == PanoWires.CORD.get() ? (1 << kind.earthNode() + 1) - 1 : 1 << node.id();
        }
        return wired;
    }

    @Override
    protected void renderSafe(MotorBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        super.renderSafe(be, partialTicks, ms, buffer, light, overlay);
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof MotorBlock block))
            return;
        MotorKind kind = block.kind;
        VertexConsumer solid = buffer.getBuffer(RenderType.solid());
        float open = be.lid < 0 ? (be.boxOpen ? 1 : 0) : Mth.lerp(partialTicks, be.prevLid, be.lid);
        float hingeX = (8 + kind.boxHalf) / 16;
        float hingeY = kind.boxTop / 16;
        part(PanoPartialModels.MOTOR_LID.get(kind), state)
                .translate(hingeX, hingeY, 0)
                .rotateZDegrees(OPEN_ANGLE * open)
                .translate(-hingeX, -hingeY, 0)
                .light(light).renderInto(ms, solid);
        if (open == 0)
            return;
        int[] colors = kind.threePhase() ? THREE_PHASE : SINGLE_PHASE;
        for (int i = 0; i < colors.length; i++) {
            if ((be.wired >> i & 1) == 0)
                continue;
            Vec3 stud = kind.studs.getNodePos(Direction.NORTH, i);
            Vec3 way = kind.exits.getNodePos(Direction.NORTH, i).subtract(stud);
            part(PanoPartialModels.MOTOR_CORE, state)
                    .translate((float) stud.x, (float) stud.y, (float) stud.z)
                    .rotateY((float) Math.atan2(way.x, way.z))
                    .rotateX((float) -Math.atan2(way.y, Math.hypot(way.x, way.z)))
                    .scale(1, 1, (float) way.length() * 16)
                    .color(colors[i])
                    .light(light).renderInto(ms, solid);
        }
    }

    /** Turned like the block, whose model faces north. */
    private static SuperByteBuffer part(PartialModel model, BlockState state) {
        Direction facing = state.getValue(MotorBlock.FACING);
        SuperByteBuffer part = CachedBuffers.partial(model, state);
        return facing.getAxis().isVertical() ? part.rotateXCenteredDegrees(facing == Direction.UP ? 90 : -90)
                : part.rotateYCenteredDegrees(180 - facing.toYRot());
    }
}