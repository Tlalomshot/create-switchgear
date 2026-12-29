package com.switchgear.drive;

import com.george_vi.electroenergetics.CEESoundEvents;
import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class ElectricClutchBlockEntity extends SplitShaftBlockEntity implements CoilDevice.Owner {
    private boolean wanted;
    private double volts;
    private double shownVolts;

    public ElectricClutchBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        wanted = state.getValue(ElectricClutchBlock.POWERED);
    }

    @Override
    public float getRotationSpeedModifier(Direction face) {
        return hasSource() && face != getSourceFacing() && !getBlockState().getValue(ElectricClutchBlock.POWERED) ? 0 : 1;
    }

    @Override
    public void follow(boolean powered, double volts) {
        wanted = powered;
        this.volts = volts;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide())
            return;
        if (wanted != getBlockState().getValue(ElectricClutchBlock.POWERED)) {
            // The other side has to find its new speed.
            detachKinetics();
            level.setBlock(worldPosition, getBlockState().setValue(ElectricClutchBlock.POWERED, wanted), Block.UPDATE_CLIENTS);
            updateSpeed = true;
            CEESoundEvents.playOnServer(level, worldPosition, (wanted ? CEESoundEvents.CONTACT_CLOSE : CEESoundEvents.CONTACT_OPEN).get(), 0.7f, 0.6f);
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
        boolean closed = getBlockState().getValue(ElectricClutchBlock.POWERED);
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        Tooltips.state(tooltip, closed ? "clutch_closed" : "clutch_open", closed);
        Tooltips.value(tooltip, "voltage", Math.round(shownVolts) + "V");
        if (com.switchgear.device.ControlVoltage.isTooHigh(shownVolts))
            Tooltips.line(tooltip, "supply", com.switchgear.device.ControlVoltage.warning());
        return true;
    }
}