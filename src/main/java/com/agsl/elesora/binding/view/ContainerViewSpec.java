package com.agsl.elesora.binding.view;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ContainerViewSpec(ResourceLocation id, ResourceLocation shell, String reader,
                                String name, JsonElement predicate, List<ResourceLocation> items) {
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
            List<ResourceLocation> items = new ArrayList<>();
            JsonElement predicate = when.getAsJsonObject().get("predicate");
            if (predicate != null && predicate.isJsonObject()) {
                JsonElement listed = predicate.getAsJsonObject().get("items");
                if (listed != null && listed.isJsonArray()) {
                    for (JsonElement item : listed.getAsJsonArray()) {
                        items.add(ResourceLocation.parse(item.getAsString()));
                    }
                }
            }
            return DataResult.success(new ContainerViewSpec(id, shell, reader, name, when,
                    List.copyOf(items)));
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
