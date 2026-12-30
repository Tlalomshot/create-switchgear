package com.switchgear.pendant;

import com.switchgear.Switchgear;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Hangs a pendant from the ceiling, with a cable that is long enough to reach it. */
public class PendantItem extends BlockItem {
    /** [blocks] */
    private static final int LONGEST = 16;

    public PendantItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** @return how many blocks of cable are above it. Then it hangs one block above the floor. */
    static int cable(Level level, BlockPos first) {
        int free = 0;
        while (free <= LONGEST + 2 && level.getBlockState(first.below(free)).canBeReplaced())
            free++;
        // Without a floor it stays near the ceiling.
        return free > LONGEST + 2 ? 2 : Math.max(0, free - 2);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        BlockPos first = context.getClickedPos().below();
        if (context.getClickedFace() != Direction.DOWN || !level.getBlockState(first).canBeReplaced() || !PendantCableBlock.hangs(level, first)) {
            if (player != null)
                player.displayClientMessage(Component.translatable("switchgear.pendant.ceiling").withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.FAIL;
        }
        if (player != null && !level.mayInteract(player, first))
            return InteractionResult.FAIL;
        if (level.isClientSide())
            return InteractionResult.SUCCESS;
        int cable = cable(level, first);
        BlockState own = getBlock().defaultBlockState().setValue(PendantBlock.FACING, context.getHorizontalDirection().getOpposite()).setValue(PendantBlock.TOP, cable == 0);
        // From below, because a cable without anything at its end does not stay.
        for (int i = cable; i >= 0; i--)
            level.setBlock(first.below(i), i == cable ? own : Switchgear.PENDANT_CABLE.get().defaultBlockState().setValue(PendantCableBlock.TOP, i == 0), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        ItemStack stack = context.getItemInHand();
        if (level.getBlockEntity(first.below(cable)) instanceof PendantBlockEntity pendant && stack.has(Switchgear.PENDANT_CARD.get()))
            pendant.link(stack.get(Switchgear.PENDANT_CARD.get()));
        level.playSound(null, first.below(cable), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8f, 1);
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("switchgear.pendant." + (stack.has(Switchgear.PENDANT_CARD.get()) ? "tooltip.linked" : "tooltip.link")).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("switchgear.pendant.tooltip.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}