package com.agsl.elesora.presentation.lang;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record NamingRules(String unknown, String unknownSymbol,
                          List<String> forbidden, Map<String, String> labels) {
    public static final Codec<NamingRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("unknown").forGetter(NamingRules::unknown),
            Codec.STRING.fieldOf("unknown_symbol").forGetter(NamingRules::unknownSymbol),
            Codec.STRING.listOf().fieldOf("forbidden").forGetter(NamingRules::forbidden),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("labels").forGetter(NamingRules::labels)
    ).apply(instance, NamingRules::new));

    public static final class Holder {
        private static volatile NamingRules rules;

        private Holder() {
        }

        public static void set(NamingRules value) {
            rules = value;
        }

        public static NamingRules current() {
            return rules;
        }
    }

    public boolean forbidden(String name) {
        return name != null && forbidden.contains(name);
    }

    public String label(String key) {
        return labels.get(key);
    }
}
