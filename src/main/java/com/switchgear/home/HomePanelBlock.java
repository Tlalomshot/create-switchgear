package com.switchgear.home;

import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlock;
import com.george_vi.electroenergetics.content.electrical_panel.ElectricalPanelBlockEntity;
import com.switchgear.ThreePoleAttachment;
import net.createmod.catnip.math.VecHelper;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * An electrical panel with a built-in rail, walls around the devices, and a door. Neighbours of the same kind become one case
 * with one door. Everything that fits into the panel of Electro Energetics fits here, too.
 */
public class HomePanelBlock extends ElectricalPanelBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** Like TOP and BOTTOM: whether the case ends there. As one looks at the front. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    private static final int MOST_BLOCKS = 256;
    /** Between the front of the walls and the devices, in blocks. */
    private static final double INSIDE = 10 / 16d;

    public final HomePanelKind kind;
    private final Map<BlockState, VoxelShape> shapes;

    public HomePanelBlock(Properties properties, HomePanelKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OPEN, true)
                .setValue(TOP, true).setValue(BOTTOM, true).setValue(LEFT, true).setValue(RIGHT, true));
        shapes = getShapeForEachState(HomePanelBlock::shape);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN, LEFT, RIGHT);
    }

    // ---- shape

    private static VoxelShape shape(BlockState state) {
        VoxelShape shape = state.getValue(OPEN) ? box(0, 0, 11, 16, 16, 16) : box(0, 0, 5.2, 16, 16, 16);
        if (state.getValue(OPEN)) {
            // Seen from the front, x grows to the left.
            if (state.getValue(LEFT))
                shape = Shapes.or(shape, box(14.5, 0, 6, 16, 16, 11));
            if (state.getValue(RIGHT))
                shape = Shapes.or(shape, box(0, 0, 6, 1.5, 16, 11));
            if (state.getValue(TOP))
                shape = Shapes.or(shape, box(0, 14.5, 6, 16, 16, 11));
            if (state.getValue(BOTTOM))
                shape = Shapes.or(shape, box(0, 0, 6, 16, 1.5, 11));
        }
        return VoxelShaper.forHorizontal(shape, Direction.NORTH).get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state);
    }

    // ---- neighbours

    public static Direction left(BlockState state) {
        return state.getValue(FACING).getClockWise();
    }

    private boolean joins(BlockState state, BlockState other) {
        return other.getBlock() == this && other.getValue(FACING) == state.getValue(FACING);
    }

    private BlockState withEnds(BlockState state, BlockGetter level, BlockPos pos) {
        return state.setValue(LEFT, !joins(state, level.getBlockState(pos.relative(left(state)))))
                .setValue(RIGHT, !joins(state, level.getBlockState(pos.relative(left(state).getOpposite()))))
                .setValue(TOP, !joins(state, level.getBlockState(pos.above())))
                .setValue(BOTTOM, !joins(state, level.getBlockState(pos.below())));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null)
            return null;
        // The door of a case is open or closed as a whole.
        for (Direction side : new Direction[]{left(state), left(state).getOpposite(), Direction.UP, Direction.DOWN}) {
            BlockState other = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            if (joins(state, other))
                state = state.setValue(OPEN, other.getValue(OPEN));
        }
        return withEnds(state, context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        BlockState updated = super.updateShape(state, direction, neighborState, level, pos, neighborPos);
        return updated.getBlock() == this ? withEnds(updated, level, pos) : updated;
    }

    // ---- door

    /** Opens or closes the whole case. */
    public void toggle(Level level, BlockPos start, BlockState state) {
        boolean open = !state.getValue(OPEN);
        Set<BlockPos> found = new HashSet<>(Set.of(start));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(found);
        while (!next.isEmpty() && found.size() < MOST_BLOCKS) {
            BlockPos pos = next.poll();
            for (Direction side : new Direction[]{left(state), left(state).getOpposite(), Direction.UP, Direction.DOWN})
                if (level.isLoaded(pos.relative(side)) && joins(state, level.getBlockState(pos.relative(side))) && found.add(pos.relative(side)))
                    next.add(pos.relative(side));
        }
        for (BlockPos pos : found)
            level.setBlock(pos, level.getBlockState(pos).setValue(OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        boolean steel = kind == HomePanelKind.LOAD_CENTER;
        level.playSound(null, start, steel ? open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE
                : open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5f, steel ? 1.1f : 1.6f);
    }

    private ItemInteractionResult toggled(Level level, BlockPos pos, BlockState state) {
        // Also for the player who clicks, who would see the clicked block change before the others.
        toggle(level, pos, state);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    /** Whether somebody can reach the devices through this point. */
    public static boolean isInside(BlockState state, BlockPos pos, BlockHitResult hit) {
        Direction facing = state.getValue(FACING);
        if (!state.getValue(OPEN) || hit.getDirection() != facing)
            return false;
        return local(pos, facing, hit.getLocation()).z > INSIDE;
    }

    private static Vec3 local(BlockPos pos, Direction facing, Vec3 point) {
        return VecHelper.rotateCentered(point.subtract(Vec3.atLowerCornerOf(pos)), facing.toYRot() + 180, Direction.Axis.Y);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean tool = ThreePoleAttachment.isPanelTool(stack);
        if (!state.getValue(OPEN))
            return tool ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : toggled(level, pos, state);
        if (!isInside(state, pos, hit))
            return stack.isEmpty() ? toggled(level, pos, state) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

        boolean empty = level.getBlockEntity(pos) instanceof ElectricalPanelBlockEntity panel
                && panel.getHoveringAttachmentIndex(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos))) == null;
        if (empty && stack.isEmpty())
            return toggled(level, pos, state);
        // Paint would turn it into a panel of Electro Energetics.
        if (stack.getItem() instanceof DyeItem) {
            Vec3 at = local(pos, state.getValue(FACING), hit.getLocation());
            if (empty || at.x < 0.125 || at.x > 0.875 || at.y < 0.125 || at.y > 0.875)
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    /** Nobody takes a device out through the closed door. */
    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        if (!state.getValue(OPEN)) {
            toggled(context.getLevel(), context.getClickedPos(), state);
            return InteractionResult.SUCCESS;
        }
        return super.onSneakWrenched(state, context);
    }

    @Override
    public boolean isNodeAccessible(Level level, BlockPos pos, BlockState state, int id) {
        return state.getValue(OPEN);
    }
}
