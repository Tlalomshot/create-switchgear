package com.switchgear.contactor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class ContactorItem extends Item {
    private final ContactorSize size;

    public ContactorItem(Properties properties, ContactorSize size) {
        super(properties);
        this.size = size;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.rated_current", size.amps).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.coil", 230).withStyle(ChatFormatting.GRAY));
        if (size.isBig())
            tooltip.add(Component.translatable("switchgear.tooltip.big_contactor").withStyle(ChatFormatting.GRAY));
    }
}