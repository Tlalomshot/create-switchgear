package com.switchgear.door;

import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Locks the doors of a cabinet. Every key gets its own number when it is used for the first time. */
public class CabinetKeyItem extends Item {
    public CabinetKeyItem(Properties properties) {
        super(properties);
    }

    static int number(ItemStack stack, Level level) {
        Integer number = stack.get(Switchgear.KEY_NUMBER.get());
        if (number == null) {
            number = 1 + level.random.nextInt(Integer.MAX_VALUE - 1);
            stack.set(Switchgear.KEY_NUMBER.get(), number);
        }
        return number;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Integer number = stack.get(Switchgear.KEY_NUMBER.get());
        if (number != null)
            tooltip.add(Component.translatable("switchgear.key.number", String.format("%04d", number % 10_000)).withStyle(ChatFormatting.GRAY));
    }
}