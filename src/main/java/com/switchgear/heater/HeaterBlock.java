package com.switchgear.heater;

import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.foundation.block.IBE;
import com.switchgear.Switchgear;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;

/** Stands below basins and boilers instead of a blaze burner. They look for the same property. */
public class HeaterBlock extends SimpleElectricalDeviceBlock<HeaterDevice> implements IBE<HeaterBlockEntity> {
    /** The side with the terminals. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<HeatLevel> HEAT_LEVEL = BlazeBurnerBlock.HEAT_LEVEL;

    public final HeaterKind kind;
    private final VoxelShaper shape;

    public HeaterBlock(Properties properties, HeaterKind kind) {
        super(properties);
        this.kind = kind;
        this.shape = VoxelShaper.forHorizontal(kind.threePhase()
                ? Shapes.or(box(1, 0, 2, 15, 9, 15), box(1, 9, 2.5, 15, 16, 14.5), box(1.4, 2, 0, 14.6, 6, 2))
                : Shapes.or(box(2, 0, 2, 14, 9, 14), box(2.4, 9, 2.2, 13.6, 16, 13), box(3, 2, 0, 7, 6, 2), box(9, 2, 0, 13, 6, 2)), Direction.NORTH);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HEAT_LEVEL, HeatLevel.NONE));
    }

    /** Light that it gives. */
    public static int light(BlockState state) {
        return switch (state.getValue(HEAT_LEVEL)) {
            case NONE -> 0;
            case SMOULDERING -> 3;
            case FADING, KINDLED -> 11;
            case SEETHING -> 14;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder.add(FACING, HEAT_LEVEL));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape.get(state.getValue(FACING));
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (state.getValue(HEAT_LEVEL).isAtLeast(HeatLevel.FADING) && entity instanceof LivingEntity && !entity.isSteppingCarefully())
            entity.hurt(level.damageSources().hotFloor(), state.getValue(HEAT_LEVEL) == HeatLevel.SEETHING ? 2 : 1);
        super.stepOn(level, pos, state, entity);
    }

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        return new HashMap<>(kind.nodes.getNodes(state.getValue(FACING)));
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return kind.nodes.getNodePos(state.getValue(FACING), id);
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 4 / 16f;
    }

    @Override
    public boolean canSelfConnect(Level level, BlockPos pos, BlockState state, int id1, int id2) {
        return true;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node." + kind.nodeNames[Math.min(id, kind.nodeNames.length - 1)]);
    }

    @Override
    public SimulatedDeviceType<HeaterDevice> getDevice() {
        return Switchgear.HEATER_DEVICES.get(kind).get();
    }

    @Override
    public Class<HeaterBlockEntity> getBlockEntityClass() {
        return HeaterBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends HeaterBlockEntity> getBlockEntityType() {
        return Switchgear.HEATER_BLOCK_ENTITY.get();
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }
}
