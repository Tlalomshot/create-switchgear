package com.switchgear.thermal;

import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class ThermalRelayItem extends Item {
    public ThermalRelayItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        int[] settings = ThermalRelayAttachment.SETTINGS;
        tooltip.add(Component.translatable("switchgear.tooltip.setting_range", settings[0], settings[settings.length - 1])
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.thermal.setting", settings[ThermalRelayAttachment.settingOf(stack)])
                .withStyle(ChatFormatting.GRAY));
    }
}