package com.switchgear.client;

import com.switchgear.ThreePoleAttachment;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;

public class PanelText {
    /**
     * Draws centered text on the front of a housing.
     *
     * @param x      center, in pixels of the model
     * @param top    in pixels of the model
     * @param height in pixels of the model
     */
    public static void draw(PoseStack ms, MultiBufferSource buffer, String text, float x, float top, float height, int color, int light) {
        draw(ms, buffer, text, x, top, height, color, light, 0);
    }

    /** @param raised how far the surface under the text sticks out of the housing, in pixels of the model */
    public static void draw(PoseStack ms, MultiBufferSource buffer, String text, float x, float top, float height, int color, int light, float raised) {
        Font font = Minecraft.getInstance().font;
        float scale = height / 16 / font.lineHeight;
        ms.pushPose();
        ms.translate(x / 16, top / 16, ThreePoleAttachment.FRONT - 0.002 - raised / 16);
        ms.scale(-scale, -scale, -scale);
        font.drawInBatch(text, -font.width(text) / 2f, 0, color, false, ms.last().pose(), buffer, Font.DisplayMode.NORMAL, 0, light);
        ms.popPose();
    }
}