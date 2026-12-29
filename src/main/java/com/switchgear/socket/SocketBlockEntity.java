package com.switchgear.socket;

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

/** Shows the readings of the socket. */
public class SocketBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private final double[] shown = new double[4];
    private int cooldown;

    public SocketBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
            different |= Math.abs(shown[i] - readings[i]) > Math.max(0.1, shown[i] * 0.02);
        if (!different)
            return;
        cooldown = 5;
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
        if (!(getBlockState().getBlock() instanceof SocketBlock block))
            return false;
        boolean plugged = getBlockState().getValue(SocketBlock.PLUGGED);
        CEELang.builder().add(block.getName()).forGoggles(tooltip);
        line(tooltip, "state", Component.translatable("switchgear.state." + (plugged ? "plugged" : "empty"))
                .withStyle(plugged ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        if (block instanceof GfciBlock) {
            boolean tripped = getBlockState().getValue(GfciBlock.TRIPPED);
            line(tooltip, "relay", Component.translatable("switchgear.goggles.rcd." + (tripped ? "tripped" : "on")).withStyle(tripped ? ChatFormatting.RED : ChatFormatting.GREEN));
        }
        for (int i = 0; i < 3; i++)
            if (block.kind.hasCore(i))
                line(tooltip, "voltage_" + (i + 1), Component.literal(Math.round(shown[i]) + "V").withStyle(ChatFormatting.AQUA));
        line(tooltip, "current", Component.literal(String.format("%.1f / %dA", shown[3], block.kind.amps))
                .withStyle(shown[3] > block.kind.amps ? ChatFormatting.RED : ChatFormatting.AQUA));
        if (plugged)
            CEELang.builder().add(Component.translatable("switchgear.goggles.socket_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        return true;
    }

    private static void line(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }
}