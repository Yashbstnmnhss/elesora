package com.agsl.elesora.binding;

import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ProjectionSpec(String id, String type, String tag, boolean shareBinding,
                             Map<String, Double> profile) {
    public static final Codec<ProjectionSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(ProjectionSpec::id),
            Codec.STRING.fieldOf("type").forGetter(ProjectionSpec::type),
            Codec.STRING.optionalFieldOf("tag", "").forGetter(ProjectionSpec::tag),
            Codec.BOOL.optionalFieldOf("share_binding", true).forGetter(ProjectionSpec::shareBinding),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("profile", Map.of())
                    .forGetter(ProjectionSpec::profile)
    ).apply(instance, ProjectionSpec::new));

    public String tagId() {
        return tag.startsWith("#") ? tag.substring(1) : tag;
    }
}
