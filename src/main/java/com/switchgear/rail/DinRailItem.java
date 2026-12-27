package com.switchgear.rail;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

public class DinRailItem extends Item {
    public DinRailItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        var state = level.getBlockState(context.getClickedPos());
        if (!(state.getBlock() instanceof ElectricalPanelBlock) || context.getClickedFace() != state.getValue(ElectricalPanelBlock.FACING)
                || !(level.getBlockEntity(context.getClickedPos()) instanceof ElectricalPanelBlockEntity panel) || DinRail.isIn(panel))
            return InteractionResult.PASS;
        if (!level.isClientSide()) {
            DinRail.set(panel, true);
            level.playSound(null, context.getClickedPos(), SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 0.7f, 1.6f);
            if (context.getPlayer() == null || !context.getPlayer().isCreative())
                context.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.din_rail").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.din_rail.remove").withStyle(ChatFormatting.DARK_GRAY));
    }
}