package com.switchgear.tray;

import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Metal tray with a five core cable in it, for walls, floors and ceilings. Neighbours join by themselves. */
public class CableTrayBlock extends SimpleElectricalDeviceBlock<CableTrayDevice> implements IBE<CableTrayBlockEntity> {
    /** Away from the block that it is mounted on. */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** Whether it goes on there, by the direction in the model, which faces north. */
    public static final Map<Direction, BooleanProperty> ARMS = new LinkedHashMap<>();

    static {
        for (Direction direction : Direction.values())
            if (direction != Direction.SOUTH)
                ARMS.put(direction, BooleanProperty.create("arm_" + direction.getSerializedName()));
    }

    /** For every state, because the arms count too. */
    private final Map<BlockState, VoxelShape> shapes;
    private static final NodeConfigurator NODES = new NodeConfigurator.Builder()
            .add(8, 8, 13).add(8, 8, 13).add(8, 8, 13).add(8, 8, 13).add(8, 8, 13).add(8, 8, 12.4f).simple(Direction.NORTH);

    public CableTrayBlock(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState().setValue(FACING, Direction.UP);
        for (BooleanProperty arm : ARMS.values())
            state = state.setValue(arm, false);
        registerDefaultState(state);
        shapes = getShapeForEachState(CableTrayBlock::shape);
    }

    /** @param low and high for the axes x, y and z. @return the box, reaching to the edge of the block in a direction */
    private static VoxelShape reach(double[] low, double[] high, Direction to) {
        double[] a = low.clone(), b = high.clone();
        int axis = to.getAxis().ordinal();
        if (to.getAxisDirection() == Direction.AxisDirection.POSITIVE)
            b[axis] = 16;
        else
            a[axis] = 0;
        return box(a[0], a[1], a[2], b[0], b[1], b[2]);
    }

    /** The tray in the middle, and where it goes on. The arm away from the wall is only the cable. */
    private static VoxelShape shape(BlockState state) {
        Direction facing = state.getValue(FACING);
        int axis = facing.getAxis().ordinal();
        boolean positive = facing.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double[] low = {3, 3, 3}, high = {13, 13, 13};
        low[axis] = positive ? 0 : 12;
        high[axis] = positive ? 4 : 16;
        VoxelShape shape = box(low[0], low[1], low[2], high[0], high[1], high[2]);
        for (var arm : ARMS.entrySet()) {
            if (!state.getValue(arm.getValue()))
                continue;
            if (arm.getKey() == Direction.NORTH) {
                double[] a = {4, 4, 4}, b = {12, 12, 12};
                shape = Shapes.or(shape, reach(a, b, facing));
            } else {
                shape = Shapes.or(shape, reach(low, high, toWorld(facing, arm.getKey())));
            }
        }
        return shape;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING));
        ARMS.values().forEach(builder::add);
    }

    /** Turns a direction of the model like the block states do. */
    static Direction toWorld(Direction facing, Direction model) {
        if (facing.getAxis().isHorizontal()) {
            if (model.getAxis().isVertical())
                return model;
            Direction turned = model;
            for (Direction d = Direction.NORTH; d != facing; d = d.getClockWise())
                turned = turned.getClockWise();
            return turned;
        }
        boolean up = facing == Direction.UP;
        return switch (model) {
            case NORTH -> facing;
            case SOUTH -> facing.getOpposite();
            case UP -> up ? Direction.SOUTH : Direction.NORTH;
            case DOWN -> up ? Direction.NORTH : Direction.SOUTH;
            default -> model;
        };
    }

    /** @return the directions in the world in which it goes on, as bits */
    static int sides(BlockState state) {
        int sides = 0;
        for (var arm : ARMS.entrySet())
            if (state.getValue(arm.getValue()))
                sides |= 1 << toWorld(state.getValue(FACING), arm.getKey()).ordinal();
        return sides;
    }

    private static BlockState withArms(BlockGetter level, BlockPos pos, BlockState state) {
        for (var arm : ARMS.entrySet()) {
            Direction side = toWorld(state.getValue(FACING), arm.getKey());
            BlockState other = level.getBlockState(pos.relative(side));
            // The other one must not have its back here.
            state = state.setValue(arm.getValue(), other.getBlock() instanceof CableTrayBlock && other.getValue(FACING) != side);
        }
        return state;
    }

    /** At the end of another tray it goes on at the same wall, unless the player sneaks. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace(), facing = face;
        BlockState clicked = context.getLevel().getBlockState(context.getClickedPos().relative(face.getOpposite()));
        if (!context.replacingClickedOnBlock() && !context.isSecondaryUseActive() && clicked.getBlock() instanceof CableTrayBlock && clicked.getValue(FACING).getAxis() != face.getAxis())
            facing = clicked.getValue(FACING);
        return withArms(context.getLevel(), context.getClickedPos(), defaultBlockState().setValue(FACING, facing));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return withArms(level, pos, state);
    }

    /** The arms depend on the neighbours, so it is not turned. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state);
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        return new HashMap<>(NODES.getNodes(state.getValue(FACING)));
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return NODES.getNodePos(state.getValue(FACING), id);
    }

    @Override
    public boolean isNodeAccessible(Level level, BlockPos pos, BlockState state, int id) {
        return id == CableTrayDevice.CABLE;
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 4 / 16f;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node.cable");
    }

    @Override
    public SimulatedDeviceType<CableTrayDevice> getDevice() {
        return Switchgear.TRAY_DEVICE.get();
    }

    @Override
    public Class<CableTrayBlockEntity> getBlockEntityClass() {
        return CableTrayBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CableTrayBlockEntity> getBlockEntityType() {
        return Switchgear.TRAY_BLOCK_ENTITY.get();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
}