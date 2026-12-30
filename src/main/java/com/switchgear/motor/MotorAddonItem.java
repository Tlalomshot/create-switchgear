package com.switchgear.motor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class MotorAddonItem extends Item {
    public final MotorAddon addon;

    public MotorAddonItem(Properties properties, MotorAddon addon) {
        super(properties);
        this.addon = addon;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("switchgear.tooltip." + addon.id).withStyle(ChatFormatting.GRAY));
    }
}