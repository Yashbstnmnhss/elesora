package com.agsl.elesora.binding;

import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ContributionSpec(String id, String type, String tag, List<String> blocks,
                               Map<String, String> state, String mode, boolean alwaysActive,
                               Map<String, Double> outputs) {
    public static final Codec<ContributionSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(ContributionSpec::id),
            Codec.STRING.fieldOf("type").forGetter(ContributionSpec::type),
            Codec.STRING.optionalFieldOf("tag", "").forGetter(ContributionSpec::tag),
            Codec.STRING.listOf().optionalFieldOf("blocks", List.of()).forGetter(ContributionSpec::blocks),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("state", Map.of())
                    .forGetter(ContributionSpec::state),
            Codec.STRING.optionalFieldOf("mode", "reservoir").forGetter(ContributionSpec::mode),
            Codec.BOOL.optionalFieldOf("always_active", false).forGetter(ContributionSpec::alwaysActive),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("outputs", Map.of())
                    .forGetter(ContributionSpec::outputs)
    ).apply(instance, ContributionSpec::new));

    public boolean process() {
        return "process".equals(mode);
    }

    public double output(String key) {
        return outputs.getOrDefault(key, 0.0);
    }

    public String tagId() {
        return tag.startsWith("#") ? tag.substring(1) : tag;
    }
}
