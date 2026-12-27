package com.switchgear.client;

import com.switchgear.ThreePoleAttachment;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelNodeState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** The comb above a device, with a pin for every terminal it feeds. */
public class CombClient {
    /** The pose is that of the slot. */
    public static void render(ThreePoleAttachment device, BlockState state, PoseStack ms, MultiBufferSource buffer, int light) {
        if (!device.comb)
            return;
        VertexConsumer solid = buffer.getBuffer(RenderType.solid());
        double low = device.slot.shape.minX * 16;
        double high = device.slot.shape.maxX * 16;
        // Over the frame of the panel to the next one.
        low = device.combNeighbour(1) == null ? low + 0.4 : low < 3 ? 0 : low;
        high = device.combNeighbour(-1) == null ? high - 0.4 : high > 13 ? 16 : high;
        double offset = device.slot.leftOffset * 16;
        CachedBuffers.partial(PanoPartialModels.COMB_BAR, state)
                .translate((float) (low - offset) / 16, 0, 0)
                .scale((float) (high - low), 1, 1)
                .light(light).renderInto(ms, solid);
        for (int bar = 0; bar < 4; bar++) {
            int terminal = device.combTerminal(bar);
            if (terminal < 0)
                continue;
            double x = ElectricalPanelNodeState.configurator.getNodePos(Direction.NORTH, device.nodes[terminal].id()).x;
            CachedBuffers.partial(PanoPartialModels.COMB_PIN, state)
                    .translate((float) (x - offset / 16), 0, 0)
                    .light(light).renderInto(ms, solid);
        }
    }
}