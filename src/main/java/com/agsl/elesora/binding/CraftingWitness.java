package com.agsl.elesora.binding;

import com.agsl.elesora.binding.trait.TraitMath;
import com.agsl.elesora.binding.query.BindingPart;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public record CraftingWitness(long worldIdentity, ResourceLocation recipe, ResourceLocation output, int outputCount,
                              List<Reference> inputs, List<Reference> returns, TraitSet inferredTraits,
                              List<Observation> outputObservations) {
    public CraftingWitness(long worldIdentity, ResourceLocation recipe, ResourceLocation output, int outputCount,
                           List<Reference> inputs, List<Reference> returns, TraitSet inferredTraits) {
        this(worldIdentity, recipe, output, outputCount, inputs, returns, inferredTraits, List.of());
    }
    private static final int MAX_REFERENCES = 81;
    private static final int MAX_COUNT = 5184;

    public enum Evidence { INSTANCE, REFERENCE, UNKNOWN }

    public record Observation(String key, String value) {
        public Observation {
            if (key == null || key.isBlank() || key.length() > 128 || value == null || value.length() > 256
                    || key.chars().anyMatch(Character::isISOControl) || value.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("Invalid observed component state");
            }
        }
    }

    private static final Codec<Observation> OBSERVATION = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("key").forGetter(Observation::key),
            Codec.STRING.fieldOf("value").forGetter(Observation::value)
    ).apply(instance, Observation::new));
    private static final Codec<List<Observation>> OBSERVATIONS = OBSERVATION.sizeLimitedListOf(64);

    private static List<Observation> canonicalObservations(List<Observation> values) {
        if (values == null || values.size() > 64) throw new IllegalArgumentException("Invalid observed component states");
        return values.stream().map(Objects::requireNonNull).sorted(Comparator.comparing(Observation::key)
                .thenComparing(Observation::value)).toList();
    }

    public record Reference(ResourceLocation item, int count, Evidence evidence, Optional<BindingIdentity> identity,
                            List<Observation> observations) {
        public Reference(ResourceLocation item, int count, Evidence evidence, Optional<BindingIdentity> identity) {
            this(item,count,evidence,identity,List.of());
        }
        public Reference {
            Objects.requireNonNull(item);
            Objects.requireNonNull(evidence);
            Objects.requireNonNull(identity);
            if (count < 1 || count > MAX_COUNT || (evidence == Evidence.UNKNOWN) != identity.isEmpty()) {
                throw new IllegalArgumentException("Invalid crafting source witness");
            }
            identity.ifPresent(CraftingWitness::validateIdentity);
            observations = canonicalObservations(observations);
        }

        private String key() {
            return item + "|" + evidence + "|" + identity.map(value -> value.species().key() + "|" + traitKey(value.traits())).orElse("") + "|" + observations;
        }
    }

    private static String traitKey(TraitSet set) {
        return set.values().entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue().key()).toList().toString();
    }

    private static void validateTraits(TraitSet set) {
        if (set.values().size() > 64 || set.values().values().stream().anyMatch(value ->
                value instanceof TraitValue.Vector vector && vector.values().size() > 16)) {
            throw new IllegalArgumentException("Oversized crafting traits");
        }
    }

    private static void validateIdentity(BindingIdentity identity) {
        if (identity.species().counts().isEmpty() || identity.species().counts().size() > 128
                || identity.species().counts().stream().anyMatch(atom -> atom.elementIndex() < 0 || atom.variantId() < 0 || atom.count() <= 0)) {
            throw new IllegalArgumentException("Invalid crafting reference identity");
        }
        validateTraits(identity.traits());
    }

    public CraftingWitness {
        Objects.requireNonNull(recipe);
        Objects.requireNonNull(output);
        Objects.requireNonNull(inferredTraits);
        validateTraits(inferredTraits);
        outputObservations = canonicalObservations(outputObservations);
        if (outputCount < 1 || outputCount > 64 || inputs == null || inputs.isEmpty() || returns == null
                || inputs.size() > MAX_REFERENCES || returns.size() > MAX_REFERENCES) {
            throw new IllegalArgumentException("Invalid crafting witness");
        }
        inputs = canonical(inputs);
        returns = canonical(returns);
        if (inputs.stream().mapToInt(Reference::count).sum() > MAX_REFERENCES
                || returns.stream().mapToInt(Reference::count).sum() > MAX_COUNT) {
            throw new IllegalArgumentException("Oversized crafting witness");
        }
    }

    private static List<Reference> canonical(List<Reference> values) {
        var grouped = new TreeMap<String, Reference>();
        for (var value : values) {
            Objects.requireNonNull(value);
            grouped.merge(value.key(), value, (left, right) -> {
                if (!left.item().equals(right.item()) || left.evidence() != right.evidence()
                        || !left.identity().equals(right.identity()) || !left.observations().equals(right.observations())) {
                    throw new IllegalArgumentException("Ambiguous source witness");
                }
                return new Reference(left.item(), Math.addExact(left.count(), right.count()), left.evidence(), left.identity(), left.observations());
            });
        }
        return List.copyOf(grouped.values());
    }

    public static TraitSet unanimousTraits(String recipeType, List<Reference> inputs, List<Reference> returns,
                                           Map<ResourceLocation, TraitRuleSpec> rules) {
        if (inputs.isEmpty() || !returns.isEmpty() || inputs.stream().anyMatch(reference -> reference.identity().isEmpty())) {
            return TraitSet.EMPTY;
        }
        var values = new TreeMap<ResourceLocation, TraitValue>();
        for (var rule : rules.values()) {
            if (rule.operation() != TraitMath.Operation.EQUAL || !rule.recipeTypes().contains(recipeType)) {
                continue;
            }
            var first = inputs.getFirst().identity().orElseThrow().traits().values().get(rule.id());
            if (first != null && rule.accepts(first) && inputs.stream().allMatch(reference ->
                    first.equals(reference.identity().orElseThrow().traits().values().get(rule.id())))) {
                values.put(rule.id(), first);
            }
        }
        return new TraitSet(values);
    }

    public List<BindingPart> referenceParts() {
        var parts = new ArrayList<BindingPart>();
        inputs.forEach(value -> parts.add(new BindingPart("actual_input", value.item().toString(), value.count(),
                value.identity(), true, outputCount)));
        returns.forEach(value -> parts.add(new BindingPart("actual_return", value.item().toString(), value.count(),
                value.identity(), true, outputCount)));
        return List.copyOf(parts);
    }

    private static final Codec<Evidence> EVIDENCE = Codec.STRING.flatXmap(value -> {
        try {
            return DataResult.success(Evidence.valueOf(value));
        } catch (IllegalArgumentException error) {
            return DataResult.error(() -> "Invalid crafting evidence");
        }
    }, value -> DataResult.success(value.name()));

    private record RawReference(ResourceLocation item, int count, Evidence evidence, Optional<BindingIdentity> identity, List<Observation> observations) {}
    private static final Codec<RawReference> RAW_REFERENCE = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("item").forGetter(RawReference::item),
            Codec.intRange(1, MAX_COUNT).fieldOf("count").forGetter(RawReference::count),
            EVIDENCE.fieldOf("evidence").forGetter(RawReference::evidence),
            BindingIdentity.CODEC.optionalFieldOf("identity").forGetter(RawReference::identity),
            OBSERVATIONS.optionalFieldOf("observations",List.of()).forGetter(RawReference::observations)
    ).apply(instance, RawReference::new));

    private static final Codec<Reference> REFERENCE = RAW_REFERENCE.flatXmap(value -> {
        try {
            return DataResult.success(new Reference(value.item(), value.count(), value.evidence(), value.identity(), value.observations()));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "Invalid crafting reference");
        }
    }, value -> DataResult.success(new RawReference(value.item(), value.count(), value.evidence(), value.identity(), value.observations())));

    private record Raw(long worldIdentity, ResourceLocation recipe, ResourceLocation output, int outputCount,
                       List<Reference> inputs, List<Reference> returns, TraitSet traits, List<Observation> outputObservations) {}
    private static final Codec<Raw> RAW = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("world_identity").forGetter(Raw::worldIdentity),
            ResourceLocation.CODEC.fieldOf("recipe").forGetter(Raw::recipe),
            ResourceLocation.CODEC.fieldOf("output").forGetter(Raw::output),
            Codec.intRange(1, 64).fieldOf("output_count").forGetter(Raw::outputCount),
            REFERENCE.sizeLimitedListOf(MAX_REFERENCES).fieldOf("inputs").forGetter(Raw::inputs),
            REFERENCE.sizeLimitedListOf(MAX_REFERENCES).fieldOf("returns").forGetter(Raw::returns),
            TraitSet.CODEC.fieldOf("inferred_traits").forGetter(Raw::traits),
            OBSERVATIONS.optionalFieldOf("output_observations",List.of()).forGetter(Raw::outputObservations)
    ).apply(instance, Raw::new));

    public static final Codec<CraftingWitness> CODEC = RAW.flatXmap(value -> {
        try {
            return DataResult.success(new CraftingWitness(value.worldIdentity(), value.recipe(), value.output(),
                    value.outputCount(), value.inputs(), value.returns(), value.traits(), value.outputObservations()));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "Invalid crafting witness");
        }
    }, value -> DataResult.success(new Raw(value.worldIdentity(), value.recipe(), value.output(),
            value.outputCount(), value.inputs(), value.returns(), value.inferredTraits(), value.outputObservations())));

    public static final StreamCodec<ByteBuf, CraftingWitness> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);
}
