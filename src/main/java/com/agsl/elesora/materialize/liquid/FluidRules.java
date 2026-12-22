package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record FluidRules(Axes axes, Flow flow, Motion motion, Buoyancy buoyancy, Fall fall,
                         boolean canSwim, boolean canDrown,
                         Map<String, Anchor> anchors, Map<String, String> sounds,
                         List<Effect> effects, Evaporation evaporation,
                         Condensation condensation, Phase phase,
                         List<ReactionAnchor> reactions, Mixing mixing, Immersion immersion) {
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
            Mixing.CODEC.fieldOf("mixing").forGetter(FluidRules::mixing),
            Immersion.CODEC.fieldOf("immersion").forGetter(FluidRules::immersion)
    ).apply(instance, FluidRules::new));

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
}
