package com.switchgear.cabinet;

import com.switchgear.Switchgear;
import com.switchgear.door.DoorBlock;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds a standing cabinet out of panels and doors, and enlarges it. Every module is one panel with its door, or a base.
 * What is already in the cabinet stays as it is.
 */
public class CabinetModuleItem extends Item {
    private static final int START_HEIGHT = 2;
    public static final int MAX_HEIGHT = 5;
    public static final int MAX_WIDTH = 8;

    public CabinetModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos base = findBase(level, context.getClickedPos());
        List<BlockPos> bases = new ArrayList<>();
        List<BlockPos> cells = new ArrayList<>();
        Direction facing;
        if (base == null) {
            // A new one, two panels high, on top of what was clicked.
            BlockPlaceContext place = new BlockPlaceContext(context);
            BlockPos pos = place.getClickedPos();
            facing = context.getHorizontalDirection().getOpposite();
            bases.add(pos);
            for (int i = 1; i <= START_HEIGHT; i++)
                cells.add(pos.above(i));
        } else {
            facing = level.getBlockState(base).getValue(CabinetBaseBlock.FACING);
            Direction left = facing.getClockWise();
            BlockPos first = base;
            while (isBase(level, first.relative(left), facing))
                first = first.relative(left);
            int width = 1;
            while (isBase(level, first.relative(left.getOpposite(), width), facing))
                width++;
            int height = height(level, base, facing);
            if (context.getClickedFace() == Direction.UP || context.getPlayer() != null && context.getPlayer().isShiftKeyDown()) {
                if (height >= MAX_HEIGHT)
                    return fail(context, "too_big");
                for (int i = 0; i < width; i++) {
                    BlockPos column = first.relative(left.getOpposite(), i);
                    // Columns that were taken apart are filled up again.
                    for (int y = height(level, column, facing) + 1; y <= height + 1; y++)
                        cells.add(column.above(y));
                }
            } else {
                if (width >= MAX_WIDTH)
                    return fail(context, "too_big");
                boolean toLeft;
                if (context.getClickedFace().getAxis() == left.getAxis()) {
                    toLeft = context.getClickedFace() == left;
                } else {
                    // The half of the whole front that was clicked.
                    double along = (context.getClickLocation().x - first.getX() - 0.5) * left.getStepX() + (context.getClickLocation().z - first.getZ() - 0.5) * left.getStepZ();
                    toLeft = along > -(width - 1) / 2d;
                }
                BlockPos column = toLeft ? first.relative(left) : first.relative(left.getOpposite(), width);
                bases.add(column);
                for (int y = 1; y <= height; y++)
                    cells.add(column.above(y));
            }
        }
        return build(context, facing, bases, cells);
    }

    private static InteractionResult build(UseOnContext context, Direction facing, List<BlockPos> bases, List<BlockPos> cells) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        for (BlockPos pos : bases)
            if (!isFree(level, pos))
                return fail(context, "no_space");
        for (BlockPos pos : cells)
            if (!isFree(level, pos) || !isFree(level, pos.relative(facing)))
                return fail(context, "no_space");
        int cost = bases.size() + cells.size();
        ItemStack stack = context.getItemInHand();
        if (player != null && !player.isCreative() && stack.getCount() < cost) {
            if (!level.isClientSide())
                player.displayClientMessage(Component.translatable("switchgear.cabinet_module.not_enough", cost).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (level.isClientSide())
            return InteractionResult.SUCCESS;

        for (BlockPos pos : bases)
            level.setBlockAndUpdate(pos, CabinetBaseBlock.withEnds(level, pos, Switchgear.CABINET_BASE.get().defaultBlockState().setValue(CabinetBaseBlock.FACING, facing)));
        for (BlockPos pos : cells) {
            level.setBlockAndUpdate(pos, CEEBlocks.ELECTRICAL_PANEL.getDefaultState().setValue(ElectricalPanelBlock.FACING, facing));
            BlockPos front = pos.relative(facing);
            BlockState door = Switchgear.DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, facing);
            // Joins doors that are open already.
            for (Direction side : new Direction[]{Direction.DOWN, Direction.UP, facing.getClockWise(), facing.getCounterClockWise()})
                if (level.getBlockState(front.relative(side)).getBlock() instanceof DoorBlock && level.getBlockState(front.relative(side)).getValue(DoorBlock.FACING) == facing)
                    door = door.setValue(DoorBlock.OPEN, level.getBlockState(front.relative(side)).getValue(DoorBlock.OPEN));
            level.setBlockAndUpdate(front, Block.updateFromNeighbourShapes(door, level, front));
            Switchgear.DOOR.get().dress(level, front, stack);
        }
        if (player == null || !player.isCreative())
            stack.shrink(cost);
        level.playSound(null, context.getClickedPos(), SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.9f);
        return InteractionResult.SUCCESS;
    }

    private static boolean isFree(Level level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getBlockState(pos).canBeReplaced();
    }

    private static boolean isBase(Level level, BlockPos pos, Direction facing) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof CabinetBaseBlock && state.getValue(CabinetBaseBlock.FACING) == facing;
    }

    private static int height(Level level, BlockPos base, Direction facing) {
        int height = 0;
        while (height < MAX_HEIGHT) {
            BlockState state = level.getBlockState(base.above(height + 1));
            if (!CEEBlocks.ELECTRICAL_PANEL.has(state) || state.getValue(ElectricalPanelBlock.FACING) != facing)
                break;
            height++;
        }
        return height;
    }

    /** @return the base below the part of a cabinet that was clicked, or null */
    private static BlockPos findBase(Level level, BlockPos clicked) {
        BlockState state = level.getBlockState(clicked);
        BlockPos pos = state.getBlock() instanceof DoorBlock ? clicked.relative(state.getValue(DoorBlock.FACING).getOpposite()) : clicked;
        for (int i = 0; i <= MAX_HEIGHT; i++) {
            BlockState below = level.getBlockState(pos.below(i));
            if (below.getBlock() instanceof CabinetBaseBlock)
                return pos.below(i);
            if (!CEEBlocks.ELECTRICAL_PANEL.has(below))
                return null;
        }
        return null;
    }

    private static InteractionResult fail(UseOnContext context, String reason) {
        if (context.getPlayer() != null && !context.getLevel().isClientSide())
            context.getPlayer().displayClientMessage(Component.translatable("switchgear.cabinet_module." + reason).withStyle(ChatFormatting.RED), true);
        return InteractionResult.FAIL;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(com.switchgear.door.DoorStyle.of(stack).title().copy().withStyle(ChatFormatting.GRAY));
        for (int i = 1; i <= 3; i++)
            tooltip.add(Component.translatable("switchgear.cabinet_module.tooltip_" + i).withStyle(ChatFormatting.GRAY));
    }
}