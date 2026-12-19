package com.agsl.elesora;

import com.agsl.elesora.materialize.liquid.LiquidLayers;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue GAS_NODE_BUDGET = BUILDER
            .comment("Maximum gas nodes per dimension (higher keeps distant clouds alive)")
            .defineInRange("gasNodeBudget", 4096, 32, 8192);

    public static final ModConfigSpec.DoubleValue GAS_MASS_DECAY = BUILDER
            .comment("Gas mass decay per tick. Default 0: gas mass persists")
            .defineInRange("gasMassDecay", 0.0, 0.0, 0.2);

    public static final ModConfigSpec.DoubleValue GAS_RENDER_ALPHA = BUILDER
            .comment("Base alpha for gas particles (0.1 - 1.0); actual alpha scales with concentration")
            .defineInRange("gasRenderAlpha", 0.7, 0.1, 1.0);

    public static final ModConfigSpec.DoubleValue HEAT_FIRE_FALLOFF = BUILDER
            .comment("Exponential falloff length (blocks) for campfire/furnace heat")
            .defineInRange("heatFireFalloff", 2.5, 0.5, 16.0);

    public static final ModConfigSpec.DoubleValue HEAT_LAVA_FALLOFF = BUILDER
            .comment("Exponential falloff length (blocks) for lava heat")
            .defineInRange("heatLavaFalloff", 6.0, 0.5, 32.0);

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

    public static final ModConfigSpec.IntValue LIQUID_LAYER_BUDGET = BUILDER
            .comment("Maximum liquid layers sent per cell; the largest layers by moles survive")
            .defineInRange("liquidLayerBudget", 8, 1, 32);

    public static final ModConfigSpec.IntValue LIQUID_SPECIES_BUDGET = BUILDER
            .comment("Maximum distinct species considered when grouping a liquid cell into layers")
            .defineInRange("liquidSpeciesBudget",
                    LiquidLayers.DEFAULT_SPECIES_BUDGET, 2, 128);

    public static final ModConfigSpec.BooleanValue TOOLTIP_ENABLED = BUILDER
            .comment("Show the chemical formula on item tooltips (hold shift for details)")
            .define("tooltipEnabled", true);

    public static final ModConfigSpec.IntValue FORMULA_ELEMENT_CAP = BUILDER
            .comment("Maximum distinct elements kept in a formula (1-16)",
                    "0 or missing means 3. This is a display/gameplay knob, not chemistry:",
                    "trimming drops the least abundant elements so complex assemblies read shorter.")
            .defineInRange("formulaElementCap", 3, 0, 16);

    public static final ModConfigSpec.IntValue FIREWORK_RAY_LAYER_BUDGET = BUILDER
            .comment("Maximum rays times layers for a procedural firework shape")
            .defineInRange("fireworkRayLayerBudget", 64, 1, 4096);

    public static final ModConfigSpec.IntValue FIREWORK_MAX_LAYERS = BUILDER
            .comment("Maximum layers of a procedural firework shape")
            .defineInRange("fireworkMaxLayers", 3, 1, 8);

    public static final ModConfigSpec.IntValue FIREWORK_MAX_COLORS = BUILDER
            .comment("Maximum distinct tint colors of a firework")
            .defineInRange("fireworkMaxColors", 8, 1, 16);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
