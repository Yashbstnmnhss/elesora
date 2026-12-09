package com.agsl.elesora;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue PARTICLE_BUDGET = BUILDER
            .comment("Maximum field agents per active region (flock approximation budget)")
            .defineInRange("particleBudget", 48, 8, 256);

    public static final ModConfigSpec.DoubleValue PARTICLE_DECAY = BUILDER
            .comment("Gas field decay per tick (0.001 - 0.2)")
            .defineInRange("particleDecay", 0.012, 0.001, 0.2);

    public static final ModConfigSpec.DoubleValue HEAT_FIRE_FALLOFF = BUILDER
            .comment("Exponential falloff length (blocks) for campfire/furnace heat")
            .defineInRange("heatFireFalloff", 2.5, 0.5, 16.0);

    public static final ModConfigSpec.DoubleValue HEAT_LAVA_FALLOFF = BUILDER
            .comment("Exponential falloff length (blocks) for lava heat")
            .defineInRange("heatLavaFalloff", 6.0, 0.5, 32.0);

    public static final ModConfigSpec.DoubleValue SEALED_PRESSURE_CONSTANT = BUILDER
            .comment("R used by P = n*R*T/V inside sealed systems")
            .defineInRange("sealedPressureConstant", 0.012, 0.0001, 1.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
