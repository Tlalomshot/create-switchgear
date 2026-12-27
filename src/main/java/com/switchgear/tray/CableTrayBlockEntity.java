package com.switchgear.tray;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class CableTrayBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    /** Three voltages, cables at this piece, pieces of the run. */
    private final double[] shown = new double[5];
    private int cooldown;

    public CableTrayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    /** Called by the device in every tick. */
    void follow(double[] readings) {
        if (cooldown-- > 0)
            return;
        boolean different = false;
        for (int i = 0; i < shown.length; i++)
            different |= Math.abs(shown[i] - readings[i]) > (i < 3 ? Math.max(1, shown[i] * 0.03) : 0);
        if (!different)
            return;
        cooldown = 10;
        System.arraycopy(readings, 0, shown, 0, shown.length);
        sendData();
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        for (int i = 0; i < shown.length; i++)
            tag.putDouble("Shown" + i, shown[i]);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        for (int i = 0; i < shown.length; i++)
            shown[i] = tag.getDouble("Shown" + i);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        CEELang.builder().add(getBlockState().getBlock().getName()).forGoggles(tooltip);
        for (int i = 0; i < 3; i++)
            line(tooltip, "voltage_" + (i + 1), Math.round(shown[i]) + "V");
        line(tooltip, "tray_length", Long.toString(Math.round(shown[4])));
        line(tooltip, "cables", Long.toString(Math.round(shown[3])));
        CEELang.builder().add(Component.translatable("switchgear.goggles.tray_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        return true;
    }

    private static void line(List<Component> tooltip, String key, String value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(Component.literal(value).withStyle(ChatFormatting.AQUA))).forGoggles(tooltip, 1);
    }
}