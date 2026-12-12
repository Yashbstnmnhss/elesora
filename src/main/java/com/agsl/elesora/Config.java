package com.agsl.elesora;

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

    public static final ModConfigSpec.BooleanValue GAS_BOUNDARY_VENT = BUILDER
            .comment("Unsealed gas mixes with the open atmosphere and thins out. Default on:",
                    "an open cloud must rarefy and eventually dissipate instead of freezing in place")
            .define("gasBoundaryVent", true);

    public static final ModConfigSpec.DoubleValue GAS_BOUNDARY_VENT_RATE = BUILDER
            .comment("Fraction of mass lost per tick through a fully exposed gas cell (0.001 - 0.1)")
            .defineInRange("gasBoundaryVentRate", 0.003, 0.0, 0.1);

    public static final ModConfigSpec.DoubleValue GAS_THROTTLE_COOLING = BUILDER
            .comment("Temperature drop per unit pressure difference during throttling (0 = ideal gas)")
            .defineInRange("gasThrottleCooling", 0.5, 0.0, 20.0);

    public static final ModConfigSpec.DoubleValue GAS_DIFFUSION = BUILDER
            .comment("Gradient diffusion per tick (0.01 - 0.4): evens out concentration in all",
                    "six directions. Higher = the cloud blurs outward faster and stalls sooner.")
            .defineInRange("gasDiffusionRate", 0.05, 0.01, 0.4);

    public static final ModConfigSpec.DoubleValue GAS_TURBULENCE = BUILDER
            .comment("Eddy mixing per tick (0 - 0.05): churns gas into neighbours even when",
                    "concentrations already match. This is the main 'lateral creep' knob.")
            .defineInRange("gasTurbulence", 0.004, 0.0, 0.05);

    public static final ModConfigSpec.DoubleValue GAS_ENTRAINMENT = BUILDER
            .comment("Plume entrainment (0 - 4): how strongly vertical motion drags mass sideways.",
                    "Rising plumes flare out; stagnant gas is unaffected.")
            .defineInRange("gasEntrainment", 0.8, 0.0, 4.0);

    public static final ModConfigSpec.DoubleValue GAS_CRITICAL_AMOUNT = BUILDER
            .comment("Concentration at which open-air gas starts dissipating (0.001 - 0.2)",
                    "Cells below this mix away quickly, giving the cloud a visible edge.")
            .defineInRange("gasCriticalAmount", 0.006, 0.001, 0.2);

    public static final ModConfigSpec.DoubleValue GAS_ATMOSPHERE_DENSITY = BUILDER
            .comment("Density of the surrounding atmosphere that gas buoyancy is measured against")
            .defineInRange("gasAtmosphereDensity", 0.5, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue GAS_BUOYANCY = BUILDER
            .comment("Vertical buoyancy strength per tick (density difference against atmosphere)")
            .defineInRange("gasBuoyancyStrength", 0.6, 0.0, 1.5);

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

    public static final ModConfigSpec.BooleanValue TOOLTIP_ENABLED = BUILDER
            .comment("Show the chemical formula on item tooltips (hold shift for details)")
            .define("tooltipEnabled", true);

    public static final ModConfigSpec.IntValue FORMULA_ELEMENT_CAP = BUILDER
            .comment("Maximum distinct elements kept in a formula (1-16)",
                    "0 or missing means 3. This is a display/gameplay knob, not chemistry:",
                    "trimming drops the least abundant elements so complex assemblies read shorter.")
            .defineInRange("formulaElementCap", 3, 0, 16);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
