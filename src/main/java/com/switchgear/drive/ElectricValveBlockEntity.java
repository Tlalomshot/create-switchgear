package com.switchgear.drive;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.pipes.StraightPipeBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

public class ElectricValveBlockEntity extends SmartBlockEntity implements CoilDevice.Owner, IHaveGoggleInformation {
    private Boolean powered;
    private double volts;
    private double shownVolts;

    public ElectricValveBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        behaviours.add(new StraightPipeBlockEntity.StraightPipeFluidTransportBehaviour(this) {
            @Override
            public boolean canHaveFlowToward(BlockState state, Direction direction) {
                return state.getBlock() instanceof ElectricValveBlock && state.getValue(ElectricValveBlock.AXIS) == direction.getAxis();
            }

            @Override
            public boolean canPullFluidFrom(FluidStack fluid, BlockState state, Direction direction) {
                return state.getBlock() instanceof ElectricValveBlock && state.getValue(ElectricValveBlock.OPEN) && super.canPullFluidFrom(fluid, state, direction);
            }
        });
    }

    @Override
    public void follow(boolean powered, double volts) {
        this.powered = powered;
        this.volts = volts;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide() || powered == null)
            return;
        BlockState state = getBlockState();
        boolean open = powered != state.getValue(ElectricValveBlock.INVERTED);
        if (open != state.getValue(ElectricValveBlock.OPEN)) {
            level.setBlock(worldPosition, state.setValue(ElectricValveBlock.OPEN, open), Block.UPDATE_ALL);
            CEESoundEvents.playOnServer(level, worldPosition, (open ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.6f, 0.8f);
        }
        if (Math.abs(volts - shownVolts) > 1 && level.getGameTime() % 10 == 0) {
            shownVolts = volts;
            sendData();
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("Volts", shownVolts);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        shownVolts = tag.getDouble("Volts");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        boolean open = getBlockState().getValue(ElectricValveBlock.OPEN);
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        Tooltips.state(tooltip, open ? "valve_open" : "valve_closed", open);
        Tooltips.value(tooltip, "voltage", Math.round(shownVolts) + "V");
        if (com.switchgear.device.ControlVoltage.isTooHigh(shownVolts))
            Tooltips.line(tooltip, "supply", com.switchgear.device.ControlVoltage.warning());
        Tooltips.hint(tooltip, getBlockState().getValue(ElectricValveBlock.INVERTED) ? "valve_normally_open" : "valve_normally_closed");
        return true;
    }
}