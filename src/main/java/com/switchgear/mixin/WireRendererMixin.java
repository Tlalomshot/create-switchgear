package com.switchgear.mixin;

import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.simulation.WireType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.switchgear.client.WireDucts;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;

/** The same as {@link WireVisualMixin}, for players without Flywheel. */
@Mixin(value = WireRenderer.class, remap = false)
public class WireRendererMixin {
    @ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lcom/george_vi/electroenergetics/client/WireRenderer;renderWire(Ljava/util/List;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/LevelRenderer;Lcom/george_vi/electroenergetics/simulation/WireType;Lnet/minecraft/world/level/BlockAndTintGetter;)V"), index = 0, require = 0)
    private static List<Vec3> switchgear$duct(List<Vec3> points, Vec3 from, Vec3 to, PoseStack pose, MultiBufferSource buffer, LevelRenderer renderer, WireType type, BlockAndTintGetter level) {
        List<Vec3> route = WireDucts.route(from, to);
        return route == null ? points : route.subList(0, route.size() - 1);
    }
}