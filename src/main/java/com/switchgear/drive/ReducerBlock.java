package com.switchgear.drive;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.foundation.block.IBE;
import com.switchgear.Switchgear;
import com.switchgear.motor.MotorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A gearbox whose ratio can be set. The slow shaft is at its front. */
public class ReducerBlock extends DirectionalKineticBlock implements IBE<ReducerBlockEntity> {
    public ReducerBlock(Properties properties) {
        super(properties);
    }

    /** Its fast side goes to a motor, or else to any shaft that points here. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        LevelReader level = context.getLevel();
        Direction facing = null;
        for (Direction side : Direction.values()) {
            BlockPos next = context.getClickedPos().relative(side);
            BlockState state = level.getBlockState(next);
            if (!(state.getBlock() instanceof IRotate rotating) || !rotating.hasShaftTowards(level, next, state, side.getOpposite()))
                continue;
            if (facing == null || state.getBlock() instanceof MotorBlock)
                facing = side.getOpposite();
        }
        return defaultBlockState().setValue(FACING, facing != null ? facing : context.getNearestLookingDirection());
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public Class<ReducerBlockEntity> getBlockEntityClass() {
        return ReducerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ReducerBlockEntity> getBlockEntityType() {
        return Switchgear.REDUCER_BLOCK_ENTITY.get();
    }
}
