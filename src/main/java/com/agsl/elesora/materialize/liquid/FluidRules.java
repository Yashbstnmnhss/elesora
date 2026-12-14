package com.agsl.elesora.materialize.liquid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record FluidRules(Axes axes, Flow flow, Motion motion, Buoyancy buoyancy, Fall fall,
                         boolean canSwim, boolean canDrown,
                         Map<String, Anchor> anchors, Map<String, String> sounds,
                         List<Effect> effects, Evaporation evaporation,
                         Condensation condensation, Phase phase,
                         List<ReactionAnchor> reactions, Mixing mixing) {
    public static final List<ReactionAnchor> DEFAULT_REACTIONS = List.of(
            new ReactionAnchor("minecraft:water_bucket", "minecraft:lava_bucket", "hard"));
    public static final List<Effect> DEFAULT_EFFECTS = List.of(new Effect("minecraft:lava", 0.18, 4000, Integer.MAX_VALUE, 0, true),
            new Effect("minecraft:smoke", 0.06, 0, Integer.MAX_VALUE, 8, false),
            new Effect("minecraft:bubble", 0.10, 0, 3999, 0, true));
    public static final Map<String, Anchor> DEFAULT_ANCHORS = Map.of(
            "neutral", new Anchor("minecraft:water", "minecraft:water_bucket", 1000, 1000, 0, 300,
                    0x3F76E4),
            "hot", new Anchor("minecraft:lava", "minecraft:lava_bucket", 3000, 6000, 15, 1300,
                    0xD45B12));
    public static final Map<String, String> DEFAULT_SOUNDS = Map.of(
            "bucket_fill", "minecraft:item.bucket.fill",
            "bucket_empty", "minecraft:item.bucket.empty",
            "vaporize", "minecraft:block.fire.extinguish",
            "cauldron_drip", "minecraft:block.pointed_dripstone.drip_water");
    public static final FluidRules DEFAULT = new FluidRules(
            new Axes(1000, 120, 600, 300, 300, 0, 2),
            new Flow(4, 1, 10),
            new Motion(0.014, 0.004),
            new Buoyancy(0.6, -0.03),
            new Fall(1.0F, -50.0F),
            false, true, DEFAULT_ANCHORS, DEFAULT_SOUNDS, DEFAULT_EFFECTS,
            new Evaporation(0.4), new Condensation(1.0, 1.5), new Phase(60.0, 40.0, 1.5, 0.2, 200.0, 800.0),
            DEFAULT_REACTIONS, new Mixing(400.0));
    public static final Codec<FluidRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Axes.CODEC.optionalFieldOf("axes", DEFAULT.axes()).forGetter(FluidRules::axes),
            Flow.CODEC.optionalFieldOf("flow", DEFAULT.flow()).forGetter(FluidRules::flow),
            Motion.CODEC.optionalFieldOf("motion", DEFAULT.motion()).forGetter(FluidRules::motion),
            Buoyancy.CODEC.optionalFieldOf("buoyancy", DEFAULT.buoyancy())
                    .forGetter(FluidRules::buoyancy),
            Fall.CODEC.optionalFieldOf("fall", DEFAULT.fall()).forGetter(FluidRules::fall),
            Codec.BOOL.optionalFieldOf("can_swim", DEFAULT.canSwim())
                    .forGetter(FluidRules::canSwim),
            Codec.BOOL.optionalFieldOf("can_drown", DEFAULT.canDrown())
                    .forGetter(FluidRules::canDrown),
            Codec.unboundedMap(Codec.STRING, Anchor.CODEC)
                    .optionalFieldOf("anchors", DEFAULT_ANCHORS).forGetter(FluidRules::anchors),
            Codec.unboundedMap(Codec.STRING, Codec.STRING)
                    .optionalFieldOf("sounds", DEFAULT_SOUNDS).forGetter(FluidRules::sounds),
            Effect.CODEC.listOf().optionalFieldOf("effects", DEFAULT_EFFECTS)
                    .forGetter(FluidRules::effects),
            Evaporation.CODEC.optionalFieldOf("evaporation", DEFAULT.evaporation())
                    .forGetter(FluidRules::evaporation),
            Condensation.CODEC.optionalFieldOf("condensation", DEFAULT.condensation())
                    .forGetter(FluidRules::condensation),
            Phase.CODEC.optionalFieldOf("phase", DEFAULT.phase()).forGetter(FluidRules::phase),
            ReactionAnchor.CODEC.listOf().optionalFieldOf("reactions", DEFAULT_REACTIONS)
                    .forGetter(FluidRules::reactions),
            Mixing.CODEC.optionalFieldOf("mixing", DEFAULT.mixing()).forGetter(FluidRules::mixing)
    ).apply(instance, FluidRules::new));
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
        return found == null ? DEFAULT_ANCHORS.getOrDefault(role, DEFAULT_ANCHORS.get("neutral"))
                : found;
    }

    public String sound(String action) {
        return sounds.getOrDefault(action, DEFAULT_SOUNDS.getOrDefault(action, ""));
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
                Codec.INT.optionalFieldOf("density_base", 1000).forGetter(Axes::densityBase),
                Codec.INT.optionalFieldOf("density_cohesion", 120).forGetter(Axes::densityCohesion),
                Codec.INT.optionalFieldOf("viscosity_base", 600).forGetter(Axes::viscosityBase),
                Codec.INT.optionalFieldOf("viscosity_cohesion", 300).forGetter(Axes::viscosityCohesion),
                Codec.INT.optionalFieldOf("temperature", 300).forGetter(Axes::temperature),
                Codec.INT.optionalFieldOf("light_base", 0).forGetter(Axes::lightBase),
                Codec.INT.optionalFieldOf("light_energy", 2).forGetter(Axes::lightEnergy)
        ).apply(instance, Axes::new));
    }

    public record Flow(int distance, int dropOff, int rate) {
        public static final Codec<Flow> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("distance", 4).forGetter(Flow::distance),
                Codec.INT.optionalFieldOf("drop_off", 1).forGetter(Flow::dropOff),
                Codec.INT.optionalFieldOf("rate", 10).forGetter(Flow::rate)
        ).apply(instance, Flow::new));
    }

    public record Motion(double base, double cohesion) {
        public static final Codec<Motion> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("base", 0.014).forGetter(Motion::base),
                Codec.DOUBLE.optionalFieldOf("cohesion", 0.004).forGetter(Motion::cohesion)
        ).apply(instance, Motion::new));
    }

    public record Buoyancy(double base, double cohesion) {
        public static final Codec<Buoyancy> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("base", 0.6).forGetter(Buoyancy::base),
                Codec.DOUBLE.optionalFieldOf("cohesion", -0.03).forGetter(Buoyancy::cohesion)
        ).apply(instance, Buoyancy::new));
    }

    public record Fall(float base, float cohesion) {
        public static final Codec<Fall> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.FLOAT.optionalFieldOf("base", 1.0F).forGetter(Fall::base),
                Codec.FLOAT.optionalFieldOf("cohesion", -50.0F).forGetter(Fall::cohesion)
        ).apply(instance, Fall::new));
    }

    public record Evaporation(double fraction) {
        public static final Codec<Evaporation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("fraction", 0.4).forGetter(Evaporation::fraction)
        ).apply(instance, Evaporation::new));
    }

    public record Condensation(double moles, double radius) {
        public static final Codec<Condensation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("moles", 1.0).forGetter(Condensation::moles),
                Codec.DOUBLE.optionalFieldOf("radius", 1.5).forGetter(Condensation::radius)
        ).apply(instance, Condensation::new));
    }

    public record Phase(double boilingOffset, double condenseOffset,
                        double evaporatePressureFactor, double condensePressureFactor,
                        double latentScale, double hotTemperature) {
        public static final Codec<Phase> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("boiling_offset", 60.0).forGetter(Phase::boilingOffset),
                Codec.DOUBLE.optionalFieldOf("condense_offset", 40.0).forGetter(Phase::condenseOffset),
                Codec.DOUBLE.optionalFieldOf("evaporate_pressure_factor", 1.5)
                        .forGetter(Phase::evaporatePressureFactor),
                Codec.DOUBLE.optionalFieldOf("condense_pressure_factor", 0.2)
                        .forGetter(Phase::condensePressureFactor),
                Codec.DOUBLE.optionalFieldOf("latent_scale", 200.0).forGetter(Phase::latentScale),
                Codec.DOUBLE.optionalFieldOf("hot_temperature", 800.0)
                        .forGetter(Phase::hotTemperature)
        ).apply(instance, Phase::new));
    }

    public record Effect(String particle, double rate, int minViscosity, int maxViscosity,
                         int minLight, boolean tinted) {
        public static final Codec<Effect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("particle").forGetter(Effect::particle),
                Codec.DOUBLE.optionalFieldOf("rate", 0.1).forGetter(Effect::rate),
                Codec.INT.optionalFieldOf("min_viscosity", 0).forGetter(Effect::minViscosity),
                Codec.INT.optionalFieldOf("max_viscosity", Integer.MAX_VALUE)
                        .forGetter(Effect::maxViscosity),
                Codec.INT.optionalFieldOf("min_light", 0).forGetter(Effect::minLight),
                Codec.BOOL.optionalFieldOf("tinted", false).forGetter(Effect::tinted)
        ).apply(instance, Effect::new));

        public boolean matches(LiquidProperties properties) {
            return properties.viscosity() >= minViscosity
                    && properties.viscosity() <= maxViscosity
                    && properties.light() >= minLight;
        }
    }

    public record Mixing(double densityGap) {
        public static final Codec<Mixing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("density_gap", 400.0).forGetter(Mixing::densityGap)
        ).apply(instance, Mixing::new));
    }

    public record ReactionAnchor(String a, String b, String mode) {
        public static final Codec<ReactionAnchor> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("a").forGetter(ReactionAnchor::a),
                Codec.STRING.fieldOf("b").forGetter(ReactionAnchor::b),
                Codec.STRING.optionalFieldOf("mode", "hard").forGetter(ReactionAnchor::mode)
        ).apply(instance, ReactionAnchor::new));
    }

    public record Anchor(String fluid, String item, int density, int viscosity, int light,
                         int temperature, int tint) {
        public static final Codec<Anchor> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.optionalFieldOf("fluid", "").forGetter(Anchor::fluid),
                Codec.STRING.optionalFieldOf("item", "").forGetter(Anchor::item),
                Codec.INT.fieldOf("density").forGetter(Anchor::density),
                Codec.INT.fieldOf("viscosity").forGetter(Anchor::viscosity),
                Codec.INT.optionalFieldOf("light", 0).forGetter(Anchor::light),
                Codec.INT.optionalFieldOf("temperature", 300).forGetter(Anchor::temperature),
                Codec.INT.optionalFieldOf("tint", 0x3F76E4).forGetter(Anchor::tint)
        ).apply(instance, Anchor::new));
    }
}