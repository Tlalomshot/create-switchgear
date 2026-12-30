package com.switchgear.mixin;

import com.george_vi.electroenergetics.client.WireVisual;
import com.george_vi.electroenergetics.foundation.WirePoints;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.switchgear.client.WireDucts;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Wires in a duct bend with it instead of hanging from one end to the other. */
@Mixin(value = WireVisual.class, remap = false)
public class WireVisualMixin {
    @Shadow
    @Final
    private InWorldNodeConnection connection;
    @Shadow
    @Final
    private WirePoints points;
    @Shadow
    @Final
    private VisualizationContext visualizationContext;
    @Shadow
    private Vec3 prevPos1;
    @Unique
    private int switchgear$version;

    @Inject(method = "recreateInstances", at = @At("HEAD"), require = 0)
    private void switchgear$changed(ClientLevel level, float partialTick, boolean light, CallbackInfo ci) {
        if (switchgear$version != WireDucts.version) {
            switchgear$version = WireDucts.version;
            prevPos1 = null;
        }
    }

    @Inject(method = "recreateInstances", at = @At(value = "INVOKE", target = "Lcom/george_vi/electroenergetics/client/WireVisual;createWire(Ldev/engine_room/flywheel/api/visualization/VisualizationContext;Lcom/george_vi/electroenergetics/simulation/WireType;Lcom/george_vi/electroenergetics/foundation/WirePoints;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/multiplayer/ClientLevel;)V"), require = 0)
    private void switchgear$duct(ClientLevel level, float partialTick, boolean light, CallbackInfo ci) {
        List<Vec3> route = WireDucts.route(connection);
        if (route == null)
            return;
        Vec3i origin = visualizationContext.renderOrigin();
        points.preSize(route.size());
        points.clear();
        // The last point is where the wire ends.
        for (Vec3 point : route.subList(0, route.size() - 1))
            points.add(point.x - origin.getX(), point.y - origin.getY(), point.z - origin.getZ());
    }
}