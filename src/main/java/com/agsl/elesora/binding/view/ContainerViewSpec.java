package com.agsl.elesora.binding.view;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public record ContainerViewSpec(ResourceLocation id, ResourceLocation shell, String reader,
                                String name, JsonElement predicate, boolean fluidCarrier) {
    public static DataResult<ContainerViewSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            JsonElement when = object.get("when");
            if (when == null || !when.isJsonObject()) {
                return DataResult.error(() -> "container view requires a predicate when");
            }
            ResourceLocation shell = ResourceLocation.parse(object.get("shell").getAsString());
            String reader = "item";
            String name = null;
            JsonElement content = object.get("content");
            if (content != null && content.isJsonPrimitive()) {
                reader = content.getAsString();
            } else if (content != null && content.isJsonObject()) {
                var value = content.getAsJsonObject();
                reader = value.has("type") ? value.get("type").getAsString() : reader;
                name = value.has("name") ? value.get("name").getAsString() : null;
            }
            boolean fluidCarrier = object.has("fluid_carrier") && object.get("fluid_carrier").getAsBoolean();
            return DataResult.success(new ContainerViewSpec(id, shell, reader, name, when, fluidCarrier));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad container view: " + error.getMessage());
        }
    }

    public static final class Holder {
        private static volatile List<ContainerViewSpec> specs = List.of();

        private Holder() {
        }

        public static void set(List<ContainerViewSpec> value) {
            specs = value == null ? List.of() : List.copyOf(value);
        }

        public static List<ContainerViewSpec> all() {
            return specs;
        }
    }
}
