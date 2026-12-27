package com.switchgear.client;

import com.switchgear.device.PanelDevice;
import com.switchgear.device.PanelVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

public class PanelDeviceClient {
    public static void render(PanelDevice device, BlockState state, float partialTicks, PoseStack ms,
                              MultiBufferSource buffer, int light) {
        PartialModel housing = PanoPartialModels.HOUSINGS.get(device.id);
        CachedBuffers.partial(housing, state).light(light).renderInto(ms, buffer.getBuffer(RenderType.solid()));

        device.draw(new PanelVisuals() {
            @Override
            public void part(String name, double x, double y, double push, double degrees) {
                // Parts are modelled in the middle of the block.
                CachedBuffers.partial(PanoPartialModels.PARTS.get(name), state)
                        .translate(x / 16, y / 16, push / 16)
                        .rotateZDegrees((float) degrees)
                        .translate(-0.5, -0.5, 0)
                        .light(light)
                        .renderInto(ms, buffer.getBuffer(RenderType.solid()));
            }

            @Override
            public void text(String text, double x, double top, double height, int color, double raised) {
                PanelText.draw(ms, buffer, text, (float) x, (float) top, (float) height, color, light, (float) raised);
            }

            @Override
            public double animation() {
                return Double.isNaN(device.animation) ? device.animationTarget()
                        : Mth.lerp(partialTicks, device.prevAnimation, device.animation);
            }
        });
    }
}