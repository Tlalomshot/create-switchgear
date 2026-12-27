package com.switchgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import com.switchgear.elevator.ElevatorControllerDevice;
import com.switchgear.field.FieldBlock;
import com.switchgear.field.FieldBlockEntity;
import com.switchgear.field.FieldKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/** The display of a call station. The other devices have nothing that moves. */
public class FieldRenderer extends SafeBlockEntityRenderer<FieldBlockEntity> {
    /** [pixels of the model] */
    private static final float HEIGHT = 2.2f;
    private static final float WIDTH = 4.6f;

    public FieldRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    protected void renderSafe(FieldBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer, int light, int overlay) {
        if (!(be.getBlockState().getBlock() instanceof FieldBlock block) || block.kind != FieldKind.ELEVATOR_STATION)
            return;
        Direction facing = be.getBlockState().getValue(FieldBlock.FACING);
        if (facing.getAxis().isVertical())
            return;
        ms.pushPose();
        ms.translate(0.5, 0, 0.5);
        ms.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        if (!be.floor().isEmpty())
            text(ElevatorControllerDevice.display(be.floor(), be.arrow()), 11.5, 14.2, 0xffffc040, ms, buffer, LightTexture.FULL_BRIGHT);
        int lamps = be.getBlockState().getValue(FieldBlock.SIGNAL);
        text("\u25b2", 7.8, 13.9, (lamps & 1) != 0 ? 0xff26282b : 0xffe9e9e9, ms, buffer, light);
        text("\u25bc", 4.4, 13.9, (lamps & 2) != 0 ? 0xff26282b : 0xffe9e9e9, ms, buffer, light);
        ms.popPose();
    }

    /** @param y middle, @param front of the surface, both in pixels of the model */
    private static void text(String text, double y, double front, int color, PoseStack ms, MultiBufferSource buffer, int light) {
        Font font = Minecraft.getInstance().font;
        float scale = Math.min(HEIGHT / font.lineHeight, WIDTH / font.width(text)) / 16;
        ms.pushPose();
        ms.translate(0, y / 16, front / 16 - 0.5 - 0.002);
        ms.scale(-scale, -scale, -scale);
        font.drawInBatch(text, -font.width(text) / 2f, -font.lineHeight / 2f + 0.5f, color, false, ms.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, light);
        ms.popPose();
    }
}
