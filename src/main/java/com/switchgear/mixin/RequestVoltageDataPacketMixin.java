package com.switchgear.mixin;

import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.RequestVoltageDataPacket;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A panel registers its terminals right after it was placed, and then only when somebody connects a wire. Terminals of devices
 * that were inserted in between got no answer when a player looked at them, and without an answer their name is not drawn.
 */
@Mixin(value = RequestVoltageDataPacket.class, remap = false)
public class RequestVoltageDataPacketMixin {
    @Inject(method = "handle(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"), require = 0)
    private void switchgear$register(ServerPlayer player, CallbackInfo ci) {
        InWorldNode node = ((RequestVoltageDataPacket) (Object) this).node();
        BlockPos pos = node.sourcePos();
        var level = player.serverLevel();
        if (!level.isLoaded(pos) || pos.distToCenterSqr(player.position()) > 64 || InfrastructureSavedData.load(level).hasNode(node))
            return;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ElectricalDeviceBlock<?> block && block.getNodePositions(level, pos, state).containsKey(node.id()))
            block.ensureNodesExist(level, pos, state);
    }
}