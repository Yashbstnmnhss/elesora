package com.agsl.elesora.binding;

import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record PotionContentRules(String fallback, Map<String, String> effects) {
    public static final PotionContentRules DEFAULT = new PotionContentRules("potion_base", Map.of());

    public static final Codec<PotionContentRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("fallback", "potion_base")
                    .forGetter(PotionContentRules::fallback),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("effects", Map.of())
                    .forGetter(PotionContentRules::effects)
    ).apply(instance, PotionContentRules::new));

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
}
