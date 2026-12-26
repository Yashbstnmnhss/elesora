package com.agsl.elesora.binding.view;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.TreeSet;

public record ContainerViewSpec(ResourceLocation id, ResourceLocation shell, String reader,
                                String name, JsonElement predicate, boolean fluidCarrier, List<ResourceLocation> additives, Set<ResourceLocation> contentOnlyAdditives, int portions) {
    public ContainerViewSpec(ResourceLocation id, ResourceLocation shell, String reader,
                             String name, JsonElement predicate, boolean fluidCarrier) {
        this(id, shell, reader, name, predicate, fluidCarrier, List.of(), Set.of(), 1);
    }

    public ContainerViewSpec {
        additives = List.copyOf(additives);
        contentOnlyAdditives = Set.copyOf(contentOnlyAdditives);
        if (portions < 1 || portions > 64 || !additives.containsAll(contentOnlyAdditives)) {
            throw new IllegalArgumentException("content-only additive not declared");
        }
    }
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
            var additives = new ArrayList<ResourceLocation>();
            if (object.has("additives")) {
                for (var value : object.getAsJsonArray("additives")) {
                    additives.add(ResourceLocation.parse(value.getAsString()));
                }
            }
            var contentOnly = new TreeSet<ResourceLocation>();
            if (object.has("content_only_additives")) {
                for (var value : object.getAsJsonArray("content_only_additives")) {
                    contentOnly.add(ResourceLocation.parse(value.getAsString()));
                }
            }
            int portions = object.has("portions") ? object.get("portions").getAsInt() : 1;
            return DataResult.success(new ContainerViewSpec(id, shell, reader, name, when, fluidCarrier, additives, contentOnly, portions));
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
