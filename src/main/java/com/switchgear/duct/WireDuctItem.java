package com.switchgear.duct;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Used on a panel, see {@link PanelDucts#onUse}. */
public class WireDuctItem extends Item {
    public WireDuctItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.wire_duct").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.wire_duct.wires").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.wire_duct.cover").withStyle(ChatFormatting.DARK_GRAY));
    }
}