package com.switchgear.guide;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.switchgear.Switchgear;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** What a guide remembers: the circuit, and the devices that were chosen for its parts so far. */
public record GuideState(int scheme, List<Target> targets) {
    /** @param slot within a panel, -1 for everything else */
    public record Target(BlockPos pos, int slot) {
        static final Codec<Target> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("pos").forGetter(Target::pos), Codec.INT.fieldOf("slot").forGetter(Target::slot)).apply(i, Target::new));
        static final StreamCodec<ByteBuf, Target> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Target::pos, ByteBufCodecs.VAR_INT, Target::slot, Target::new);
    }

    public static final Codec<GuideState> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("scheme").forGetter(GuideState::scheme),
            Target.CODEC.listOf().fieldOf("targets").forGetter(GuideState::targets)).apply(i, GuideState::new));
    public static final StreamCodec<ByteBuf, GuideState> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, GuideState::scheme,
            Target.STREAM_CODEC.apply(ByteBufCodecs.list(16)), GuideState::targets, GuideState::new);

    /** @return null if no circuit was chosen */
    public static GuideState of(ItemStack stack) {
        GuideState state = stack.get(Switchgear.GUIDE_STATE.get());
        return state == null || state.scheme < 0 || state.scheme >= GuideScheme.values().length || state.targets.size() > state.circuit().parts.size() ? null : state;
    }

    public GuideScheme circuit() {
        return GuideScheme.values()[scheme];
    }

    public boolean complete() {
        return targets.size() == circuit().parts.size();
    }

    GuideState with(Target target) {
        List<Target> more = new ArrayList<>(targets);
        more.add(target);
        return new GuideState(scheme, List.copyOf(more));
    }

    GuideState withoutLast() {
        return targets.isEmpty() ? this : new GuideState(scheme, List.copyOf(targets.subList(0, targets.size() - 1)));
    }
}
