package com.switchgear.cable;

import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllSoundEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Works like the other spools, but only fits the cable entries. */
public class CableSpoolItem extends WireSpoolItem {
    public CableSpoolItem(Properties properties) {
        super(properties, PanoWires.FIVE_CORE);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockState state = level.getBlockState(context.getClickedPos());
        if (player != null && !player.isShiftKeyDown() && level instanceof ServerLevel server && state.getBlock() instanceof ElectricalDeviceBlock<?>) {
            InWorldNode node = InWorldNode.closestNode(level, context.getClickedPos(), state, 1.5f, context.getClickLocation());
            if (node == null || CableEnd.find(server, node) == null) {
                AllSoundEvents.DENY.playOnServer(level, context.getClickedPos());
                player.displayClientMessage(Component.translatable("switchgear.cable.wrong_end").withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
        }
        return super.useOn(context);
    }

    @Override
    public void interactDetachedNode(InWorldNode node, Player player, Level level, ItemStack stack) {
        // Cables do not end in the air.
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.cable", Math.round(CableCores.RATED_CURRENT)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.cable.ends").withStyle(ChatFormatting.DARK_GRAY));
    }
}