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

    public static final ModConfigSpec.IntValue BINDING_DETAIL = BUILDER
            .comment("Quantization levels for item features (higher = more distinct materials)",
                    "1 disables quantization; 8 is coarse, 16 is the tuned default, 32+ is fine")
            .defineInRange("bindingDetail", 16, 1, 64);

    public static final ModConfigSpec.IntValue BINDING_MATERIAL_TARGET = BUILDER
            .comment("Approximate number of materials to aim for (0 = let the data decide)",
                    "When set, binding detail is adjusted automatically at world start")
            .defineInRange("bindingMaterialTarget", 0, 0, 4096);

    public static final ModConfigSpec.IntValue BINDING_TARGET_TOLERANCE = BUILDER
            .comment("Allowed relative deviation from bindingMaterialTarget (percent)")
            .defineInRange("bindingTargetTolerance", 20, 0, 100);

    public static final ModConfigSpec.IntValue FIELD_CELL_SIZE = BUILDER
            .comment("Smallest region unit for gas/heat fields, in blocks (1 = one block volume)")
            .defineInRange("fieldCellSize", 1, 1, 16);

    public static final ModConfigSpec.IntValue FIELD_DEBUG_RADIUS = BUILDER
            .comment("Default radius for the field debug draw")
            .defineInRange("fieldDebugRadius", 6, 1, 24);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
