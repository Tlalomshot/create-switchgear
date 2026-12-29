package com.switchgear;

import net.neoforged.neoforge.common.ModConfigSpec;

public class PanoConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue STRESS_PER_WATT;

    public static final ModConfigSpec.DoubleValue ELEVATOR_STRESS_PER_BLOCK;
    public static final ModConfigSpec.BooleanValue CABINET_EXPLOSIONS;
    public static final ModConfigSpec.BooleanValue HARMONICS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        STRESS_PER_WATT = builder
                .comment("Stress capacity of the motors for every watt of their power.",
                        "Alternators of Electro Energetics take 1 SU per watt, so anything above 1 makes energy out of nothing.")
                .defineInRange("motorStressPerWatt", 10d, 0.1, 1000);
        ELEVATOR_STRESS_PER_BLOCK = builder
                .comment("Stress impact of the electric elevator pulley, in SU per RPM, for every block of its car.")
                .defineInRange("elevatorStressPerBlock", 12d, 0, 1000);
        CABINET_EXPLOSIONS = builder
                .comment("Whether a cabinet explodes when it stays above 90 degrees for ten seconds.")
                .define("cabinetExplosions", true);
        HARMONICS = builder
                .comment("Whether frequency converters distort the voltage of their line, which bursts capacitors without a reactor and heats transformers.")
                .define("harmonics", true);
        SPEC = builder.build();
    }
}