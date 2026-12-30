package com.switchgear.pendant;

import com.simibubi.create.foundation.block.IBE;
import com.switchgear.Switchgear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** The lower end of a pendant. A click takes the control into the hand, another one hangs it up again. */
public class PendantBlock extends Block implements IBE<PendantBlockEntity> {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Directly under the ceiling, without a cable of its own */
    public static final BooleanProperty TOP = PendantCableBlock.TOP;
    /** Somebody has the control in the hand. */
    public static final BooleanProperty TAKEN = BooleanProperty.create("taken");
    private static final VoxelShape SHAPE = box(4.3, 0, 4.3, 11.7, 16, 11.7);

    public PendantBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TOP, false).setValue(TAKEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TOP, TAKEN);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return PendantCableBlock.hangs(level, pos);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return direction == Direction.UP && !PendantCableBlock.hangs(level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND)
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (level.getBlockEntity(pos) instanceof PendantBlockEntity pendant && player instanceof net.minecraft.server.level.ServerPlayer server)
            pendant.use(server);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof PendantBlockEntity pendant && player instanceof net.minecraft.server.level.ServerPlayer server)
            pendant.use(server);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static ItemStack item(net.minecraft.world.level.block.entity.BlockEntity be) {
        ItemStack stack = new ItemStack(Switchgear.PENDANT_ITEM.get());
        if (be instanceof PendantBlockEntity pendant && pendant.card() != null)
            stack.set(Switchgear.PENDANT_CARD.get(), pendant.card());
        return stack;
    }

    /** It remembers its card. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(item(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY)));
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return item(level.getBlockEntity(pos));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!newState.is(this) && !level.isClientSide() && level.getBlockEntity(pos) instanceof PendantBlockEntity pendant)
            pendant.link(null);
        IBE.onRemove(state, level, pos, newState);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public Class<PendantBlockEntity> getBlockEntityClass() {
        return PendantBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PendantBlockEntity> getBlockEntityType() {
        return Switchgear.PENDANT_BLOCK_ENTITY.get();
    }
}