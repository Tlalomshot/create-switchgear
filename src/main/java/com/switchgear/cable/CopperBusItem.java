package com.switchgear.cable;

import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Thick copper for the currents that melt every wire. */
public class CopperBusItem extends WireSpoolItem {
    public CopperBusItem(Properties properties) {
        super(properties, PanoWires.COPPER_BUS);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("switchgear.tooltip.copper_bus", PanoWires.BUS_AMPS, PanoWires.BUS_LENGTH).withStyle(ChatFormatting.GRAY));
    }
}
