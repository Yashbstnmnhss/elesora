package com.agsl.elesora.reaction;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.PropertyCalculator;
import com.agsl.elesora.thermo.ThermoHolder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public sealed interface RulePredicate {
    Map<String, Codec<RulePredicate>> TYPES = createTypes();

    @SuppressWarnings("unchecked")
    private static Codec<RulePredicate> cast(Codec<? extends RulePredicate> codec) {
        return (Codec<RulePredicate>) codec;
    }

    private static Map<String, Codec<RulePredicate>> createTypes() {
        Map<String, Codec<RulePredicate>> types = new HashMap<>();
        types.put("all_of", cast(AllOf.CODEC));
        types.put("any_of", cast(AnyOf.CODEC));
        types.put("not", cast(Not.CODEC));
        types.put("has_tag", cast(HasTag.CODEC));
        types.put("term_range", cast(TermRange.CODEC));
        types.put("temperature", cast(TemperatureRange.CODEC));
        types.put("catalyst", cast(Catalyst.CODEC));
        return Map.copyOf(types);
    }

    Codec<RulePredicate> CODEC = Codec.PASSTHROUGH.comapFlatMap(
            dynamic -> {
                JsonElement json = (JsonElement) dynamic.getValue();
                String type = json.getAsJsonObject().get("type").getAsString();
                Codec<RulePredicate> codec = TYPES.get(type);
                if (codec == null) {
                    return DataResult.error(() -> "unknown predicate: " + type);
                }
                return codec.parse(JsonOps.INSTANCE, json).result()
                        .map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "failed to parse predicate: " + type));
            },
            predicate -> {
                Codec<RulePredicate> codec = TYPES.get(predicate.type());
                JsonElement encoded = codec == null ? new JsonObject()
                        : codec.encodeStart(JsonOps.INSTANCE, predicate).result().orElse(new JsonObject());
                return new Dynamic<>(JsonOps.INSTANCE, encoded);
            }
    );

    private static Codec<? extends RulePredicate> codecFor(String id) {
        return TYPES.get(id);
    }

    String type();

    boolean test(ReactionContext context);

    static RulePredicate always() {
        return new AllOf(List.of());
    }

    record AllOf(List<RulePredicate> terms) implements RulePredicate {
        public static final Codec<AllOf> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.lazyInitialized(() -> RulePredicate.CODEC).listOf().fieldOf("terms").forGetter(AllOf::terms)
        ).apply(instance, AllOf::new));

        @Override
        public String type() {
            return "all_of";
        }

        @Override
        public boolean test(ReactionContext context) {
            for (RulePredicate term : terms) {
                if (!term.test(context)) {
                    return false;
                }
            }
            return true;
        }
    }

    record AnyOf(List<RulePredicate> terms) implements RulePredicate {
        public static final Codec<AnyOf> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.lazyInitialized(() -> RulePredicate.CODEC).listOf().fieldOf("terms").forGetter(AnyOf::terms)
        ).apply(instance, AnyOf::new));

        @Override
        public String type() {
            return "any_of";
        }

        @Override
        public boolean test(ReactionContext context) {
            for (RulePredicate term : terms) {
                if (term.test(context)) {
                    return true;
                }
            }
            return false;
        }
    }

    record Not(RulePredicate predicate) implements RulePredicate {
        public static final Codec<Not> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.lazyInitialized(() -> RulePredicate.CODEC).fieldOf("predicate").forGetter(Not::predicate)
        ).apply(instance, Not::new));

        @Override
        public String type() {
            return "not";
        }

        @Override
        public boolean test(ReactionContext context) {
            return !predicate.test(context);
        }
    }

    record HasTag(String slot, String tag) implements RulePredicate {
        public static final Codec<HasTag> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.optionalFieldOf("slot", "a").forGetter(HasTag::slot),
                Codec.STRING.fieldOf("tag").forGetter(HasTag::tag)
        ).apply(instance, HasTag::new));

        @Override
        public String type() {
            return "has_tag";
        }

        @Override
        public boolean test(ReactionContext context) {
            Compound compound = context.compound(slot);
            return compound != null && context.tagSet(compound).contains(tag);
        }
    }

    record TermRange(String property, String slot, Double min, Double max) implements RulePredicate {
        public static final Codec<TermRange> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("property").forGetter(TermRange::property),
                Codec.STRING.optionalFieldOf("slot", "a").forGetter(TermRange::slot),
                Codec.DOUBLE.optionalFieldOf("min", Double.NEGATIVE_INFINITY).forGetter(TermRange::min),
                Codec.DOUBLE.optionalFieldOf("max", Double.POSITIVE_INFINITY).forGetter(TermRange::max)
        ).apply(instance, TermRange::new));

        @Override
        public String type() {
            return "term_range";
        }

        @Override
        public boolean test(ReactionContext context) {
            Compound compound = context.compound(slot);
            if (compound == null) {
                return false;
            }
            var phase = PhaseResolver.resolve(compound, context.temperature(), context.pressure(), ThermoHolder.get());
            double value = PropertyCalculator.get(property, compound, context.table(), phase, ThermoHolder.get());
            return value >= min && value <= max;
        }
    }

    record TemperatureRange(Double min, Double max) implements RulePredicate {
        public static final Codec<TemperatureRange> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("min", Double.NEGATIVE_INFINITY).forGetter(TemperatureRange::min),
                Codec.DOUBLE.optionalFieldOf("max", Double.POSITIVE_INFINITY).forGetter(TemperatureRange::max)
        ).apply(instance, TemperatureRange::new));

        @Override
        public String type() {
            return "temperature";
        }

        @Override
        public boolean test(ReactionContext context) {
            return context.temperature() >= min && context.temperature() <= max;
        }
    }

    record Catalyst(boolean value) implements RulePredicate {
        public static final Codec<Catalyst> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.fieldOf("value").forGetter(Catalyst::value)
        ).apply(instance, Catalyst::new));

        @Override
        public String type() {
            return "catalyst";
        }

        @Override
        public boolean test(ReactionContext context) {
            return context.hasCatalyst() == value;
        }
    }

}
