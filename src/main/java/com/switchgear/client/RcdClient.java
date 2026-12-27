package com.switchgear.client;

import com.switchgear.rcd.RcdAttachment;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

public class RcdClient {
    private static final float LEVER_TRAVEL = 1.8f / 16;
    private static final float BUTTON_TRAVEL = 0.4f / 16;

    public static void tick(RcdAttachment rcd) {
        float target = rcd.closed ? 1 : 0;
        if (rcd.lever < 0)
            rcd.lever = target;
        rcd.prevLever = rcd.lever;
        rcd.lever = Mth.approach(rcd.lever, target, 0.5f);
        if (rcd.buttonTicks > 0)
            rcd.buttonTicks--;
    }

    public static void render(RcdAttachment rcd, BlockState state, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.solid());
        CachedBuffers.partial(PanoPartialModels.RCD.get(rcd.rcdType), state).light(light).renderInto(ms, consumer);
        if (rcd.tripped)
            CachedBuffers.partial(PanoPartialModels.RCD_FLAG, state).light(light).renderInto(ms, consumer);
        float lever = Mth.clamp(Mth.lerp(partialTicks, rcd.prevLever, rcd.lever), 0, 1);
        CachedBuffers.partial(PanoPartialModels.RCD_LEVER, state)
                .translate(0, lever * LEVER_TRAVEL, 0)
                .light(light)
                .renderInto(ms, consumer);
        CachedBuffers.partial(PanoPartialModels.RCD_BUTTON, state)
                .translate(0, 0, rcd.buttonTicks > 0 ? BUTTON_TRAVEL : 0)
                .light(light)
                .renderInto(ms, consumer);

        PanelText.draw(ms, buffer, rcd.rcdType.milliamps + " mA", 9.4f, 10.6f, 1.3f, 0xff26282b, light);
    }
}