package com.switchgear.door;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class FanItem extends Item {
    public final FanKind kind;

    public FanItem(Properties properties, FanKind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.fan.cooling", Math.round(kind.cooling())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.fan.door").withStyle(ChatFormatting.DARK_GRAY));
    }
}