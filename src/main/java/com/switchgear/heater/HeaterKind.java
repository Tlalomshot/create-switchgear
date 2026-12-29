package com.switchgear.heater;

import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.Direction;

/** Induction heaters: iron in coils. What they get to depends on their share of the rated power. */
public enum HeaterKind {
    /** As hot as a blaze burner with normal fuel. */
    SINGLE("induction_heater", 3_000, 800, 120, "l", "n"),
    /** Superheated with three phases, and just heated with one missing. */
    THREE("induction_heater_3p", 12_000, 1_400, 160, "u", "v", "w");

    /** A cooler one keeps its level until it is that much below. */
    private static final double HYSTERESIS = 0.04;

    public final String id;
    /** [W] at 230 V for every phase */
    public final int watts;
    /** [K] above the air at the rated power */
    public final int degrees;
    /** [ticks] */
    public final int timeConstant;
    final String[] nodeNames;
    final NodeConfigurator nodes;

    HeaterKind(String id, int watts, int degrees, int timeConstant, String... nodeNames) {
        this.id = id;
        this.watts = watts;
        this.degrees = degrees;
        this.timeConstant = timeConstant;
        this.nodeNames = nodeNames;
        // From left to right for somebody who looks at them.
        this.nodes = (nodeNames.length == 2 ? new NodeConfigurator.Builder().add(11, 4, 1).add(5, 4, 1)
                : new NodeConfigurator.Builder().add(12.6f, 4, 1).add(8, 4, 1).add(3.4f, 4, 1)).simple(Direction.NORTH);
    }

    public boolean threePhase() {
        return this == THREE;
    }

    /** [Ohm] of a phase */
    double resistance() {
        return 230d * 230 / (watts / (threePhase() ? 3d : 1));
    }

    private HeatLevel level(double heat) {
        if (threePhase())
            return heat >= 0.8 ? HeatLevel.SEETHING : heat >= 0.4 ? HeatLevel.KINDLED : heat >= 0.12 ? HeatLevel.SMOULDERING : HeatLevel.NONE;
        return heat >= 0.6 ? HeatLevel.KINDLED : heat >= 0.12 ? HeatLevel.SMOULDERING : HeatLevel.NONE;
    }

    /** @param heat 1 for the rated power */
    public HeatLevel level(double heat, HeatLevel before) {
        HeatLevel now = level(heat), kept = level(heat + HYSTERESIS);
        return now.compareTo(before) > 0 ? now : kept.compareTo(before) < 0 ? kept : before;
    }
}
