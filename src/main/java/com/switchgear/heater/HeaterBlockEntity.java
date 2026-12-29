package com.switchgear.heater;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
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

public class HeaterBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    /** Copies for the goggles. */
    private double heat;
    private double watts;
    private double volts;
    private boolean phaseMissing;
    private int cooldown;

    public HeaterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    /** Called by the device in every tick. */
    void follow(HeaterDevice device) {
        double highest = Math.max(device.volts[0], Math.max(device.volts[1], device.volts[2]));
        // The device is in the hands of the simulation, the block changes in its own tick.
        wanted = device.kind.level(device.heat, getBlockState().getValue(HeaterBlock.HEAT_LEVEL));
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (phaseMissing == device.phaseMissing() && Math.abs(heat - device.heat) < 0.01 && Math.abs(watts - device.watts) < 50 && Math.abs(volts - highest) < 2)
            return;
        cooldown = 10;
        heat = device.heat;
        watts = device.watts;
        volts = highest;
        phaseMissing = device.phaseMissing();
        sendData();
    }

    private HeatLevel wanted;

    @Override
    public void tick() {
        super.tick();
        if (!level.isClientSide() && wanted != null && getBlockState().getBlock() instanceof HeaterBlock && getBlockState().getValue(HeaterBlock.HEAT_LEVEL) != wanted)
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(HeaterBlock.HEAT_LEVEL, wanted));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("Heat", heat);
        tag.putDouble("Watts", watts);
        tag.putDouble("Volts", volts);
        tag.putBoolean("PhaseMissing", phaseMissing);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        heat = tag.getDouble("Heat");
        watts = tag.getDouble("Watts");
        volts = tag.getDouble("Volts");
        phaseMissing = tag.getBoolean("PhaseMissing");
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        if (!(getBlockState().getBlock() instanceof HeaterBlock block))
            return false;
        HeatLevel now = getBlockState().getValue(HeaterBlock.HEAT_LEVEL);
        CEELang.builder().add(block.getName()).forGoggles(tooltip);
        line(tooltip, "state", Component.translatable("switchgear.heater." + switch (now) {
            case NONE -> "cold";
            case SMOULDERING -> "warm";
            case FADING, KINDLED -> "heated";
            case SEETHING -> "superheated";
        }).withStyle(switch (now) {
            case NONE -> ChatFormatting.GRAY;
            case SMOULDERING -> ChatFormatting.YELLOW;
            case FADING, KINDLED -> ChatFormatting.GOLD;
            case SEETHING -> ChatFormatting.AQUA;
        }));
        line(tooltip, "temperature", Component.literal(Math.round(25 + heat * block.kind.degrees) + " \u00b0C").withStyle(ChatFormatting.AQUA));
        line(tooltip, "power", Component.literal(String.format("%.1f kW, %d V", watts / 1000, Math.round(volts))).withStyle(ChatFormatting.AQUA));
        if (phaseMissing)
            CEELang.builder().add(Component.translatable("switchgear.goggles.heater_phase_hint")).style(ChatFormatting.RED).forGoggles(tooltip);
        else if (volts < 5)
            CEELang.builder().add(Component.translatable("switchgear.goggles.heater_hint_" + (block.kind.threePhase() ? "3p" : "1p"))).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        return com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private static void line(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }
}
