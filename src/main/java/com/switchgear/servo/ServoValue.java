package com.switchgear.servo;

import com.google.common.collect.ImmutableList;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;

/** Angle or speed, one without and one with a signal. Both are on the same block, so each has its own type, number and key. */
public class ServoValue extends ScrollValueBehaviour {
    private static final BehaviourType<?>[] TYPES = {new BehaviourType<ServoValue>(), new BehaviourType<ServoValue>()};

    private final int index;
    private final ServoKind kind;

    public ServoValue(SmartBlockEntity be, ValueBoxTransform slot, ServoKind kind, int index) {
        super(Component.translatable("switchgear.servo." + kind.unit + "_" + index), be, slot);
        this.index = index;
        this.kind = kind;
        between(-kind.steps * kind.step, kind.steps * kind.step);
        value = kind.defaults[index];
        withFormatter(kind::format);
    }

    @Override
    public BehaviourType<?> getType() {
        // The constructor of the parent already asks for it.
        return TYPES[index];
    }

    @Override
    public int netId() {
        return 10 + index;
    }

    @Override
    public ValueSettingsBoard createBoard(Player player, BlockHitResult hitResult) {
        return new ValueSettingsBoard(label, kind.steps, kind == ServoKind.POSITION ? 45 : 16,
                ImmutableList.of(Component.literal("\u21bb"), Component.literal("\u21ba")),
                new ValueSettingsFormatter(settings -> Component.literal(kind.format(toValue(settings)))));
    }

    private int toValue(ValueSettings settings) {
        return Mth.clamp(settings.value(), 0, kind.steps) * kind.step * (settings.row() == 0 ? 1 : -1);
    }

    @Override
    public void setValueSettings(Player player, ValueSettings settings, boolean ctrlHeld) {
        if (!settings.equals(getValueSettings()))
            playFeedbackSound(this);
        setValue(toValue(settings));
    }

    @Override
    public ValueSettings getValueSettings() {
        return new ValueSettings(value < 0 ? 1 : 0, Math.abs(value) / kind.step);
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        tag.putInt("Servo" + index, value);
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (tag.contains("Servo" + index))
            value = tag.getInt("Servo" + index);
    }

    @Override
    public String getClipboardKey() {
        return "Servo" + index;
    }
}