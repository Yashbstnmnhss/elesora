package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

public record PotionSpec(ResourceLocation id, Optional<ResourceLocation> container, List<Component> components,
                         Optional<Relation> relation, int arrowCount) {
    public static final Codec<PotionSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(PotionSpec::id),
            ResourceLocation.CODEC.optionalFieldOf("container").forGetter(PotionSpec::container),
            Component.CODEC.listOf().optionalFieldOf("components", List.of()).forGetter(PotionSpec::components),
            Relation.CODEC.optionalFieldOf("relation").forGetter(PotionSpec::relation),
            Codec.INT.optionalFieldOf("arrow_count", 8).forGetter(PotionSpec::arrowCount)
    ).apply(instance, PotionSpec::new));

    public static DataResult<PotionSpec> decode(JsonElement json) {
        return CODEC.parse(JsonOps.INSTANCE, json);
    }

    public record Component(String role, int parts, Optional<String> tag, ResourceLocation ingredient) {
        public static final Codec<Component> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("role").forGetter(Component::role),
                Codec.INT.fieldOf("parts").forGetter(Component::parts),
                Codec.STRING.optionalFieldOf("tag").forGetter(Component::tag),
                ResourceLocation.CODEC.fieldOf("ingredient").forGetter(Component::ingredient)
        ).apply(instance, Component::new));

        public Component(String role, int parts, String tag, ResourceLocation ingredient) {
            this(role, parts, Optional.ofNullable(tag), ingredient);
        }
    }

    public record Relation(String kind, ResourceLocation base, ResourceLocation ingredient, ResourceLocation result,
                           Optional<Component> replacement) {
        public static final Codec<Relation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("kind").forGetter(Relation::kind),
                ResourceLocation.CODEC.fieldOf("base").forGetter(Relation::base),
                ResourceLocation.CODEC.fieldOf("ingredient").forGetter(Relation::ingredient),
                ResourceLocation.CODEC.fieldOf("result").forGetter(Relation::result),
                Component.CODEC.optionalFieldOf("replacement").forGetter(Relation::replacement)
        ).apply(instance, Relation::new));
    }
}
