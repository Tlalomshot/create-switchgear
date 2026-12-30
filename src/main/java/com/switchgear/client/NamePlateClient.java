package com.switchgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorBlockEntity;
import com.switchgear.motor.MotorKind;
import com.switchgear.motor.MotorStyle;
import com.switchgear.motor.NamePlate;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** The plate on the side of a motor: a short text on it, and a click shows all of it. */
public class NamePlateClient {
    /** [blocks] Farther away nobody could read it. */
    private static final double READABLE = 7;
    private static final float THICKNESS = 0.12f;

    static void render(MotorBlockEntity be, MotorKind kind, BlockState state, PoseStack ms, MultiBufferSource buffer, int light) {
        MotorStyle style = state.getValue(MotorStyle.PROPERTY);
        double[] place = NamePlate.place(kind, style);
        double side = NamePlate.side(kind, style);
        Direction facing = state.getValue(MotorBlock.FACING);
        // In a scene it is always near.
        boolean near = be.getLevel() != Minecraft.getInstance().level || Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) < READABLE * READABLE;
        ms.pushPose();
        ms.translate(0.5, 0.5, 0.5);
        ms.mulPose(facing.getAxis().isVertical() ? Axis.XP.rotationDegrees(facing == Direction.UP ? 90 : -90) : Axis.YP.rotationDegrees(180 - facing.toYRot()));
        ms.translate(-0.5, -0.5, -0.5);
        for (boolean high : new boolean[]{false, true}) {
            if (!NamePlate.isOn(kind, high))
                continue;
            float x = (float) (high ? 8 + side - THICKNESS : 8 - side) / 16, height = (float) (NamePlate.TOP - NamePlate.BOTTOM);
            CachedBuffers.partial(PanoPartialModels.NAME_PLATE, state)
                    .translate(x, (float) NamePlate.BOTTOM / 16, (float) (place[0] - place[1] / 2) / 16)
                    .scale(THICKNESS / 16, height / 16, (float) place[1] / 16)
                    .light(light).renderInto(ms, buffer.getBuffer(RenderType.solid()));
            if (!near)
                continue;
            ms.pushPose();
            ms.translate((high ? 8 + side + 0.03 : 8 - side - 0.03) / 16, NamePlate.TOP / 16, place[0] / 16);
            ms.mulPose(Axis.YP.rotationDegrees(high ? -90 : 90));
            text(NamePlate.kilowatts(kind) + " kW", 0.35f, 1.25f, place[1], ms, buffer, light);
            text(NamePlate.volts(kind) + " V", 1.65f, 1.05f, place[1], ms, buffer, light);
            ms.popPose();
        }
        ms.popPose();
    }

    /** @param top and height in pixels from the upper edge. Long ones get smaller. */
    private static void text(String text, float top, float height, double length, PoseStack ms, MultiBufferSource buffer, int light) {
        Font font = Minecraft.getInstance().font;
        float scale = Math.min(height / 8, (float) (length - 0.7) / font.width(text)) / 16;
        ms.pushPose();
        ms.translate(0, -top / 16 - (height / 16 - scale * 8) / 2, 0);
        ms.scale(-scale, -scale, -scale);
        font.drawInBatch(text, -font.width(text) / 2f, 0, 0xff1c1d20, false, ms.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, light);
        ms.popPose();
    }

    /** Only here: nothing happens on the server. */
    static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty() || event.getEntity().isShiftKeyDown())
            return;
        BlockPos motor = NamePlate.hit(event.getLevel(), event.getHitVec());
        if (motor == null)
            return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        Minecraft.getInstance().setScreen(new NamePlateScreen(((MotorBlock) event.getLevel().getBlockState(motor).getBlock()).kind, motor));
    }
}