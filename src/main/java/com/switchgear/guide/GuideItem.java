package com.switchgear.guide;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import com.switchgear.ThreePoleAttachment;
import com.switchgear.motor.MotorRearBlock;
import com.switchgear.rail.PanelAim;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/** Shows which wire comes next. First one chooses a circuit, then clicks on the devices for it. */
public class GuideItem extends Item {
    public GuideItem(Properties properties) {
        super(properties);
    }

    /** @return what was clicked on, or null if it is nothing electrical */
    static GuideState.Target target(Level level, Player player, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ElectricalPanelBlock) {
            ThreePoleAttachment device = PanelAim.aimed(level, player, ItemStack.EMPTY, hit);
            return device == null ? null : new GuideState.Target(device.pos, device.slot.ordinal());
        }
        if (state.getBlock() instanceof MotorRearBlock)
            pos = MotorRearBlock.motorPos(pos, state);
        return level.getBlockState(pos).getBlock() instanceof ElectricalDeviceBlock<?> ? new GuideState.Target(pos.immutable(), -1) : null;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        GuideState state = GuideState.of(stack);
        Level level = context.getLevel();
        if (player == null || state == null)
            return InteractionResult.PASS;
        if (player.isSecondaryUseActive()) {
            if (!level.isClientSide())
                back(stack, state, player);
            return InteractionResult.SUCCESS;
        }
        if (state.complete())
            return InteractionResult.PASS;
        GuideState.Target target = target(level, player, new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside()));
        if (target == null)
            return InteractionResult.PASS;
        if (!level.isClientSide())
            pick(stack, state, target, level, player);
        return InteractionResult.SUCCESS;
    }

    /** @return whether it fits */
    public static boolean pick(ItemStack stack, GuideState state, GuideState.Target target, Level level, Player player) {
        GuideScheme.Part part = state.circuit().parts.get(state.targets().size());
        String id = Guide.idOf(level, target);
        boolean used = state.targets().contains(target);
        if (used || id == null || !id.matches(part.ids())) {
            player.displayClientMessage(Component.translatable(used ? "switchgear.guide.used" : "switchgear.guide.other", part.label()).withStyle(ChatFormatting.RED), true);
            AllSoundEvents.DENY.playOnServer(level, player.blockPosition(), 0.5f, 1);
            return false;
        }
        stack.set(Switchgear.GUIDE_STATE.get(), state.with(target));
        AllSoundEvents.CONFIRM.playOnServer(level, player.blockPosition(), 0.5f, 1 + 0.1f * state.targets().size());
        return true;
    }

    private static void back(ItemStack stack, GuideState state, Player player) {
        stack.set(Switchgear.GUIDE_STATE.get(), state.withoutLast());
        player.displayClientMessage(Component.translatable("switchgear.guide.back"), true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide())
            com.switchgear.client.GuideClient.open(player.getItemInHand(hand));
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        GuideState state = GuideState.of(stack);
        if (state != null)
            tooltip.add(state.circuit().title().copy().withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("switchgear.guide.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
