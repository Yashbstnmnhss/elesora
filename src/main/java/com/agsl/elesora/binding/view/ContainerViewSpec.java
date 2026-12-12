package com.agsl.elesora.binding.view;

import java.util.List;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record ContainerViewSpec(ResourceLocation id, String selector, String target,
                                ResourceLocation shell, String reader, String name,
                                String component) {
    public static DataResult<ContainerViewSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            var when = object.getAsJsonObject("when");
            String selector = when.get("type").getAsString();
            String target = when.has("tag") ? when.get("tag").getAsString()
                    : when.has("component") ? when.get("component").getAsString()
                    : when.get("item").getAsString();
            ResourceLocation shell = ResourceLocation.parse(object.get("shell").getAsString());
            String reader = "item";
            String name = null;
            String component = null;
            JsonElement content = object.get("content");
            if (content != null && content.isJsonPrimitive()) {
                reader = content.getAsString();
            } else if (content != null && content.isJsonObject()) {
                var value = content.getAsJsonObject();
                reader = value.has("type") ? value.get("type").getAsString() : reader;
                name = value.has("name") ? value.get("name").getAsString() : null;
                component = value.has("component") ? value.get("component").getAsString() : null;
            }
            return DataResult.success(new ContainerViewSpec(id, selector, target, shell,
                    reader, name, component));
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
