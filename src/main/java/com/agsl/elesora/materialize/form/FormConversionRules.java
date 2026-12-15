package com.agsl.elesora.materialize.form;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public record FormConversionRules(Map<ResourceLocation, Integer> units, List<Rule> conversions) {
    private static final String RESOURCE = "data/elesora/rules/form_conversions.json";
    private static final Codec<ResourceLocation> ID = Codec.STRING.comapFlatMap(
            value -> {
                ResourceLocation id = ResourceLocation.tryParse(value);
                return id == null ? DataResult.error(() -> "bad id: " + value) : DataResult.success(id);
            },
            ResourceLocation::toString);
    private static final Codec<FormConversionRules> STRICT_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.unboundedMap(ID, Codec.INT).fieldOf("units").forGetter(FormConversionRules::units),
                    Rule.CODEC.listOf().fieldOf("conversions").forGetter(FormConversionRules::conversions)
            ).apply(instance, FormConversionRules::new));

    public static final FormConversionRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<FormConversionRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);

    public record Rule(ResourceLocation id, ResourceLocation input, ResourceLocation output, String station) {
        public static final Codec<Rule> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        ID.fieldOf("id").forGetter(Rule::id),
                        ID.fieldOf("input").forGetter(Rule::input),
                        ID.fieldOf("output").forGetter(Rule::output),
                        Codec.STRING.fieldOf("station").forGetter(Rule::station)
                ).apply(instance, Rule::new));
    }

    public static final class Holder {
        private static volatile FormConversionRules rules = DEFAULT;

        private Holder() {
        }

        public static FormConversionRules get() {
            return rules;
        }

        public static void set(FormConversionRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
