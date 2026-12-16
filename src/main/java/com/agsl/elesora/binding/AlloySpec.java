package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public record AlloySpec(ResourceLocation id, List<Component> components, ResourceLocation role) {
    public static final ResourceLocation DEFAULT_ROLE = ResourceLocation.parse("elesora:alloying");

    public record Component(ResourceLocation item, int count) {
    }

    public static DataResult<AlloySpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "alloy must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("components")) {
            return DataResult.error(() -> "alloy requires id and components");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "alloy id is not a resource location");
        }
        if (!object.get("components").isJsonArray()) {
            return DataResult.error(() -> "alloy components must be an array");
        }
        List<Component> components = new ArrayList<>();
        for (JsonElement raw : object.getAsJsonArray("components")) {
            if (!raw.isJsonObject() || !raw.getAsJsonObject().has("item")) {
                return DataResult.error(() -> "alloy component requires item");
            }
            JsonObject entry = raw.getAsJsonObject();
            ResourceLocation item = ResourceLocation.tryParse(entry.get("item").getAsString());
            int count = entry.has("count") ? entry.get("count").getAsInt() : 1;
            if (item == null || count <= 0) {
                return DataResult.error(() -> "alloy component needs a valid item and positive count");
            }
            components.add(new Component(item, count));
        }
        if (components.size() < 2) {
            return DataResult.error(() -> "alloy needs at least two components");
        }
        ResourceLocation role = object.has("role")
                ? ResourceLocation.tryParse(object.get("role").getAsString()) : DEFAULT_ROLE;
        return DataResult.success(new AlloySpec(id, List.copyOf(components),
                role == null ? DEFAULT_ROLE : role));
    }

    public Bundle bundle() {
        Map<String, Double> raw = new LinkedHashMap<>();
        for (Component component : components) {
            raw.merge(component.item().toString(), (double) component.count(), Double::sum);
        }
        return Bundle.normalize(raw);
    }

    public Map<String, Integer> parts() {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Component component : components) {
            result.merge(component.item().toString(), component.count(), Integer::sum);
        }
        return Map.copyOf(result);
    }

    public int totalCount() {
        int total = 0;
        for (Component component : components) {
            total += component.count();
        }
        return total;
    }

    public double mass(ToDoubleFunction<ResourceLocation> unitMass) {
        double total = 0.0;
        for (Component component : components) {
            total += component.count() * unitMass.applyAsDouble(component.item());
        }
        return total;
    }

    public boolean supports(AlloySpec other) {
        return parts().keySet().containsAll(other.parts().keySet());
    }
}
