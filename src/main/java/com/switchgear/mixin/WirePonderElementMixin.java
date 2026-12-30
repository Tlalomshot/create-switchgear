package com.switchgear.mixin;

import com.george_vi.electroenergetics.foundation.QuadraticWireHelper;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.ponder.WirePonderElement;
import com.switchgear.client.WireDucts;
import net.createmod.ponder.api.level.PonderLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/** Wires go through the ducts of a scene, too. */
@Mixin(value = WirePonderElement.class, remap = false)
public class WirePonderElementMixin {
    @Shadow
    @Final
    InWorldNode node1;
    @Shadow
    @Final
    InWorldNode node2;

    @Redirect(method = "renderLast", at = @At(value = "INVOKE", target = "Lcom/george_vi/electroenergetics/foundation/QuadraticWireHelper;cablePoints(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;F)Ljava/util/List;"), require = 0)
    private List<Vec3> switchgear$duct(Vec3 from, Vec3 to, float sag, PonderLevel world, MultiBufferSource buffer, GuiGraphics graphics, float fade, float partialTicks) {
        List<Vec3> route = WireDucts.scene(world, node1, node2, from, to);
        com.switchgear.client.WireTagClient.scene(world, node1, node2, from, to, route == null ? null : java.util.stream.Stream.concat(route.stream(), java.util.stream.Stream.of(to)).toList(), graphics.pose(), buffer);
        return route == null ? QuadraticWireHelper.cablePoints(from, to, sag) : route;
    }
}