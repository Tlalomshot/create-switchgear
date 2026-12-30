package com.switchgear.light;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The shade of a standing lamp. Its foot is below and decides everything. */
public class LampTopBlock extends Block implements IWrenchable, com.simibubi.create.api.schematic.requirement.SpecialBlockItemRequirement {
    private static final VoxelShape POLE = box(7.4, 0, 7.4, 8.6, 5, 8.6);
    private static final VoxelShape[] SHAPES = {Shapes.or(POLE, box(4, 3.7, 4, 12, 11.3, 12)), Shapes.or(POLE, box(4.2, 4.4, 4.2, 11.8, 12, 11.8)), Shapes.or(POLE, box(2.6, 3.5, 2.6, 13.4, 11.4, 13.4))};

    public LampTopBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LampBlock.LIGHT, 0).setValue(HomeStyle.PROPERTY, HomeStyle.MODERN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LampBlock.LIGHT, HomeStyle.PROPERTY);
    }

    private static LampBlock lamp(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos.below()).getBlock() instanceof LampBlock lamp && lamp.kind == LampKind.FLOOR ? lamp : null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(HomeStyle.PROPERTY).ordinal()];
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return lamp(level, pos) == null ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                : level.getBlockState(pos.below()).useItemOn(stack, level, player, hand, hit.withPosition(pos.below()));
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        BlockPos foot = context.getClickedPos().below();
        LampBlock lamp = lamp(context.getLevel(), context.getClickedPos());
        return lamp == null ? IWrenchable.super.onSneakWrenched(state, context) : lamp.onSneakWrenched(context.getLevel().getBlockState(foot), new UseOnContext(context.getLevel(), context.getPlayer(), context.getHand(),
                context.getItemInHand(), new BlockHitResult(context.getClickLocation(), context.getClickedFace(), foot, false)));
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        LampBlock lamp = lamp(level, pos);
        if (lamp != null && player.isCreative()) {
            // Otherwise it would drop the lamp.
            lamp.playerWillDestroy(level, pos.below(), level.getBlockState(pos.below()), player);
            level.removeBlock(pos.below(), false);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide() && !newState.is(this) && lamp(level, pos) != null)
            level.destroyBlock(pos.below(), true);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** A schematic only needs the foot. */
    @Override
    public ItemRequirement getRequiredItems(BlockState state, BlockEntity be) {
        return ItemRequirement.NONE;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        LampBlock lamp = lamp(level, pos);
        return lamp == null ? ItemStack.EMPTY : HomeStyle.item(lamp, state);
    }
}
