package com.switchgear.device;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class FuseLinkItem extends Item {
    public final int amps;

    public FuseLinkItem(Properties properties, int amps) {
        super(properties);
        this.amps = amps;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.fuse_link").withStyle(ChatFormatting.GRAY));
    }
}