package com.switchgear.drive;

import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import com.switchgear.motor.MotorKind;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.TickPriority;

/** Centrifugal pump that is flanged to a motor. It sucks at the front and delivers upwards. */
public class MotorPumpBlock extends HorizontalKineticBlock implements IBE<MotorPumpBlockEntity> {
    /** 0 without a motor, otherwise its kind + 1. The model then takes the size and the paint of that motor. */
    public static final IntegerProperty MOTOR = IntegerProperty.create("motor", 0, MotorKind.values().length);
    private static final VoxelShaper SHAPE = VoxelShaper.forHorizontal(Shapes.or(box(2, 0, 3, 14, 14, 13), box(3, 3, 0, 13, 13, 16), box(3, 14, 3, 13, 16, 13)), Direction.NORTH);

    public final PumpKind kind;

    public MotorPumpBlock(Properties properties, PumpKind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(MOTOR, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(MOTOR));
    }

    /** @return the motor whose shaft points here, whether it fits or not */
    static MotorKind motorAt(BlockGetter level, BlockPos pos, Direction facing) {
        BlockState state = level.getBlockState(pos.relative(facing.getOpposite()));
        return state.getBlock() instanceof MotorBlock motor && state.getValue(MotorBlock.FACING) == facing ? motor.kind : null;
    }

    private int motorBehind(BlockGetter level, BlockPos pos, Direction facing) {
        MotorKind motor = motorAt(level, pos, facing);
        return motor != null && kind.fits(motor) ? motor.ordinal() + 1 : 0;
    }

    /** Turns itself towards a motor whose shaft points here. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection();
        for (Direction side : Direction.Plane.HORIZONTAL)
            if (motorAt(context.getLevel(), context.getClickedPos(), side) != null)
                facing = side;
        return defaultBlockState().setValue(HORIZONTAL_FACING, facing).setValue(MOTOR, motorBehind(context.getLevel(), context.getClickedPos(), facing));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return state.setValue(MOTOR, motorBehind(level, pos, state.getValue(HORIZONTAL_FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(state.getValue(HORIZONTAL_FACING));
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(HORIZONTAL_FACING).getAxis();
    }

    /** Only the motors of this mod fit its flange. */
    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(HORIZONTAL_FACING).getOpposite() && motorBehind(level, pos, state.getValue(HORIZONTAL_FACING)) > 0;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!level.isClientSide() && state != oldState)
            level.scheduleTick(pos, this, 1, TickPriority.HIGH);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        FluidPropagator.propagateChangedPipe(level, pos, state);
        withBlockEntityDo(level, pos, MotorPumpBlockEntity::updatePressureChange);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide())
            FluidPropagator.propagateChangedPipe(level, pos, state);
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public Class<MotorPumpBlockEntity> getBlockEntityClass() {
        return MotorPumpBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends MotorPumpBlockEntity> getBlockEntityType() {
        return Switchgear.PUMP_BLOCK_ENTITY.get();
    }
}