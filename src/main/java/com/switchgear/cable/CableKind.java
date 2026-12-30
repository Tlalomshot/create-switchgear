package com.switchgear.cable;

import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.stream.Collectors;

/** How many cores a cable has, and which ones, as an index into {@link CableDraft#NAMES}. */
public enum CableKind implements StringRepresentable {
    TWO("two_core", 1.8f, 0, CableDraft.NEUTRAL),
    THREE("three_core", 2.2f, 0, CableDraft.NEUTRAL, CableDraft.EARTH),
    /** For motors. The last core may also be the neutral. */
    FOUR("four_core", 2.6f, 0, 1, 2, CableDraft.EARTH),
    FIVE("five_core", 3, 0, 1, 2, CableDraft.NEUTRAL, CableDraft.EARTH);

    public static final com.mojang.serialization.Codec<CableKind> CODEC = StringRepresentable.fromEnum(CableKind::values);

    public final String id;
    /** [blocks] */
    public final float thickness;
    public final List<Integer> cores;

    CableKind(String id, float pixels, Integer... cores) {
        this.id = id;
        this.thickness = pixels / 16;
        this.cores = List.of(cores);
    }

    /** Whether a terminal that is called like this gets this core. */
    boolean fits(int core) {
        return this == FOUR || cores.contains(core);
    }

    public String names() {
        return cores.stream().map(core -> CableDraft.NAMES[core]).collect(Collectors.joining(", "));
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}