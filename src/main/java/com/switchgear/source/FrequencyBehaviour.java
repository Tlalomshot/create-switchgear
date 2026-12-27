package com.switchgear.source;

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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;

/** The second value box of the block, so it needs its own type, number and key. */
public class FrequencyBehaviour extends ScrollValueBehaviour {
    public static final BehaviourType<FrequencyBehaviour> FREQUENCY = new BehaviourType<>();
    /** With eight samples in a tick, nobody could tell the direction of a much faster field. */
    public static final int MAX = 60;

    public FrequencyBehaviour(Component label, SmartBlockEntity be, ValueBoxTransform slot) {
        super(label, be, slot);
        between(1, MAX);
        value = ThreePhaseSourceDevice.DEFAULT_HERTZ;
        withFormatter(hertz -> hertz + " Hz");
    }

    @Override
    public BehaviourType<?> getType() {
        return FREQUENCY;
    }

    @Override
    public int netId() {
        return 1;
    }

    @Override
    public ValueSettingsBoard createBoard(Player player, BlockHitResult hitResult) {
        return new ValueSettingsBoard(label, MAX, 10, ImmutableList.of(Component.literal("Hz")),
                new ValueSettingsFormatter(settings -> Component.literal(Math.max(1, settings.value()) + " Hz")));
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        tag.putInt("Hertz", value);
    }

    @Override
    public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (tag.contains("Hertz"))
            value = tag.getInt("Hertz");
    }

    @Override
    public String getClipboardKey() {
        return "Hertz";
    }
}