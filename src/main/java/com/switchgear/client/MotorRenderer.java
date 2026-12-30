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
        ms.pushPose();
        MotorShake.move(be, partialTicks, ms);
        MotorShake.body(be, ms, buffer);
        box(be, kind, state, partialTicks, ms, buffer, light);
        NamePlateClient.render(be, kind, state, ms, buffer, light);
        ms.popPose();
    }

    private static void box(MotorBlockEntity be, MotorKind kind, BlockState state, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light) {
        VertexConsumer solid = buffer.getBuffer(RenderType.solid());
        float open = be.lid < 0 ? (be.boxOpen ? 1 : 0) : Mth.lerp(partialTicks, be.prevLid, be.lid);
        float hingeX = (8 + kind.boxHalf) / 16;
        float hingeY = kind.boxTop / 16;
        part(PanoPartialModels.MOTOR_LID.get(kind)[state.getValue(com.switchgear.motor.MotorStyle.PROPERTY).ordinal()], state)
                .translate(hingeX, hingeY, 0)
                .rotateZDegrees(OPEN_ANGLE * open)
                .translate(-hingeX, -hingeY, 0)
                .light(light).renderInto(ms, solid);
        if (com.switchgear.motor.Encoder.isOn(state))
            cable(PanoPartialModels.ENCODER, kind, state, kind.encoder.getNodePos(Direction.NORTH, 0), false, be.fan ? FAN_DEPTH : 0, ms, solid, light);
        if (be.fan)
            fan(be, kind, state, partialTicks, ms, solid, light);
        if (be.sensor) {
            Vec3 at = kind.sensor.getNodePos(Direction.NORTH, 0);
            part(PanoPartialModels.MOTOR_SENSOR, state).translate((float) at.x, (float) at.y, (float) at.z).light(light).renderInto(ms, solid);
        }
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

    /** [pixels] that the cooling fan is long */
    private static final float FAN_DEPTH = 4.6f;
    /** By {@link MotorKind.Paint} */
    private static final int[] PAINT = {0xff94948b, 0xff3b65af, 0xff2d6f40, 0xff9c3137, 0xffde9236, 0xffecc548, 0xff38959f};

    /** The housing fits to the look of the motor, and is as wide as that. */
    private static void fan(MotorBlockEntity be, MotorKind kind, BlockState state, float partialTicks, PoseStack ms, VertexConsumer solid, int light) {
        float wide = kind.width / 12, rear = kind.rear / 16;
        sized(PanoPartialModels.MOTOR_FAN[state.getValue(com.switchgear.motor.MotorStyle.PROPERTY).ordinal()], state, wide, rear, 0).light(light).renderInto(ms, solid);
        sized(PanoPartialModels.MOTOR_FAN_BAND, state, wide, rear, 0).color(PAINT[kind.paint().ordinal()]).light(light).renderInto(ms, solid);
        sized(PanoPartialModels.MOTOR_FAN_BLADES, state, wide, rear, Mth.lerp(partialTicks, be.prevBlades, be.blades)).light(light).renderInto(ms, solid);
        cable(null, kind, state, kind.fan.getNodePos(Direction.NORTH, 0), true, 0, ms, solid, light);
    }

    /** @param wide how much wider than the model @param rear [blocks] where the motor ends */
    private static SuperByteBuffer sized(PartialModel model, BlockState state, float wide, float rear, float degrees) {
        return part(model, state).translate(0.5f, 0.5f, rear).scale(wide, wide, 1).rotateZDegrees(degrees).translate(-0.5f, -0.5f, 0);
    }

    /** Something behind the motor, with a cable along the housing to its two terminals. @param model null if only the cable is missing @param left the side of the box */
    private static void cable(PartialModel model, MotorKind kind, BlockState state, Vec3 plug, boolean left, float behind, PoseStack ms, VertexConsumer solid, int light) {
        double x = plug.x, y = plug.y - 0.1 / 16, start = plug.z + 2.8 / 16, end = (kind.rear + behind + 0.9) / 16;
        // Along the widest part of the housing, or past the box, if that is wider.
        double wide = (kind.width / 2 + 0.4) / 16, side = left ? Math.max(x, 0.5 + wide) : Math.min(x, 0.5 - wide), middle = model == null ? side + (left ? -0.6 : 0.6) / 16 : 0.5;
        if (model != null)
            part(model, state).translate(0, 0, (kind.rear + behind) / 16).light(light).renderInto(ms, solid);
        part(PanoPartialModels.ENCODER_PLUG, state).translate((float) x, (float) y, (float) plug.z).light(light).renderInto(ms, solid);
        Vec3[] way = {new Vec3(x, y, start), new Vec3(side, y, start), new Vec3(side, 0.5, start), new Vec3(side, 0.5, end), new Vec3(middle, 0.5, end)};
        for (int i = 0; i + 1 < way.length; i++) {
            Vec3 from = way[i], to = way[i + 1].subtract(from);
            if (to.length() < 0.01)
                continue;
            part(PanoPartialModels.MOTOR_CORE, state).translate((float) from.x, (float) from.y, (float) from.z)
                    .rotateY((float) Math.atan2(to.x, to.z)).rotateX((float) -Math.atan2(to.y, Math.hypot(to.x, to.z)))
                    .scale(1.2f, 1.2f, (float) to.length() * 16 + 0.5f).color(0xff2b2b2e).light(light).renderInto(ms, solid);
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