package com.switchgear.source;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.CEELang;
import com.george_vi.electroenergetics.foundation.scroll_value.VoltageScrollValueBehaviour;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The value boxes and the readings of the source. */
public class ThreePhaseSourceBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public VoltageScrollValueBehaviour voltage;
    public FrequencyBehaviour frequency;
    private final double[] currents = new double[3];
    private boolean reversed;
    private int cooldown;

    public ThreePhaseSourceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        voltage = new VoltageScrollValueBehaviour(Component.translatable("switchgear.source.voltage"), this, new Box(11.5));
        voltage.value = (int) (ThreePhaseSourceDevice.DEFAULT_VOLTAGE * 1000);
        voltage.withCallback(i -> apply());
        frequency = new FrequencyBehaviour(Component.translatable("switchgear.source.frequency"), this, new Box(4.5));
        frequency.withCallback(i -> apply());
        behaviours.add(voltage);
        behaviours.add(frequency);
    }

    private ThreePhaseSourceDevice device() {
        return level instanceof ServerLevel server ? DevicesSavedData.load(server).getDevice(getBlockPos(), ThreePhaseSourceDevice.class) : null;
    }

    private void apply() {
        ThreePhaseSourceDevice device = device();
        if (device == null)
            return;
        device.voltage = voltage.getVoltage();
        device.hertz = frequency.getValue();
    }

    /** Called by the device in every tick. */
    void follow(double[] readings, boolean reversed) {
        if (cooldown > 0)
            cooldown--;
        boolean different = false;
        for (int i = 0; i < 3; i++)
            different |= Math.abs(currents[i] - readings[i]) > Math.max(0.1, currents[i] * 0.02);
        if (reversed == this.reversed && (!different || cooldown > 0))
            return;
        cooldown = 5;
        this.reversed = reversed;
        System.arraycopy(readings, 0, currents, 0, 3);
        sendData();
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putBoolean("Reversed", reversed);
        for (int i = 0; i < 3; i++)
            tag.putDouble("Current" + i, currents[i]);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        reversed = tag.getBoolean("Reversed");
        for (int i = 0; i < 3; i++)
            currents[i] = tag.getDouble("Current" + i);
        ThreePhaseSourceDevice device = clientPacket ? null : com.switchgear.compat.Placed.device(this, ThreePhaseSourceDevice.class);
        if (device != null) {
            device.reversed = reversed;
            device.voltage = voltage.getVoltage();
            device.hertz = frequency.getValue();
        }
    }

    /** For a schematic */
    @Override
    public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeSafe(tag, registries);
        tag.putBoolean("Reversed", reversed);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        line(tooltip, "source_phases", Math.round(voltage.getVoltage()) + "V");
        line(tooltip, "source_neutral", Math.round(voltage.getVoltage() / Math.sqrt(3)) + "V");
        line(tooltip, "source_frequency", frequency.getValue() + " Hz (" + Math.min(256, Math.round(frequency.getValue() / 0.15625)) + " RPM)");
        line(tooltip, "source_sequence", reversed ? "L1-L3-L2" : "L1-L2-L3");
        for (int i = 0; i < 3; i++)
            line(tooltip, "phase_" + (i + 1), String.format("%.1fA", currents[i]));
        CEELang.builder().add(Component.translatable("switchgear.goggles.source_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        return true;
    }

    private static void line(List<Component> tooltip, String key, String value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(Component.literal(value).withStyle(ChatFormatting.AQUA))).forGoggles(tooltip, 1);
    }

    /** On all four sides, one above the other. */
    private static class Box extends ValueBoxTransform.Sided {
        private final double height;

        Box(double height) {
            this.height = height;
        }

        @Override
        protected Vec3 getSouthLocation() {
            return VecHelper.voxelSpace(8, height, 16);
        }

        @Override
        protected boolean isSideActive(BlockState state, Direction direction) {
            return direction.getAxis().isHorizontal();
        }
    }
}