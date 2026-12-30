package com.switchgear.mixin;

import com.george_vi.electroenergetics.client.WireVisual;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.switchgear.client.WireDucts;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** The same as {@link WireVisualMixin}, for Electro Energetics 1.2. See {@link com.switchgear.compat.MixinChoice}. */
@Mixin(value = WireVisual.class, remap = false)
public class WireVisual12Mixin {
    @Shadow
    @Final
    private InWorldNodeConnection connection;
    @Shadow
    @Final
    private VisualizationContext visualizationContext;
    @Shadow
    private Vec3 prevPos1;
    @Unique
    private int switchgear$version;

    @Inject(method = "recreateInstances(F)V", at = @At("HEAD"), require = 0)
    private void switchgear$changed(float partialTick, CallbackInfo ci) {
        if (switchgear$version != WireDucts.version) {
            switchgear$version = WireDucts.version;
            prevPos1 = null;
        }
    }

    @ModifyVariable(method = "recreateInstances(F)V", at = @At("STORE"), ordinal = 0, require = 0)
    private List<Vec3> switchgear$duct(List<Vec3> points) {
        List<Vec3> route = WireDucts.route(connection);
        if (route == null)
            return points;
        // The last point is where the wire ends.
        return route.subList(0, route.size() - 1).stream().map(point -> point.subtract(Vec3.atLowerCornerOf(visualizationContext.renderOrigin()))).toList();
    }
}