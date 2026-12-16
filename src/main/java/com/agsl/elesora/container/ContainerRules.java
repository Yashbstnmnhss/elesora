package com.agsl.elesora.container;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.*;
import java.util.function.Predicate;

public record ContainerRules(Map<ResourceLocation, ContainerSpec> containers,
                             List<TagRule> tags,
                             List<ConditionalRule> conditions) {
    public static final Codec<ContainerRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(ResourceLocation.CODEC, ContainerSpec.CODEC).fieldOf("containers")
                    .forGetter(ContainerRules::containers)
    ).apply(instance, map -> new ContainerRules(map, List.of(), List.of())));
    public static final ContainerRules EMPTY = new ContainerRules(Map.of(), List.of(), List.of());

    public ContainerRules(Map<ResourceLocation, ContainerSpec> containers) {
        this(containers, List.of(), List.of());
    }

    public ContainerRules(Map<ResourceLocation, ContainerSpec> containers, List<TagRule> tags) {
        this(containers, tags, List.of());
    }

    private static void validate(String label, ContainerSpec spec, List<String> errors) {
        try {
            ContainerKind.valueOf(spec.kind().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            errors.add(label + ": unknown kind " + spec.kind());
        }
        if (spec.conductance() < 0.0) {
            errors.add(label + ": conductance must be >= 0");
        }
    }

    public Optional<ContainerSpec> specOf(ResourceLocation id) {
        ContainerSpec direct = containers.get(id);
        if (direct != null) {
            return Optional.of(direct);
        }
        if (!tags.isEmpty()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            for (TagRule rule : tags) {
                if (item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, rule.tag()))
                        && (rule.when() == null || rule.when().test(id))) {
                    return Optional.of(rule.spec());
                }
            }
        }
        for (ConditionalRule rule : conditions) {
            if (rule.when() != null && rule.when().test(id)) {
                return Optional.of(rule.spec());
            }
        }
        return Optional.empty();
    }

    public Optional<ContainerKind> kindOf(ResourceLocation id) {
        ContainerSpec spec = specOf(id).orElse(null);
        if (spec == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(ContainerKind.valueOf(spec.kind().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public double conductanceOf(ResourceLocation id) {
        ContainerSpec spec = specOf(id).orElse(null);
        return spec == null ? 0.0 : Math.max(0.0, spec.conductance());
    }

    public double capacityOf(ResourceLocation id) {
        ContainerSpec spec = specOf(id).orElse(null);
        return spec == null ? 0.0 : Math.max(0.0, spec.capacity());
    }

    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ContainerSpec> entry : containers.entrySet()) {
            validate("container " + entry.getKey(), entry.getValue(), errors);
        }
        for (TagRule rule : tags) {
            validate("container tag #" + rule.tag(), rule.spec(), errors);
        }
        for (ConditionalRule rule : conditions) {
            validate("container condition", rule.spec(), errors);
        }
        return List.copyOf(errors);
    }

    public record TagRule(ResourceLocation tag, ContainerSpec spec, Predicate<ResourceLocation> when) {
        public TagRule(ResourceLocation tag, ContainerSpec spec) {
            this(tag, spec, null);
        }
    }

    public record ConditionalRule(ContainerSpec spec, Predicate<ResourceLocation> when) {
    }
}
