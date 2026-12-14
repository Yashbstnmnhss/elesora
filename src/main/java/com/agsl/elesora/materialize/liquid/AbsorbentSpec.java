package com.agsl.elesora.materialize.liquid;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

public record AbsorbentSpec(ResourceLocation id, List<ResourceLocation> blocks,
                            double capacity, int radius, ResourceLocation wet,
                            ResourceLocation dry) {
    public static DataResult<AbsorbentSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            List<ResourceLocation> blocks = new ArrayList<>();
            for (JsonElement entry : object.getAsJsonArray("blocks")) {
                blocks.add(ResourceLocation.parse(entry.getAsString()));
            }
            double capacity = object.has("capacity") ? object.get("capacity").getAsDouble() : 1.0;
            int radius = object.has("radius") ? object.get("radius").getAsInt() : 6;
            ResourceLocation wet = object.has("wet")
                    ? ResourceLocation.parse(object.get("wet").getAsString()) : null;
            ResourceLocation dry = object.has("dry")
                    ? ResourceLocation.parse(object.get("dry").getAsString()) : null;
            return DataResult.success(new AbsorbentSpec(id, List.copyOf(blocks), capacity,
                    radius, wet, dry));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad absorbent: " + error.getMessage());
        }
    }

    public boolean matches(Block block) {
        return blocks.contains(BuiltInRegistries.BLOCK.getKey(block));
    }

    public static final class Holder {
        private static volatile List<AbsorbentSpec> specs = List.of();

        private Holder() {
        }

        public static void set(List<AbsorbentSpec> value) {
            specs = value == null ? List.of() : List.copyOf(value);
        }

        public static AbsorbentSpec match(Block block) {
            for (AbsorbentSpec spec : specs) {
                if (spec.matches(block)) {
                    return spec;
                }
            }
            return null;
        }

        public static int size() {
            return specs.size();
        }
    }
}
