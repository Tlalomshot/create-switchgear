package com.switchgear.client;

import com.switchgear.thermal.ThermalRelayAttachment;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

public class ThermalRelayClient {
    private static final float DIAL_X = 9.7f / 16;
    private static final float DIAL_Y = 6.9f / 16;
    private static final float BUTTON_TRAVEL = 0.5f / 16;

    public static void tick(ThermalRelayAttachment relay) {
        float target = Mth.lerp(relay.setting / (ThermalRelayAttachment.SETTINGS.length - 1f), -135, 135);
        if (Float.isNaN(relay.dial))
            relay.dial = target;
        relay.prevDial = relay.dial;
        relay.dial = Mth.lerp(0.5f, relay.dial, target);
    }

    public static void render(ThermalRelayAttachment relay, BlockState state, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light) {
        boolean tripped = relay.trip != ThermalRelayAttachment.Trip.NONE;
        VertexConsumer consumer = buffer.getBuffer(RenderType.solid());
        CachedBuffers.partial(relay.big ? PanoPartialModels.THERMAL_RELAY_BIG : PanoPartialModels.THERMAL_RELAY, state).light(light).renderInto(ms, consumer);
        if (tripped)
            CachedBuffers.partial(PanoPartialModels.THERMAL_RELAY_FLAG, state).light(light).renderInto(ms, consumer);
        // The button pops out when the relay trips.
        CachedBuffers.partial(PanoPartialModels.THERMAL_RELAY_BUTTON, state)
                .translate(0, 0, tripped ? -BUTTON_TRAVEL : 0)
                .light(light)
                .renderInto(ms, consumer);
        float angle = Float.isNaN(relay.dial) ? 0 : Mth.lerp(partialTicks, relay.prevDial, relay.dial);
        CachedBuffers.partial(PanoPartialModels.THERMAL_RELAY_DIAL, state)
                .translate(DIAL_X, DIAL_Y, 0)
                .rotateZDegrees(angle)
                .translate(-DIAL_X, -DIAL_Y, 0)
                .light(light)
                .renderInto(ms, consumer);

        PanelText.draw(ms, buffer, relay.amps() + "A", 10, 10.6f, 1.3f, 0xff26282b, light);
    }
}
