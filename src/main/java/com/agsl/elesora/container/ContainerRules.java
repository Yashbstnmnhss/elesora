package com.agsl.elesora.container;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;

public record ContainerRules(Map<ResourceLocation, ContainerSpec> containers) {
    public static final Codec<ContainerRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(ResourceLocation.CODEC, ContainerSpec.CODEC).fieldOf("containers")
                    .forGetter(ContainerRules::containers)
    ).apply(instance, ContainerRules::new));

    public static final ContainerRules EMPTY = new ContainerRules(Map.of());

    public Optional<ContainerSpec> specOf(ResourceLocation id) {
        return Optional.ofNullable(containers.get(id));
    }

    public Optional<ContainerKind> kindOf(ResourceLocation id) {
        ContainerSpec spec = containers.get(id);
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
        ContainerSpec spec = containers.get(id);
        return spec == null ? 0.0 : Math.max(0.0, spec.conductance());
    }

    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ContainerSpec> entry : containers.entrySet()) {
            try {
                ContainerKind.valueOf(entry.getValue().kind().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                errors.add("container " + entry.getKey() + ": unknown kind " + entry.getValue().kind());
            }
            if (entry.getValue().conductance() < 0.0) {
                errors.add("container " + entry.getKey() + ": conductance must be >= 0");
            }
        }
        return List.copyOf(errors);
    }
}
