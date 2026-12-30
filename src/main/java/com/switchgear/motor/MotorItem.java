package com.switchgear.motor;

import com.switchgear.PanoConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class MotorItem extends BlockItem {
    private final MotorKind kind;

    public MotorItem(MotorBlock block, Properties properties) {
        super(block, properties);
        this.kind = block.kind;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        // Server configs are not there yet in the title screen, where some mods collect the tooltips.
        if (PanoConfig.SPEC.isLoaded())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.stress", String.format("%,.0f", kind.stress()), kind.ratedRpm())
                    .withStyle(ChatFormatting.GRAY));
        if (!kind.isSlipRing() && !kind.isSynchronous())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.slip", Math.round(kind.ratedRpm() - kind.slip())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.motor.current", String.format("%.1f", kind.lineAmps()),
                String.format("%.0f", kind.lineAmps() * 6.5)).withStyle(ChatFormatting.GRAY));
        if (kind.hasSixEnds())
            tooltip.add(Component.translatable("switchgear.tooltip.motor." + (kind.isHighVoltage() ? "red" : kind.isSmall() ? "230" : "690")).withStyle(ChatFormatting.GRAY));
        if (kind.hasSixEnds())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.three_wires", kind.isHighVoltage() ? 690 : 400).withStyle(ChatFormatting.GRAY));
        if (kind.isSlipRing())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.slip_ring", String.format("%.1f", 230 / kind.amps * 0.6)).withStyle(ChatFormatting.GRAY));
        if (kind.isSynchronous())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.synchronous").withStyle(ChatFormatting.GRAY));
        if (kind.isTwoSpeed())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.dahlander").withStyle(ChatFormatting.GRAY));
        if (kind.isBig())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.big").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.tooltip.motor.plate").withStyle(ChatFormatting.DARK_GRAY));
        if (kind.isLong())
            tooltip.add(Component.translatable("switchgear.tooltip.motor.long", kind.length()).withStyle(ChatFormatting.DARK_GRAY));
    }
}