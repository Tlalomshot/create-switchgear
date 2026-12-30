package com.switchgear.field;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class FieldBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private final double[] shown = new double[6];
    private int setting = 2;
    private int signal;
    private boolean starting;
    private int cooldown;
    /** Client only, of the siren */
    private Object sound;

    public FieldBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    private String floor = "";
    private int arrow;

    public String floor() {
        return floor;
    }

    public int arrow() {
        return arrow;
    }

    int setting() {
        return setting;
    }

    /** Called by the device in every tick. */
    void follow(FieldDevice device) {
        signal = device.signal;
        boolean different = device.setting != setting || device.starting != starting;
        if (cooldown > 0)
            cooldown--;
        for (int i = 0; i < shown.length; i++)
            different |= cooldown == 0 && Math.abs(shown[i] - device.readings[i]) > Math.max(0.5, shown[i] * 0.02);
        different |= !device.shownFloor.equals(floor) || device.shownArrow != arrow;
        if (!different)
            return;
        cooldown = 10;
        floor = device.shownFloor;
        arrow = device.shownArrow;
        setting = device.setting;
        starting = device.starting;
        System.arraycopy(device.readings, 0, shown, 0, shown.length);
        sendData();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getBlockState().getBlock() instanceof FieldBlock block))
            return;
        if (level.isClientSide()) {
            if (block.kind == FieldKind.SIREN && getBlockState().getValue(FieldBlock.SIGNAL) > 0)
                sound = com.switchgear.client.SirenSound.keepAlive(level, worldPosition, sound);
            return;
        }
        if (getBlockState().getValue(FieldBlock.SIGNAL) != signal)
            level.setBlock(worldPosition, getBlockState().setValue(FieldBlock.SIGNAL, signal), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        for (int i = 0; i < shown.length; i++)
            tag.putDouble("Shown" + i, shown[i]);
        tag.putInt("Setting", setting);
        tag.putBoolean("Starting", starting);
        tag.putInt("Signal", signal);
        tag.putString("Floor", floor);
        tag.putInt("Arrow", arrow);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        for (int i = 0; i < shown.length; i++)
            shown[i] = tag.getDouble("Shown" + i);
        setting = tag.contains("Setting") ? tag.getInt("Setting") : 2;
        starting = tag.getBoolean("Starting");
        signal = tag.getInt("Signal");
        floor = tag.getString("Floor");
        arrow = tag.getInt("Arrow");
        FieldDevice device = clientPacket ? null : com.switchgear.compat.Placed.device(this, FieldDevice.class);
        if (device != null)
            device.setting = device.kind.settings() == null ? setting : Math.clamp(setting, 0, device.kind.settings().length - 1);
    }

    /** For a schematic */
    @Override
    public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeSafe(tag, registries);
        tag.putInt("Setting", setting);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        if (!(getBlockState().getBlock() instanceof FieldBlock block))
            return false;
        int signal = getBlockState().getValue(FieldBlock.SIGNAL);
        CEELang.builder().add(block.getName()).forGoggles(tooltip);
        if ((block.kind == FieldKind.SIREN || block.kind == FieldKind.SIGNAL_TOWER || block.kind == FieldKind.ELEVATOR_STATION)
                && com.switchgear.device.ControlVoltage.isTooHigh(Math.max(shown[0], block.kind == FieldKind.SIGNAL_TOWER ? Math.max(shown[1], shown[2]) : 0)))
            line(tooltip, "supply", com.switchgear.device.ControlVoltage.warning());
        switch (block.kind) {
            case FLOAT_SWITCH, LIGHT_SENSOR -> {
                boolean liquid = block.kind == FieldKind.FLOAT_SWITCH;
                value(tooltip, liquid ? "fill_level" : "light_level", Math.round(shown[0]) + (liquid ? "%" : ""));
                value(tooltip, "threshold", block.kind.settings()[Math.min(setting, block.kind.settings().length - 1)] + (liquid ? "%" : ""));
                contacts(tooltip, signal == 1);
                CEELang.builder().add(Component.translatable("switchgear.goggles.field_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
            }
            case LIMIT_SWITCH, INDUCTIVE_SENSOR -> contacts(tooltip, signal == 1);
            case PHOTO_SENSOR, TEMPERATURE_SENSOR -> {
                int chosen = block.kind.settings()[Math.min(setting, block.kind.settings().length - 1)];
                if (block.kind == FieldKind.PHOTO_SENSOR) {
                    line(tooltip, "range", Component.translatable("switchgear.goggles.blocks", chosen).withStyle(ChatFormatting.AQUA));
                } else {
                    value(tooltip, "temperature", Math.round(shown[0]) + " \u00b0C");
                    value(tooltip, "threshold", chosen + " \u00b0C");
                }
                contacts(tooltip, signal == 1);
                CEELang.builder().add(Component.translatable("switchgear.goggles.field_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
            }
            case ELEVATOR_STATION -> {
                String state = !com.switchgear.device.ControlVoltage.isOn(shown[0]) ? "no_power" : shown[1] < 0.5 ? "no_floor" : shown[1] < 1.5 ? "no_controller" : "ready";
                line(tooltip, "state", Component.translatable("switchgear." + (state.equals("no_floor") || state.equals("no_controller") ? "elevator." : "state.") + state)
                        .withStyle(state.equals("ready") ? ChatFormatting.GREEN : ChatFormatting.GOLD));
                if (state.equals("ready"))
                    value(tooltip, "elevator_floor", com.switchgear.elevator.ElevatorControllerDevice.display(floor, arrow));
            }
            case GROUND_BAG -> {
                value(tooltip, "ground_resistance", Math.round(FieldDevice.BAG) + " \u03a9");
                value(tooltip, "current", Math.round(shown[0]) + " mA");
                CEELang.builder().add(Component.translatable("switchgear.goggles.ground_bag_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
            }
            case SIREN -> value(tooltip, "voltage", Math.round(shown[0]) + "V");
            case SIGNAL_TOWER -> {
                String[] names = {"red", "yellow", "green"};
                for (int i = 0; i < 3; i++)
                    value(tooltip, "tower_" + names[i], Math.round(shown[i]) + "V");
            }
            case TRANSFER_SWITCH -> {
                line(tooltip, "supply", Component.translatable("switchgear.state." + (signal == FieldDevice.MAINS ? "mains" : signal == FieldDevice.GENERATOR ? "generator" : "no_supply"))
                        .withStyle(signal == FieldDevice.MAINS ? ChatFormatting.GREEN : signal == FieldDevice.GENERATOR ? ChatFormatting.YELLOW : ChatFormatting.RED));
                value(tooltip, "mains", String.format("%.0f / %.0f / %.0fV", shown[0], shown[1], shown[2]));
                value(tooltip, "generator", String.format("%.0f / %.0f / %.0fV", shown[3], shown[4], shown[5]));
                line(tooltip, "start_contact", closed(starting));
            }
        }
        return true;
    }

    private static Component closed(boolean closed) {
        return Component.translatable("switchgear.goggles.state." + (closed ? "closed" : "open")).withStyle(closed ? ChatFormatting.GREEN : ChatFormatting.GOLD);
    }

    private static void contacts(List<Component> tooltip, boolean active) {
        line(tooltip, "contact_no", closed(active));
        line(tooltip, "contact_nc", closed(!active));
    }

    private static void value(List<Component> tooltip, String key, String value) {
        line(tooltip, key, Component.literal(value).withStyle(ChatFormatting.AQUA));
    }

    private static void line(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }
}