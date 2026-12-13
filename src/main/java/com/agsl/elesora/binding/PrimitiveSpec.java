package com.agsl.elesora.binding;

import java.util.List;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record PrimitiveSpec(ResourceLocation id, JsonElement when, String kind, int priority) {
    public static DataResult<PrimitiveSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            String kind = object.get("kind").getAsString();
            int priority = object.has("priority") ? object.get("priority").getAsInt() : 0;
            return DataResult.success(new PrimitiveSpec(id, object.get("when"), kind, priority));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad primitive override: " + error.getMessage());
        }
    }

    public static final class Holder {
        private static volatile List<PrimitiveSpec> specs = List.of();

        private Holder() {
        }

        public static void set(List<PrimitiveSpec> value) {
            specs = value == null ? List.of() : List.copyOf(value);
        }

        public static PrimitiveSpec match(ResourceLocation target) {
            PrimitiveSpec best = null;
            for (PrimitiveSpec spec : specs) {
                if (!Predicates.test(spec.when(), target)) {
                    continue;
                }
                if (best == null || spec.priority() > best.priority()) {
                    best = spec;
                }
            }
            return best;
        }

        public static int size() {
            return specs.size();
        }
    }
}
