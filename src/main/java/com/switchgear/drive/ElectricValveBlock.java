package com.switchgear.drive;

import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pipes.IAxisPipe;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.TickPriority;

import java.util.HashMap;
import java.util.Map;

/** Solenoid valve in a pipe of Create. Open while there is voltage, or the other way round after a click with the wrench. */
public class ElectricValveBlock extends SimpleElectricalDeviceBlock<CoilDevice> implements IBE<ElectricValveBlockEntity>, IAxisPipe {
    /** Of the pipe. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** Normally open: voltage closes it. */
    public static final BooleanProperty INVERTED = BlockStateProperties.INVERTED;

    private static final VoxelShaper SHAPE = VoxelShaper.forDirectional(Shapes.or(box(3, 3, 0, 13, 13, 16), box(2.5, 2.5, 4.5, 13.5, 13, 11.5), box(4, 13, 4, 12, 16, 12)), Direction.NORTH);
    private static final NodeConfigurator NODES = new NodeConfigurator.Builder().add(13, 14.6f, 8).add(3, 14.6f, 8).simple(Direction.NORTH);

    public ElectricValveBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z).setValue(OPEN, false).setValue(INVERTED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(AXIS, OPEN, INVERTED));
    }

    /** The front of the model for an axis. */
    private static Direction front(BlockState state) {
        return switch (state.getValue(AXIS)) {
            case X -> Direction.EAST;
            case Y -> Direction.UP;
            case Z -> Direction.NORTH;
        };
    }

    @Override
    public Direction.Axis getAxis(BlockState state) {
        return state.getValue(AXIS);
    }

    /** Lines up with a pipe next to it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction look = context.getNearestLookingDirection();
        Direction.Axis axis = look.getAxis();
        for (Direction side : new Direction[]{context.getClickedFace().getOpposite(), look, look.getOpposite(), Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN}) {
            BlockPos next = context.getClickedPos().relative(side);
            if (FluidPipeBlock.canConnectTo(context.getLevel(), next, context.getLevel().getBlockState(next), side)) {
                axis = side.getAxis();
                break;
            }
        }
        return defaultBlockState().setValue(AXIS, axis);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(front(state));
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (context.getLevel() instanceof ServerLevel level) {
            BlockState changed = state.cycle(INVERTED);
            level.setBlock(context.getClickedPos(), changed, Block.UPDATE_ALL);
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.translatable("switchgear.valve." + (changed.getValue(INVERTED) ? "normally_open" : "normally_closed")), true);
        }
        return InteractionResult.SUCCESS;
    }

    // ---- the pipes have to notice when something changes

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!level.isClientSide() && state != oldState)
            level.scheduleTick(pos, this, 1, TickPriority.HIGH);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block other, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, other, from, moving);
        if (!level.isClientSide())
            level.scheduleTick(pos, this, 1, TickPriority.HIGH);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.tick(state, level, pos, random);
        FluidPropagator.propagateChangedPipe(level, pos, state);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide())
            FluidPropagator.propagateChangedPipe(level, pos, state);
        super.onRemove(state, level, pos, newState, moving);
    }

    // ---- terminals

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        return new HashMap<>(NODES.getNodes(front(state)));
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return NODES.getNodePos(front(state), id);
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 2.4f / 16f;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node.a" + (id + 1));
    }

    @Override
    public SimulatedDeviceType<CoilDevice> getDevice() {
        return Switchgear.VALVE_DEVICE.get();
    }

    @Override
    public Class<ElectricValveBlockEntity> getBlockEntityClass() {
        return ElectricValveBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ElectricValveBlockEntity> getBlockEntityType() {
        return Switchgear.VALVE_BLOCK_ENTITY.get();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        Direction.Axis axis = state.getValue(AXIS);
        boolean quarter = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        return !quarter || axis == Direction.Axis.Y ? state : state.setValue(AXIS, axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
    }
}