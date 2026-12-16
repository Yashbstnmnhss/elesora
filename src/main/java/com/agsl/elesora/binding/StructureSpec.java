package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

public record StructureSpec(ResourceLocation id, JsonElement when, StructureKind structure) {
    public static DataResult<StructureSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            StructureKind kind = StructureKind.valueOf(
                    object.get("structure").getAsString().toUpperCase(Locale.ROOT));
            return DataResult.success(new StructureSpec(id, object.get("when"), kind));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad structure: " + error.getMessage());
        }
    }

    public static final class Holder {
        private static volatile List<StructureSpec> specs = List.of();
        private static final AtomicLong REVISION = new AtomicLong();

        private Holder() {
        }

        public static void set(List<StructureSpec> value) {
            specs = value == null ? List.of() : List.copyOf(value);
            REVISION.incrementAndGet();
        }

        public static long revision() {
            return REVISION.get();
        }

        public static StructureKind match(ResourceLocation target) {
            for (StructureSpec spec : specs) {
                if (Predicates.test(spec.when(), target)) {
                    return spec.structure();
                }
            }
            return null;
        }

        public static int size() {
            return specs.size();
        }
    }
}
