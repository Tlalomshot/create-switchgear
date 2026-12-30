package com.switchgear.mixin;

import com.switchgear.client.JoinedPanelModel;
import com.switchgear.client.PanoPartialModels;
import com.switchgear.rail.DinRail;
import com.switchgear.rail.HalfHeightType;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the rail, and leaves out the cover plate that would hide it. */
@Mixin(value = ElectricalPanelRenderer.class, remap = false)
public class ElectricalPanelRendererMixin {
    private static final String RENDER = "renderSafe(Lcom/george_vi/electroenergetics/content/electrical_panel/ElectricalPanelBlockEntity;F"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";

    @Inject(method = RENDER, at = @At("HEAD"), require = 0)
    private void switchgear$rail(ElectricalPanelBlockEntity panel, float partialTicks, PoseStack ms, MultiBufferSource buffer,
                                     int light, int overlay, CallbackInfo ci) {
        int open = JoinedPanelModel.refresh(panel);
        if (panel.getBlockState().getBlock() instanceof com.switchgear.home.HomePanelBlock block)
            com.switchgear.client.HomePanelDoor.render(panel, block, partialTicks, ms, buffer, light);
        com.switchgear.client.WireDucts.render(panel, ms, buffer, light);
        if (!DinRail.isIn(panel))
            return;
        if (!HalfHeightType.isIn(panel)) {
            switchgear$rail(panel, ms, buffer, light, open);
            return;
        }
        for (int side = -1; side <= 1; side += 2) {
            ms.pushPose();
            ms.translate(0, side * HalfHeightType.OFFSET, 0);
            switchgear$rail(panel, ms, buffer, light, open);
            ms.popPose();
        }
    }

    @Unique
    private static void switchgear$rail(ElectricalPanelBlockEntity panel, PoseStack ms, MultiBufferSource buffer, int light, int open) {
        switchgear$part(PanoPartialModels.DIN_RAIL, panel, ms, buffer, light);
        // On to the rail of the next panel, where the wall was.
        if ((open & JoinedPanelModel.LEFT) != 0)
            switchgear$part(PanoPartialModels.DIN_RAIL_LEFT, panel, ms, buffer, light);
        if ((open & JoinedPanelModel.RIGHT) != 0)
            switchgear$part(PanoPartialModels.DIN_RAIL_RIGHT, panel, ms, buffer, light);
    }

    @Unique
    private static void switchgear$part(PartialModel part, ElectricalPanelBlockEntity panel, PoseStack ms, MultiBufferSource buffer, int light) {
        CachedBuffers.partial(part, panel.getBlockState())
                .rotateYCenteredDegrees(180 - panel.getBlockState().getValue(ElectricalPanelBlock.FACING).toYRot())
                .light(light).renderInto(ms, buffer.getBuffer(RenderType.solid()));
    }

    @ModifyVariable(method = RENDER, at = @At("STORE"), ordinal = 1, require = 0)
    private float switchgear$noCover(float coverAlpha, ElectricalPanelBlockEntity panel) {
        return DinRail.isIn(panel) ? 0 : coverAlpha;
    }
}