package com.switchgear.wiretag;

import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.simibubi.create.AllSoundEvents;
import com.switchgear.Switchgear;
import com.switchgear.client.WireTagClient;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Puts a number on a wire. A click on its terminal is enough, and the next one gets the next number. */
public class WireTagItem extends Item {
    /** [blocks] beside the line of sight */
    private static final double NEAR = 0.16;
    public final boolean yellow;

    public WireTagItem(Properties properties, boolean yellow) {
        super(properties);
        this.yellow = yellow;
    }

    public static String text(ItemStack stack) {
        return stack.getOrDefault(Switchgear.TAG_TEXT.get(), "1");
    }

    /** @return the terminal of a block that the player looks at, or null */
    public static InWorldNode aimed(Level level, Player player, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ElectricalDeviceBlock<?> block))
            return null;
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        InWorldNode best = null;
        double closest = NEAR;
        for (int id : block.getNodePositions(level, pos, state).keySet()) {
            Vec3 at = block.getNodePosition(level, pos, state, id);
            if (at == null)
                continue;
            Vec3 way = at.add(Vec3.atLowerCornerOf(pos)).subtract(eye);
            double beside = way.subtract(look.scale(way.dot(look))).length();
            if (beside < closest) {
                closest = beside;
                best = new InWorldNode(id, pos);
            }
        }
        return best;
    }

    /** Before the panel, whose devices would take the click for one on their buttons. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof ElectricalDeviceBlock<?>))
            return InteractionResult.PASS;
        InWorldNode node = aimed(context.getLevel(), player, context.getClickedPos());
        if (!(context.getLevel() instanceof ServerLevel level))
            return InteractionResult.SUCCESS;
        String text = text(stack);
        if (node == null) {
            player.displayClientMessage(Component.translatable("switchgear.wire_tag.aim").withStyle(ChatFormatting.GOLD), true);
        } else if (player.isShiftKeyDown()) {
            int count = WireTags.get(level).remove(level, node);
            if (count > 0) {
                if (!player.isCreative())
                    player.getInventory().placeItemBackInInventory(new ItemStack(this, count));
                AllSoundEvents.WRENCH_REMOVE.playOnServer(level, context.getClickedPos(), 0.4f, 1.6f);
            }
        } else if (WireTags.get(level).put(level, node, text, yellow)) {
            player.displayClientMessage(Component.translatable("switchgear.wire_tag.done", text).withStyle(ChatFormatting.GREEN), true);
            AllSoundEvents.WRENCH_ROTATE.playOnServer(level, context.getClickedPos(), 0.4f, 1.8f);
            stack.set(Switchgear.TAG_TEXT.get(), WireTag.next(text));
            stack.consume(1, player);
        } else {
            player.displayClientMessage(Component.translatable("switchgear.wire_tag.no_wire").withStyle(ChatFormatting.GOLD), true);
        }
        return InteractionResult.SUCCESS;
    }

    /** In the air: what comes next */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND)
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        if (level.isClientSide())
            WireTagClient.edit(player.getItemInHand(hand));
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.empty().append(super.getName(stack)).append(" [" + text(stack) + "]");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        for (String line : new String[]{"click", "text", "remove"})
            tooltip.add(Component.translatable("switchgear.wire_tag.tooltip." + line).withStyle(line.equals("remove") ? ChatFormatting.DARK_GRAY : ChatFormatting.GRAY));
    }
}