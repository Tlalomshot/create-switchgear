package com.switchgear.rcd;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Locale;

public class RcdItem extends Item {
    private final RcdType type;

    public RcdItem(Properties properties, RcdType type) {
        super(properties);
        this.type = type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.rcd." + type.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.rcd.earthing").withStyle(ChatFormatting.DARK_GRAY));
    }
}