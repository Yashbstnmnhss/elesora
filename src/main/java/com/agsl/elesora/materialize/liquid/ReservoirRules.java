package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ReservoirRules(List<Entry> reservoirs, Solubility solubility) {
    public record Solubility(double base, double polarityScale, double polarityWeight,
                             double cohesionWeight, double gasConstant,
                             double polarMedium, double nonpolarMedium,
                             double interaction, List<Pair> pairs,
                             double chiTemperature, double chiEntropy,
                             double ternary, Hildebrand hildebrand) {
        public Solubility(double base, double polarityScale, double polarityWeight,
                          double cohesionWeight, double gasConstant,
                          double polarMedium, double nonpolarMedium,
                          double interaction, List<Pair> pairs,
                          double chiTemperature, double chiEntropy) {
            this(base, polarityScale, polarityWeight, cohesionWeight, gasConstant,
                    polarMedium, nonpolarMedium, interaction, pairs, chiTemperature,
                    chiEntropy, 0.0, Hildebrand.OFF);
        }

        public Solubility(double base, double polarityScale, double polarityWeight,
                          double cohesionWeight, double gasConstant,
                          double polarMedium, double nonpolarMedium,
                          double interaction, List<Pair> pairs,
                          double chiTemperature, double chiEntropy, double ternary) {
            this(base, polarityScale, polarityWeight, cohesionWeight, gasConstant,
                    polarMedium, nonpolarMedium, interaction, pairs, chiTemperature,
                    chiEntropy, ternary, Hildebrand.OFF);
        }

        public record Hildebrand(double molarVolume) {
            public static final Hildebrand OFF = new Hildebrand(0.0);
            public static final Hildebrand DEFAULT = new Hildebrand(100.0);

            public static final Codec<Hildebrand> CODEC = RecordCodecBuilder.create(instance ->
                    instance.group(
                            Codec.DOUBLE.optionalFieldOf("molar_volume", DEFAULT.molarVolume())
                                    .forGetter(Hildebrand::molarVolume)
                    ).apply(instance, Hildebrand::new));
        }
        public record SpeciesKey(int period, int group, int variant, int count) {
            public static final Codec<SpeciesKey> CODEC = RecordCodecBuilder.create(instance ->
                    instance.group(
                            Codec.INT.fieldOf("period").forGetter(SpeciesKey::period),
                            Codec.INT.fieldOf("group").forGetter(SpeciesKey::group),
                            Codec.INT.optionalFieldOf("variant", ElementCount.MAIN_VARIANT)
                                    .forGetter(SpeciesKey::variant),
                            Codec.INT.fieldOf("count").forGetter(SpeciesKey::count)
                    ).apply(instance, SpeciesKey::new));
        }

        public record Pair(List<ElementCount> first,
                           List<ElementCount> second, double chi,
                           String firstFormula, String secondFormula,
                           List<SpeciesKey> firstKeys,
                           List<SpeciesKey> secondKeys) {
            public static final Codec<Pair> CODEC = RecordCodecBuilder.create(instance ->
                    instance.group(
                            ElementCount.CODEC.listOf().optionalFieldOf("a", List.of())
                                    .forGetter(Pair::first),
                            ElementCount.CODEC.listOf().optionalFieldOf("b", List.of())
                                    .forGetter(Pair::second),
                            Codec.DOUBLE.fieldOf("chi").forGetter(Pair::chi),
                            Codec.STRING.optionalFieldOf("a_formula", "")
                                    .forGetter(Pair::firstFormula),
                            Codec.STRING.optionalFieldOf("b_formula", "")
                                    .forGetter(Pair::secondFormula),
                            SpeciesKey.CODEC.listOf()
                                    .optionalFieldOf("a_species", List.of())
                                    .forGetter(Pair::firstKeys),
                            SpeciesKey.CODEC.listOf()
                                    .optionalFieldOf("b_species", List.of())
                                    .forGetter(Pair::secondKeys)
                    ).apply(instance, Pair::new));
        }

        public static final Solubility DEFAULT = new Solubility(
                1.0, 1.0, 2000.0, 200.0, 8.314, 1.0, 0.0, 1.2, List.of(), 300.0, 0.25, 0.0,
                Hildebrand.DEFAULT);

        public static final Codec<Solubility> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.DOUBLE.optionalFieldOf("base", DEFAULT.base())
                                .forGetter(Solubility::base),
                        Codec.DOUBLE.optionalFieldOf("polarity_scale", DEFAULT.polarityScale())
                                .forGetter(Solubility::polarityScale),
                        Codec.DOUBLE.optionalFieldOf("polarity_weight", DEFAULT.polarityWeight())
                                .forGetter(Solubility::polarityWeight),
                        Codec.DOUBLE.optionalFieldOf("cohesion_weight", DEFAULT.cohesionWeight())
                                .forGetter(Solubility::cohesionWeight),
                        Codec.DOUBLE.optionalFieldOf("gas_constant", DEFAULT.gasConstant())
                                .forGetter(Solubility::gasConstant),
                        Codec.DOUBLE.optionalFieldOf("polar_medium", DEFAULT.polarMedium())
                                .forGetter(Solubility::polarMedium),
                        Codec.DOUBLE.optionalFieldOf("nonpolar_medium", DEFAULT.nonpolarMedium())
                                .forGetter(Solubility::nonpolarMedium),
                        Codec.DOUBLE.optionalFieldOf("interaction", DEFAULT.interaction())
                                .forGetter(Solubility::interaction),
                        Pair.CODEC.listOf().optionalFieldOf("pairs", DEFAULT.pairs())
                                .forGetter(Solubility::pairs),
                        Codec.DOUBLE.optionalFieldOf("chi_temperature", DEFAULT.chiTemperature())
                                .forGetter(Solubility::chiTemperature),
                        Codec.DOUBLE.optionalFieldOf("chi_entropy", DEFAULT.chiEntropy())
                                .forGetter(Solubility::chiEntropy),
                        Codec.DOUBLE.optionalFieldOf("ternary", DEFAULT.ternary())
                                .forGetter(Solubility::ternary),
                        Hildebrand.CODEC.optionalFieldOf("hildebrand", DEFAULT.hildebrand())
                                .forGetter(Solubility::hildebrand)
                ).apply(instance, Solubility::new));
    }

    public record Entry(String fluid, ResourceLocation composition, double temperature,
                        double heatCapacity, double baseVolume, double recharge,
                        double columnPressure, int irrigationRadius) {
        public Entry(String fluid, ResourceLocation composition, double temperature,
                     double heatCapacity, double baseVolume, double recharge, double columnPressure) {
            this(fluid, composition, temperature, heatCapacity, baseVolume, recharge, columnPressure, 0);
        }

        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.STRING.fieldOf("fluid").forGetter(Entry::fluid),
                        ResourceLocation.CODEC.fieldOf("composition")
                                .forGetter(Entry::composition),
                        Codec.DOUBLE.optionalFieldOf("temperature", 300.0)
                                .forGetter(Entry::temperature),
                        Codec.DOUBLE.optionalFieldOf("heat_capacity", 1000.0)
                                .forGetter(Entry::heatCapacity),
                        Codec.DOUBLE.optionalFieldOf("base_volume", 1000000.0)
                                .forGetter(Entry::baseVolume),
                        Codec.DOUBLE.optionalFieldOf("recharge", 0.001)
                                .forGetter(Entry::recharge),
                        Codec.DOUBLE.optionalFieldOf("column_pressure", 0.1)
                                .forGetter(Entry::columnPressure),
                        Codec.intRange(0, 16).optionalFieldOf("irrigation_radius", 0)
                                .forGetter(Entry::irrigationRadius)
                ).apply(instance, Entry::new));
    }

    public static final ReservoirRules DEFAULT = new ReservoirRules(List.of(
            new Entry("#minecraft:water", ResourceLocation.parse("minecraft:water_bucket"),
                    300.0, 1000.0, 1000000.0, 0.001, 0.1),
            new Entry("#minecraft:lava", ResourceLocation.parse("minecraft:lava_bucket"),
                    1300.0, 3000.0, 100000.0, 0.0005, 0.25)
    ), Solubility.DEFAULT);

    public static final Codec<ReservoirRules> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Entry.CODEC.listOf().optionalFieldOf("reservoirs", DEFAULT.reservoirs())
                            .forGetter(ReservoirRules::reservoirs),
                    Solubility.CODEC.optionalFieldOf("solubility", DEFAULT.solubility())
                            .forGetter(ReservoirRules::solubility)
            ).apply(instance, ReservoirRules::new));

    public static List<String> warnings(ReservoirRules rules) {
        if (rules == null) {
            return List.of();
        }
        List<String> warnings = new ArrayList<>();
        int index = 0;
        for (Solubility.Pair pair : rules.solubility().pairs()) {
            index++;
            if (!pair.firstKeys().isEmpty() && !pair.secondKeys().isEmpty()) {
                continue;
            }
            String kind = !pair.first().isEmpty() && !pair.second().isEmpty()
                    ? "element-index" : "formula";
            warnings.add("reservoir solubility pair #" + index + " uses seed-dependent "
                    + kind + " keys; prefer a_species/b_species (period/group)");
        }
        return warnings;
    }

    public static final class Holder {        private static volatile ReservoirRules rules = DEFAULT;

        private Holder() {
        }

        public static ReservoirRules get() {
            return rules;
        }

        public static void set(ReservoirRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
