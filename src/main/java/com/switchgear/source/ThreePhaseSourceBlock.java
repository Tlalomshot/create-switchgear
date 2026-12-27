package com.switchgear.source;

import com.switchgear.Switchgear;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Looks and works like the creative battery of Electro Energetics, but has three phases. */
public class ThreePhaseSourceBlock extends SimpleElectricalDeviceBlock<ThreePhaseSourceDevice> implements IBE<ThreePhaseSourceBlockEntity> {
    private static final NodeConfigurator NODES = new NodeConfigurator.Builder()
            .add(12, 16, 5).add(8, 16, 5).add(4, 16, 5).add(10, 16, 11).add(6, 16, 11).simple(Direction.NORTH);
    private static final String[] NODE_NAMES = {"l1_out", "l2_out", "l3_out", "n", "pe"};

    public ThreePhaseSourceBlock(Properties properties) {
        super(properties);
    }

    @Override
    public CompoundTag getDefaultDeviceData(Level level, BlockPos pos, BlockState state) {
        CompoundTag tag = new CompoundTag();
        if (level.getBlockEntity(pos) instanceof ThreePhaseSourceBlockEntity be) {
            tag.putDouble("Voltage", be.voltage.getVoltage());
            tag.putInt("Hertz", be.frequency.getValue());
        }
        return tag;
    }

    /** Swaps two phases. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level))
            return InteractionResult.SUCCESS;
        ThreePhaseSourceDevice device = DevicesSavedData.load(level).getDevice(context.getClickedPos(), ThreePhaseSourceDevice.class);
        if (device != null) {
            device.reversed = !device.reversed;
            IWrenchable.playRotateSound(level, context.getClickedPos());
            if (context.getPlayer() != null)
                context.getPlayer().displayClientMessage(Component.translatable("switchgear.source.sequence", device.reversed ? "L1-L3-L2" : "L1-L2-L3"), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        return new HashMap<>(NODES.getNodes(Direction.NORTH));
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return NODES.getNodePos(Direction.NORTH, id);
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return 2.5f / 16f;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable("switchgear.node." + NODE_NAMES[Math.min(id, NODE_NAMES.length - 1)]);
    }

    @Override
    public SimulatedDeviceType<ThreePhaseSourceDevice> getDevice() {
        return Switchgear.SOURCE_DEVICE.get();
    }

    @Override
    public Class<ThreePhaseSourceBlockEntity> getBlockEntityClass() {
        return ThreePhaseSourceBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends ThreePhaseSourceBlockEntity> getBlockEntityType() {
        return Switchgear.SOURCE_BLOCK_ENTITY.get();
    }
}