package com.switchgear.servo;

import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.DirectionalKineticElectricBlock;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.simibubi.create.foundation.block.IBE;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;

public class ServoBlock extends DirectionalKineticElectricBlock<ServoDevice> implements IBE<ServoBlockEntity> {
    private static final VoxelShaper SHAPE = VoxelShaper.forDirectional(box(1, 0, 1, 15, 15, 15.6), Direction.NORTH);
    private static final NodeConfigurator NODES = new NodeConfigurator.Builder().add(14, 2.4f, 14.3f).add(12, 2.4f, 14.3f).add(10, 2.4f, 14.3f)
            .add(8, 2.4f, 14.3f).add(6, 2.4f, 14.3f).add(4, 2.4f, 14.3f).add(2, 2.4f, 14.3f)
            // From a servo drive, on the plug at the top.
            .add(9.4f, 16, 10.8f).add(8, 16, 10.8f).add(6.6f, 16, 10.8f).simple(Direction.NORTH);
    private static final String[] NODE_NAMES = {"l", "n", "pe", "s1", "s2", "11", "14", "u", "v", "w"};

    public final ServoKind kind;

    public ServoBlock(Properties properties, ServoKind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(state.getValue(FACING));
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(FACING);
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
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return (id < 7 ? 1.8f : 1.3f) / 16f;
    }

    @Override
    public boolean canSelfConnect(Level level, BlockPos pos, BlockState state, int id1, int id2) {
        return true;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node." + NODE_NAMES[Math.min(id, NODE_NAMES.length - 1)]);
    }

    @Override
    public SimulatedDeviceType<ServoDevice> getDevice() {
        return Switchgear.SERVO_DEVICES.get(kind).get();
    }

    @Override
    public Class<ServoBlockEntity> getBlockEntityClass() {
        return ServoBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ServoBlockEntity> getBlockEntityType() {
        return Switchgear.SERVO_BLOCK_ENTITY.get();
    }
}