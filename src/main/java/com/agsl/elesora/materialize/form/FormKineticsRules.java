package com.agsl.elesora.materialize.form;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record FormKineticsRules(
        int relaxIntervalTicks,
        int reactionIntervalTicks,
        int solidifyIntervalTicks,
        int solidifyBudget,
        double reactionRadius,
        double reactionMoles,
        double reactionHeatScale,
        double reactionProgressRate,
        double reverseRateScale,
        double catalystMinPorosity,
        double specificSurfaceScale,
        double diffusionPenalty,
        int reactionBudget,
        double catalystOccupancyLimit,
        double catalystDeactivationRate,
        int diffusionGradientBudget
) {
    private static final String RESOURCE = "data/elesora/rules/form_kinetics.json";
    private static final Codec<FormKineticsRules> STRICT_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.INT.fieldOf("relax_interval_ticks").forGetter(FormKineticsRules::relaxIntervalTicks),
                    Codec.INT.fieldOf("reaction_interval_ticks").forGetter(FormKineticsRules::reactionIntervalTicks),
                    Codec.INT.fieldOf("solidify_interval_ticks").forGetter(FormKineticsRules::solidifyIntervalTicks),
                    Codec.INT.fieldOf("solidify_budget").forGetter(FormKineticsRules::solidifyBudget),
                    Codec.DOUBLE.fieldOf("reaction_radius").forGetter(FormKineticsRules::reactionRadius),
                    Codec.DOUBLE.fieldOf("reaction_moles").forGetter(FormKineticsRules::reactionMoles),
                    Codec.DOUBLE.fieldOf("reaction_heat_scale").forGetter(FormKineticsRules::reactionHeatScale),
                    Codec.DOUBLE.fieldOf("reaction_progress_rate").forGetter(FormKineticsRules::reactionProgressRate),
                    Codec.DOUBLE.fieldOf("reverse_rate_scale").forGetter(FormKineticsRules::reverseRateScale),
                    Codec.DOUBLE.fieldOf("catalyst_min_porosity").forGetter(FormKineticsRules::catalystMinPorosity),
                    Codec.DOUBLE.fieldOf("specific_surface_scale").forGetter(FormKineticsRules::specificSurfaceScale),
                    Codec.DOUBLE.fieldOf("diffusion_penalty").forGetter(FormKineticsRules::diffusionPenalty),
                    Codec.INT.fieldOf("reaction_budget").forGetter(FormKineticsRules::reactionBudget),
                    Codec.DOUBLE.fieldOf("catalyst_occupancy_limit")
                            .forGetter(FormKineticsRules::catalystOccupancyLimit),
                    Codec.DOUBLE.fieldOf("catalyst_deactivation_rate")
                            .forGetter(FormKineticsRules::catalystDeactivationRate),
                    Codec.INT.fieldOf("diffusion_gradient_budget")
                            .forGetter(FormKineticsRules::diffusionGradientBudget)
            ).apply(instance, FormKineticsRules::new));

    public static final FormKineticsRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<FormKineticsRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);

    public static final class Holder {
        private static volatile FormKineticsRules rules = DEFAULT;

        private Holder() {
        }

        public static FormKineticsRules get() {
            return rules;
        }

        public static void set(FormKineticsRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
