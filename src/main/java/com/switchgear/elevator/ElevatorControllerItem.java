package com.switchgear.elevator;

import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.contraptions.elevator.ElevatorContactBlock;
import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/** Remembers the elevator whose contact was clicked. Without that, the device takes the closest one. */
public class ElevatorControllerItem extends Item {
    public ElevatorControllerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (!(level.getBlockState(context.getClickedPos()).getBlock() instanceof ElevatorContactBlock))
            return InteractionResult.PASS;
        if (!level.isClientSide()) {
            stack.set(Switchgear.ELEVATOR_CONTACT.get(), context.getClickedPos());
            AllSoundEvents.CONFIRM.playOnServer(level, context.getClickedPos(), 0.5f, 1.4f);
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.translatable("switchgear.elevator.linked").withStyle(ChatFormatting.GREEN), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("switchgear.elevator." + (stack.has(Switchgear.ELEVATOR_CONTACT.get()) ? "linked" : "tooltip")).withStyle(ChatFormatting.GRAY));
    }
}
