package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record PotionContentRules(String fallback, Map<String, String> effects, Map<String, String> tagEffects,
                                 List<String> concentrationRoles, double arrowDurationScale) {
    public static final PotionContentRules DEFAULT = new PotionContentRules("potion_base", Map.of(), Map.of(),
            List.of("elesora:functional", "elesora:concentrator"), 20.0);

    public static final Codec<PotionContentRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("fallback", "potion_base")
                    .forGetter(PotionContentRules::fallback),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("effects", Map.of())
                    .forGetter(PotionContentRules::effects),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("tag_effects", Map.of())
                    .forGetter(PotionContentRules::tagEffects),
            Codec.list(Codec.STRING).optionalFieldOf("concentration_roles",
                            List.of("elesora:functional", "elesora:concentrator"))
                    .forGetter(PotionContentRules::concentrationRoles),
            Codec.DOUBLE.optionalFieldOf("arrow_duration_scale", 20.0)
                    .forGetter(PotionContentRules::arrowDurationScale)
    ).apply(instance, PotionContentRules::new));

    public PotionContentRules(String fallback, Map<String, String> effects) {
        this(fallback, effects, Map.of(), DEFAULT.concentrationRoles(), DEFAULT.arrowDurationScale());
    }

    private static volatile PotionContentRules current = DEFAULT;

    public static void set(PotionContentRules value) {
        current = value == null ? DEFAULT : value;
    }

    public static PotionContentRules get() {
        return current;
    }

    public static String contentFor(List<String> effectIds) {
        PotionContentRules rules = current;
        for (String effect : effectIds) {
            String content = rules.effects().get(effect);
            if (content != null) {
                return content;
            }
        }
        return rules.fallback();
    }

    public static String effectFor(String functionalTag) {
        return current.tagEffects().get(functionalTag);
    }
}
