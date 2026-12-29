package com.switchgear.door;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class DoorItem extends BlockItem {
    public DoorItem(DoorBlock block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(DoorStyle.of(stack).title().copy().withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.door_style.change").withStyle(ChatFormatting.DARK_GRAY));
    }
}