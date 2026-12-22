package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record FluidRules(Axes axes, Flow flow, Motion motion, Buoyancy buoyancy, Fall fall,
                         boolean canSwim, boolean canDrown,
                         Map<String, Anchor> anchors, Map<String, String> sounds,
                         List<Effect> effects, Evaporation evaporation,
                         Condensation condensation, Phase phase,
                         List<ReactionAnchor> reactions, Mixing mixing, Immersion immersion,
                         V1 v1) {
    private static final String RESOURCE = "data/elesora/rules/fluid.json";
    private static final Codec<FluidRules> STRICT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Axes.CODEC.fieldOf("axes").forGetter(FluidRules::axes),
            Flow.CODEC.fieldOf("flow").forGetter(FluidRules::flow),
            Motion.CODEC.fieldOf("motion").forGetter(FluidRules::motion),
            Buoyancy.CODEC.fieldOf("buoyancy").forGetter(FluidRules::buoyancy),
            Fall.CODEC.fieldOf("fall").forGetter(FluidRules::fall),
            Codec.BOOL.fieldOf("can_swim").forGetter(FluidRules::canSwim),
            Codec.BOOL.fieldOf("can_drown").forGetter(FluidRules::canDrown),
            Codec.unboundedMap(Codec.STRING, Anchor.CODEC).fieldOf("anchors")
                    .forGetter(FluidRules::anchors),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("sounds")
                    .forGetter(FluidRules::sounds),
            Effect.CODEC.listOf().fieldOf("effects").forGetter(FluidRules::effects),
            Evaporation.CODEC.fieldOf("evaporation").forGetter(FluidRules::evaporation),
            Condensation.CODEC.fieldOf("condensation").forGetter(FluidRules::condensation),
            Phase.CODEC.fieldOf("phase").forGetter(FluidRules::phase),
            ReactionAnchor.CODEC.listOf().fieldOf("reactions").forGetter(FluidRules::reactions),
            Extra.MAP_CODEC.forGetter(FluidRules::extra)
    ).apply(instance, (axes, flow, motion, buoyancy, fall, canSwim, canDrown, anchors, sounds,
                            effects, evaporation, condensation, phase, reactions, extra) ->
            new FluidRules(axes, flow, motion, buoyancy, fall, canSwim, canDrown, anchors, sounds,
                    effects, evaporation, condensation, phase, reactions, extra.mixing(),
                    extra.immersion(), extra.v1())));

    private record Extra(Mixing mixing, Immersion immersion, V1 v1) {
        private static final MapCodec<Extra> MAP_CODEC = RecordCodecBuilder.mapCodec(instance ->
                instance.group(
                        Mixing.CODEC.fieldOf("mixing").forGetter(Extra::mixing),
                        Immersion.CODEC.fieldOf("immersion").forGetter(Extra::immersion),
                        V1.CODEC.optionalFieldOf("v1", V1.DEFAULT).forGetter(Extra::v1)
                ).apply(instance, Extra::new));
    }

    private Extra extra() {
        return new Extra(mixing, immersion, v1);
    }

    public FluidRules(Axes axes, Flow flow, Motion motion, Buoyancy buoyancy, Fall fall,
                      boolean canSwim, boolean canDrown,
                      Map<String, Anchor> anchors, Map<String, String> sounds,
                      List<Effect> effects, Evaporation evaporation,
                      Condensation condensation, Phase phase,
                      List<ReactionAnchor> reactions, Mixing mixing, Immersion immersion) {
        this(axes, flow, motion, buoyancy, fall, canSwim, canDrown, anchors, sounds, effects,
                evaporation, condensation, phase, reactions, mixing, immersion, V1.DEFAULT);
    }

    public static final FluidRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<FluidRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);
    private static volatile FluidRules current = DEFAULT;

    public static void set(FluidRules value) {
        current = value == null ? DEFAULT : value;
    }

    public static FluidRules get() {
        return current;
    }

    public int densityBase() {
        return axes.densityBase();
    }

    public int densityCohesion() {
        return axes.densityCohesion();
    }

    public int viscosityBase() {
        return axes.viscosityBase();
    }

    public int viscosityCohesion() {
        return axes.viscosityCohesion();
    }

    public int temperature() {
        return axes.temperature();
    }

    public int lightBase() {
        return axes.lightBase();
    }

    public int lightEnergy() {
        return axes.lightEnergy();
    }

    public int flowDistance() {
        return flow.distance();
    }

    public int flowDropOff() {
        return flow.dropOff();
    }

    public int flowRate() {
        return flow.rate();
    }

    public double motionBase() {
        return motion.base();
    }

    public double motionCohesion() {
        return motion.cohesion();
    }

    public double buoyancyBase() {
        return buoyancy.base();
    }

    public double buoyancyCohesion() {
        return buoyancy.cohesion();
    }

    public float fallDamageBase() {
        return fall.base();
    }

    public float fallDamageCohesion() {
        return fall.cohesion();
    }

    public Anchor anchor(String role) {
        Anchor found = anchors.get(role);
        return found == null ? DEFAULT.anchors().getOrDefault(role, DEFAULT.anchors().get("neutral"))
                : found;
    }

    public String sound(String action) {
        return sounds.getOrDefault(action, DEFAULT.sounds().getOrDefault(action, ""));
    }

    public Effect effect(LiquidProperties properties) {
        for (Effect effect : effects) {
            if (effect.matches(properties)) {
                return effect;
            }
        }
        return null;
    }

    public record Axes(int densityBase, int densityCohesion, int viscosityBase,
                       int viscosityCohesion, int temperature, int lightBase, int lightEnergy) {
        public static final Codec<Axes> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("density_base").forGetter(Axes::densityBase),
                Codec.INT.fieldOf("density_cohesion").forGetter(Axes::densityCohesion),
                Codec.INT.fieldOf("viscosity_base").forGetter(Axes::viscosityBase),
                Codec.INT.fieldOf("viscosity_cohesion").forGetter(Axes::viscosityCohesion),
                Codec.INT.fieldOf("temperature").forGetter(Axes::temperature),
                Codec.INT.fieldOf("light_base").forGetter(Axes::lightBase),
                Codec.INT.fieldOf("light_energy").forGetter(Axes::lightEnergy)
        ).apply(instance, Axes::new));
    }

    public record Flow(int distance, int dropOff, int rate) {
        public static final Codec<Flow> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("distance").forGetter(Flow::distance),
                Codec.INT.fieldOf("drop_off").forGetter(Flow::dropOff),
                Codec.INT.fieldOf("rate").forGetter(Flow::rate)
        ).apply(instance, Flow::new));
    }

    public record Motion(double base, double cohesion) {
        public static final Codec<Motion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("base").forGetter(Motion::base),
                Codec.DOUBLE.fieldOf("cohesion").forGetter(Motion::cohesion)
        ).apply(instance, Motion::new));
    }

    public record Buoyancy(double base, double cohesion) {
        public static final Codec<Buoyancy> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("base").forGetter(Buoyancy::base),
                Codec.DOUBLE.fieldOf("cohesion").forGetter(Buoyancy::cohesion)
        ).apply(instance, Buoyancy::new));
    }

    public record Fall(float base, float cohesion) {
        public static final Codec<Fall> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.FLOAT.fieldOf("base").forGetter(Fall::base),
                Codec.FLOAT.fieldOf("cohesion").forGetter(Fall::cohesion)
        ).apply(instance, Fall::new));
    }

    public record Evaporation(double fraction) {
        public static final Codec<Evaporation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("fraction").forGetter(Evaporation::fraction)
        ).apply(instance, Evaporation::new));
    }

    public record Condensation(double moles, double radius) {
        public static final Codec<Condensation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("moles").forGetter(Condensation::moles),
                Codec.DOUBLE.fieldOf("radius").forGetter(Condensation::radius)
        ).apply(instance, Condensation::new));
    }

    public record Phase(double boilingOffset, double condenseOffset,
                        double evaporatePressureFactor, double condensePressureFactor,
                        double latentScale, double hotTemperature) {
        public static final Codec<Phase> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("boiling_offset").forGetter(Phase::boilingOffset),
                Codec.DOUBLE.fieldOf("condense_offset").forGetter(Phase::condenseOffset),
                Codec.DOUBLE.fieldOf("evaporate_pressure_factor")
                        .forGetter(Phase::evaporatePressureFactor),
                Codec.DOUBLE.fieldOf("condense_pressure_factor")
                        .forGetter(Phase::condensePressureFactor),
                Codec.DOUBLE.fieldOf("latent_scale").forGetter(Phase::latentScale),
                Codec.DOUBLE.fieldOf("hot_temperature").forGetter(Phase::hotTemperature)
        ).apply(instance, Phase::new));
    }

    public record Effect(String particle, double rate, int minViscosity, int maxViscosity,
                         int minLight, boolean tinted) {
        public static final Codec<Effect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("particle").forGetter(Effect::particle),
                Codec.DOUBLE.fieldOf("rate").forGetter(Effect::rate),
                Codec.INT.fieldOf("min_viscosity").forGetter(Effect::minViscosity),
                Codec.INT.fieldOf("max_viscosity").forGetter(Effect::maxViscosity),
                Codec.INT.fieldOf("min_light").forGetter(Effect::minLight),
                Codec.BOOL.fieldOf("tinted").forGetter(Effect::tinted)
        ).apply(instance, Effect::new));

        public boolean matches(LiquidProperties properties) {
            return properties.viscosity() >= minViscosity
                    && properties.viscosity() <= maxViscosity
                    && properties.light() >= minLight;
        }
    }

    public record Immersion(double drag, int airThreshold, float drownDamage) {
        public static final Codec<Immersion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("drag").forGetter(Immersion::drag),
                Codec.INT.fieldOf("air_threshold").forGetter(Immersion::airThreshold),
                Codec.FLOAT.fieldOf("drown_damage").forGetter(Immersion::drownDamage)
        ).apply(instance, Immersion::new));
    }

    public record Mixing(double densityGap, double polarityGap, double diffusionRate) {
        public Mixing(double densityGap, double polarityGap) {
            this(densityGap, polarityGap, 0.05);
        }

        public static final Codec<Mixing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("density_gap").forGetter(Mixing::densityGap),
                Codec.DOUBLE.fieldOf("polarity_gap").forGetter(Mixing::polarityGap),
                Codec.DOUBLE.optionalFieldOf("diffusion_rate", 0.05).forGetter(Mixing::diffusionRate)
        ).apply(instance, Mixing::new));
    }

    public record ReactionAnchor(String a, String b, String mode, double activationEnergy,
                                 double rateScale, double maxFraction, String vapor, boolean retain,
                                 boolean reservoirOnly) {
        public static final Codec<ReactionAnchor> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("a").forGetter(ReactionAnchor::a),
                Codec.STRING.fieldOf("b").forGetter(ReactionAnchor::b),
                Codec.STRING.fieldOf("mode").forGetter(ReactionAnchor::mode),
                Codec.DOUBLE.fieldOf("ea").forGetter(ReactionAnchor::activationEnergy),
                Codec.DOUBLE.fieldOf("rate_scale").forGetter(ReactionAnchor::rateScale),
                Codec.DOUBLE.fieldOf("max_fraction").forGetter(ReactionAnchor::maxFraction),
                Codec.STRING.fieldOf("vapor").forGetter(ReactionAnchor::vapor),
                Codec.BOOL.optionalFieldOf("retain", false).forGetter(ReactionAnchor::retain),
                Codec.BOOL.optionalFieldOf("reservoir_only", false).forGetter(ReactionAnchor::reservoirOnly)
        ).apply(instance, ReactionAnchor::new));

        public ReactionAnchor(String a, String b, String mode, double activationEnergy,
                              double rateScale, double maxFraction, String vapor, boolean retain) {
            this(a, b, mode, activationEnergy, rateScale, maxFraction, vapor, retain, false);
        }

        public ReactionAnchor(String a, String b, String mode, double activationEnergy,
                              double rateScale, double maxFraction, String vapor) {
            this(a, b, mode, activationEnergy, rateScale, maxFraction, vapor, false);
        }
    }

    public record Anchor(String fluid, String item, int density, int viscosity, int light,
                         int temperature, int tint) {
        public static final Codec<Anchor> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("fluid").forGetter(Anchor::fluid),
                Codec.STRING.fieldOf("item").forGetter(Anchor::item),
                Codec.INT.fieldOf("density").forGetter(Anchor::density),
                Codec.INT.fieldOf("viscosity").forGetter(Anchor::viscosity),
                Codec.INT.fieldOf("light").forGetter(Anchor::light),
                Codec.INT.fieldOf("temperature").forGetter(Anchor::temperature),
                Codec.INT.fieldOf("tint").forGetter(Anchor::tint)
        ).apply(instance, Anchor::new));
    }

    public record V1(World world, Trace trace, WaterRole waterRole, Interaction interaction,
                     Aqueous aqueous) {
        public static final V1 DEFAULT = new V1(World.DEFAULT, Trace.DEFAULT, WaterRole.DEFAULT,
                Interaction.DEFAULT, Aqueous.DEFAULT);

        public static final Codec<V1> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                World.CODEC.optionalFieldOf("world", World.DEFAULT).forGetter(V1::world),
                Trace.CODEC.optionalFieldOf("trace", Trace.DEFAULT).forGetter(V1::trace),
                WaterRole.CODEC.optionalFieldOf("water_role", WaterRole.DEFAULT)
                        .forGetter(V1::waterRole),
                Interaction.CODEC.optionalFieldOf("interaction", Interaction.DEFAULT)
                        .forGetter(V1::interaction),
                Aqueous.CODEC.optionalFieldOf("aqueous", Aqueous.DEFAULT)
                        .forGetter(V1::aqueous)
        ).apply(instance, V1::new));
    }

    public record Aqueous(double minWaterLikeFraction, double maxTemperature) {
        public static final Aqueous DEFAULT = new Aqueous(0.2, 800.0);

        public static final Codec<Aqueous> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("min_water_like_fraction", DEFAULT.minWaterLikeFraction())
                        .forGetter(Aqueous::minWaterLikeFraction),
                Codec.DOUBLE.optionalFieldOf("max_temperature", DEFAULT.maxTemperature())
                        .forGetter(Aqueous::maxTemperature)
        ).apply(instance, Aqueous::new));
    }

    public record World(boolean finiteWaterDefault, boolean rejectLegacyWorlds,
                        double sourceCellVolume, boolean infiniteSourceEvents) {
        public static final World DEFAULT = new World(true, true, 1.0, false);

        public static final Codec<World> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("finite_water_default", DEFAULT.finiteWaterDefault())
                        .forGetter(World::finiteWaterDefault),
                Codec.BOOL.optionalFieldOf("reject_legacy_worlds", DEFAULT.rejectLegacyWorlds())
                        .forGetter(World::rejectLegacyWorlds),
                Codec.DOUBLE.optionalFieldOf("source_cell_volume", DEFAULT.sourceCellVolume())
                        .forGetter(World::sourceCellVolume),
                Codec.BOOL.optionalFieldOf("infinite_source_events", DEFAULT.infiniteSourceEvents())
                        .forGetter(World::infiniteSourceEvents)
        ).apply(instance, World::new));
    }

    public record Trace(double freezeMoles, double freezeFraction,
                        double thawMoles, double thawFraction) {
        public static final Trace DEFAULT = new Trace(1.0e-6, 1.0e-4, 1.0e-5, 1.0e-3);

        public static final Codec<Trace> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("freeze_moles", DEFAULT.freezeMoles())
                        .forGetter(Trace::freezeMoles),
                Codec.DOUBLE.optionalFieldOf("freeze_fraction", DEFAULT.freezeFraction())
                        .forGetter(Trace::freezeFraction),
                Codec.DOUBLE.optionalFieldOf("thaw_moles", DEFAULT.thawMoles())
                        .forGetter(Trace::thawMoles),
                Codec.DOUBLE.optionalFieldOf("thaw_fraction", DEFAULT.thawFraction())
                        .forGetter(Trace::thawFraction)
        ).apply(instance, Trace::new));
    }

    public record WaterRole(double polarityWeight, double affinityWeight,
                            double cohesionWeight, double energyWeight, double polarityScale,
                            double additionalThreshold, int maxAdditional) {
        public static final WaterRole DEFAULT = new WaterRole(1.0, 0.35, 0.35, 0.05, 2.0, 0.6, 3);

        public static final Codec<WaterRole> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("polarity_weight", DEFAULT.polarityWeight())
                        .forGetter(WaterRole::polarityWeight),
                Codec.DOUBLE.optionalFieldOf("affinity_weight", DEFAULT.affinityWeight())
                        .forGetter(WaterRole::affinityWeight),
                Codec.DOUBLE.optionalFieldOf("cohesion_weight", DEFAULT.cohesionWeight())
                        .forGetter(WaterRole::cohesionWeight),
                Codec.DOUBLE.optionalFieldOf("energy_weight", DEFAULT.energyWeight())
                        .forGetter(WaterRole::energyWeight),
                Codec.DOUBLE.optionalFieldOf("polarity_scale", DEFAULT.polarityScale())
                        .forGetter(WaterRole::polarityScale),
                Codec.DOUBLE.optionalFieldOf("additional_threshold", DEFAULT.additionalThreshold())
                        .forGetter(WaterRole::additionalThreshold),
                Codec.INT.optionalFieldOf("max_additional", DEFAULT.maxAdditional())
                        .forGetter(WaterRole::maxAdditional)
        ).apply(instance, WaterRole::new));
    }

    public record Interaction(double gasConstant, double molarVolume, List<Override> overrides,
                              double criticalChi) {
        public static final Interaction DEFAULT = new Interaction(8.314, 100.0, List.of(), 2.0);

        public record Override(String first, String second, double chi) {
            public static final Codec<Override> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Codec.STRING.fieldOf("first").forGetter(Override::first),
                    Codec.STRING.fieldOf("second").forGetter(Override::second),
                    Codec.DOUBLE.fieldOf("chi").forGetter(Override::chi)
            ).apply(instance, Override::new));
        }

        public static final Codec<Interaction> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("gas_constant", DEFAULT.gasConstant())
                        .forGetter(Interaction::gasConstant),
                Codec.DOUBLE.optionalFieldOf("molar_volume", DEFAULT.molarVolume())
                        .forGetter(Interaction::molarVolume),
                Override.CODEC.listOf().optionalFieldOf("overrides", DEFAULT.overrides())
                        .forGetter(Interaction::overrides),
                Codec.DOUBLE.optionalFieldOf("critical_chi", DEFAULT.criticalChi())
                        .forGetter(Interaction::criticalChi)
        ).apply(instance, Interaction::new));

        public Interaction(double gasConstant, double molarVolume, List<Override> overrides) {
            this(gasConstant, molarVolume, overrides, DEFAULT.criticalChi());
        }

        public Interaction {
            overrides = overrides == null ? List.of() : List.copyOf(overrides);
        }
    }
}
