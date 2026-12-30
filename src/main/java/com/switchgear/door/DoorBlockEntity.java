package com.switchgear.door;

import com.george_vi.electroenergetics.foundation.CEELang;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.switchgear.compat.Placed;
import net.minecraft.world.item.ItemStack;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class DoorBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    /** On the server this is the state of the device, as soon as that has found the block entity. */
    public DoorState state = new DoorState();

    /** Client only: 0 = closed, 1 = open. */
    public float swing = -1;
    public float prevSwing;
    /** Client only: the door whose swing all doors of a cabinet show, because the clicked one hears of it a moment before the others. */
    private DoorBlockEntity leader;
    /** Server only: a held mouse button must not open and close it all the time. */
    long toggledAt = Long.MIN_VALUE / 2;
    /** Client only: angle of the fan. */
    public float blades;
    public float prevBlades;

    public DoorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    /** Called by the device in every tick. */
    void follow(DoorState device, boolean changed) {
        if (state != device) {
            state = device;
            changed = true;
        }
        if (changed)
            sendData();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level.isClientSide()) {
            boolean lit = state.lampOn && getBlockState().getValue(DoorBlock.OPEN);
            if (lit != getBlockState().getValue(DoorBlock.LIT))
                level.setBlock(worldPosition, getBlockState().setValue(DoorBlock.LIT, lit), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            return;
        }
        float target = getBlockState().getValue(DoorBlock.OPEN) ? 1 : 0;
        if (swing < 0)
            swing = target;
        leader = level.getBlockEntity(DoorBlock.leader(level, worldPosition, getBlockState())) instanceof DoorBlockEntity found ? found : this;
        prevSwing = swing;
        swing = Mth.approach(swing, target, 0.12f);
        if (blades > 36_000)
            blades = 0;
        prevBlades = blades;
        blades += state.fanSpeed * 47;
    }

    /** @return 0 = closed, 1 = open, with a soft start and stop */
    public float swing(float partialTicks) {
        DoorBlockEntity door = leader == null || leader.isRemoved() || leader.swing < 0 ? this : leader;
        float swing = door.swing < 0 ? (getBlockState().getValue(DoorBlock.OPEN) ? 1 : 0) : Mth.lerp(partialTicks, door.prevSwing, door.swing);
        return swing * swing * (3 - 2 * swing);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.put("Door", state.write());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        // From a schematic it comes after the device was made, which would replace it with its own empty state.
        DoorDevice device = clientPacket ? null : Placed.device(this, DoorDevice.class);
        if (device != null)
            state = device.state;
        state.read(tag.getCompound("Door"));
        if (device != null)
            sendData();
    }

    /** For a schematic */
    @Override
    public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeSafe(tag, registries);
        tag.put("Door", state.asNew().write());
    }

    @Override
    public ItemRequirement getRequiredItems(BlockState block) {
        List<ItemStack> items = state.asNew().fixtures();
        return items.isEmpty() ? super.getRequiredItems(block) : super.getRequiredItems(block).union(new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, items));
    }

    /** Wide doors swing far out of their block. */
    @Override
    protected AABB createRenderBoundingBox() {
        return new AABB(worldPosition).inflate(5);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        int start = tooltip.size();
        return describeAll(tooltip) && com.switchgear.GoggleText.shorten(tooltip, start, isPlayerSneaking);
    }

    private boolean describeAll(List<Component> tooltip) {
        if (state.empty() && !state.hasLamp && state.lock == 0)
            return false;
        CEELang.builder().add(state.label != null ? Component.literal(state.label) : getBlockState().getBlock().getName()).forGoggles(tooltip);
        if (state.lock != 0)
            line(tooltip, "lock", Component.translatable("switchgear.state.locked").withStyle(ChatFormatting.RED));
        if (state.hasMeter)
            describeMeter(tooltip);
        if (state.hasHmi) {
            boolean on = state.hmi.getBoolean("On");
            line(tooltip, "hmi", Component.translatable("switchgear.state." + (on ? "ready" : "no_power")).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GOLD));
            CEELang.builder().add(Component.translatable("switchgear.goggles.hmi_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        }
        if (state.upper != null)
            describeButton(tooltip, state.upper, state.upperPressed, state.upperPosition);
        if (state.lower != null)
            describeButton(tooltip, state.lower, state.lowerPressed, state.lowerPosition);
        if (state.hasLamp)
            line(tooltip, "cabinet_lamp", Component.translatable("switchgear.state." + (state.lampOn ? "ready" : "no_power"))
                    .withStyle(state.lampOn ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        if (state.fan != null)
            describeFan(tooltip);
        if (state.hasSwitch)
            line(tooltip, "door_switch", Component.translatable("switchgear.state." + (state.switchOn ? "switch_on" : "switch_off"))
                    .withStyle(state.switchOn ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        if (state.hasLed) {
            line(tooltip, "door_led", state.ledBurnt ? Component.translatable("switchgear.state.burnt_led").withStyle(ChatFormatting.RED)
                    : Component.literal(state.ledVolts() + "V").withStyle(ChatFormatting.AQUA));
            line(tooltip, "input", Component.literal(String.format("%.1fV", state.ledInput))
                    .withStyle(state.ledInput > state.ledVolts() * 1.5 ? ChatFormatting.RED
                            : state.ledInput > 1 && state.ledInput < state.ledVolts() * DoorState.LED_MINIMUM ? ChatFormatting.GOLD : ChatFormatting.AQUA));
            CEELang.builder().add(Component.translatable("switchgear.goggles.door_led_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
        }
        return true;
    }

    private static void describeButton(List<Component> tooltip, DoorButton button, boolean pressed, int position) {
        if (button.turns()) {
            CEELang.builder().add(Component.translatable("item.switchgear." + button.id).withStyle(ChatFormatting.GRAY).append(": ")
                    .append(Component.literal(button.describe(position)).withStyle(ChatFormatting.AQUA))).forGoggles(tooltip, 1);
            CEELang.builder().add(Component.translatable("switchgear.goggles." + (button == DoorButton.SELECTOR ? "selector_hint" : "potentiometer_hint")))
                    .style(ChatFormatting.DARK_GRAY).forGoggles(tooltip, 1);
            return;
        }
        boolean closed = button.closed(pressed, position);
        CEELang.builder().add(Component.translatable("item.switchgear." + button.id).withStyle(ChatFormatting.GRAY).append(": ")
                .append(Component.translatable("switchgear.goggles.state." + (closed ? "closed" : "open"))
                        .withStyle(closed ? ChatFormatting.GREEN : ChatFormatting.GOLD))).forGoggles(tooltip, 1);
    }

    private void describeMeter(List<Component> tooltip) {
        double[] m = state.meter;
        for (int i = 0; i < 3; i++)
            line(tooltip, "phase_" + (i + 1), Component.literal(String.format("%.0fV  %.1fA", m[i], m[3 + i])).withStyle(ChatFormatting.AQUA));
        line(tooltip, "power", Component.literal(String.format("%.2f kW", m[6] / 1000)).withStyle(ChatFormatting.AQUA));
        line(tooltip, "reactive_power", Component.literal(String.format("%.2f kVAr", m[7] / 1000)).withStyle(ChatFormatting.AQUA));
        line(tooltip, "power_factor", Component.literal(String.format("%.2f", com.switchgear.device.ThreePhaseMeter.powerFactor(m[6], m[7]))).withStyle(ChatFormatting.AQUA));
        line(tooltip, "energy", Component.literal(String.format("%.3f kWh", m[9])).withStyle(ChatFormatting.AQUA));
        line(tooltip, "thd", Component.literal(String.format("%.1f %%", m[10])).withStyle(m[10] > 8 ? ChatFormatting.RED : m[10] > 3 ? ChatFormatting.YELLOW : ChatFormatting.AQUA));
        CEELang.builder().add(Component.translatable("switchgear.goggles.meter_hint")).style(ChatFormatting.DARK_GRAY).forGoggles(tooltip);
    }

    private void describeFan(List<Component> tooltip) {
        FanKind fan = state.fan;
        boolean wrong = fan.dc && !state.fanBurnt && state.fanSpeed == 0 && state.fanInput > fan.volts * 0.5;
        String key = state.fanBurnt ? "burnt_fan" : wrong ? "wrong_polarity" : state.fanSpeed > 0 ? "running" : "no_power";
        line(tooltip, "fan", Component.translatable("switchgear.state." + key).withStyle(state.fanBurnt || wrong ? ChatFormatting.RED
                : state.fanSpeed > 0 ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        line(tooltip, "voltage", Component.literal(String.format("%.1f / %dV %s, %dW", state.fanInput, fan.volts, fan.dc ? "DC" : "AC", fan.watts))
                .withStyle(ChatFormatting.AQUA));
        line(tooltip, "cooling", Component.literal(Math.round(fan.cooling() * state.fanSpeed) + " / " + Math.round(fan.cooling()) + " W/\u00b0C")
                .withStyle(ChatFormatting.AQUA));
        line(tooltip, "cabinet", Component.literal(Math.round(state.temperature) + " \u00b0C")
                .withStyle(state.temperature > 70 ? ChatFormatting.RED : state.temperature > 50 ? ChatFormatting.YELLOW : ChatFormatting.AQUA));
    }

    private static void line(List<Component> tooltip, String key, Component value) {
        CEELang.builder().add(Component.translatable("switchgear.goggles." + key).withStyle(ChatFormatting.GRAY)
                .append(" ").append(value)).forGoggles(tooltip, 1);
    }
}