package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ContributionSpec(String id, String type, String tag, List<String> blocks,
                               Map<String, String> state, String mode, boolean alwaysActive,
                               Map<String, JsonElement> outputs, List<String> entities) {
    public ContributionSpec(String id, String type, String tag, List<String> blocks,
                            Map<String, String> state, String mode, boolean alwaysActive,
                            Map<String, JsonElement> outputs) {
        this(id, type, tag, blocks, state, mode, alwaysActive, outputs, List.of());
    }

    public static DataResult<ContributionSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "contribution must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("type")) {
            return DataResult.error(() -> "contribution requires id and type");
        }
        String id = object.get("id").getAsString();
        String type = object.get("type").getAsString();
        String tag = object.has("tag") ? object.get("tag").getAsString() : "";
        List<String> blocks = new ArrayList<>();
        if (object.has("blocks")) {
            JsonElement blockElement = object.get("blocks");
            if (blockElement.isJsonArray()) {
                for (JsonElement block : blockElement.getAsJsonArray()) {
                    blocks.add(block.getAsString());
                }
            } else if (blockElement.isJsonPrimitive()) {
                blocks.add(blockElement.getAsString());
            }
        }
        Map<String, String> state = new LinkedHashMap<>();
        List<String> entities = new ArrayList<>();
        if (object.has("entities")) {
            JsonElement values = object.get("entities");
            if (values.isJsonArray()) {
                for (JsonElement value : values.getAsJsonArray()) {
                    entities.add(value.getAsString());
                }
            } else if (values.isJsonPrimitive()) {
                entities.add(values.getAsString());
            }
        }
        if (object.has("state") && object.get("state").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("state").entrySet()) {
                state.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        String mode = object.has("mode") ? object.get("mode").getAsString() : "reservoir";
        boolean alwaysActive = object.has("always_active") && object.get("always_active").getAsBoolean();
        Map<String, JsonElement> outputs = new LinkedHashMap<>();
        if (object.has("outputs") && object.get("outputs").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("outputs").entrySet()) {
                outputs.put(entry.getKey(), entry.getValue());
            }
        }
        return DataResult.success(new ContributionSpec(id, type, tag, List.copyOf(blocks), Map.copyOf(state),
                mode, alwaysActive, Map.copyOf(outputs), List.copyOf(entities)));
    }

    public boolean process() {
        return "process".equals(mode);
    }

    public double output(String key, ResourceLocation context) {
        JsonElement element = outputs.get(key);
        return element == null ? 0.0 : NumberProvider.of(element).resolve(context, "contribution");
    }

    public String tagId() {
        return tag.startsWith("#") ? tag.substring(1) : tag;
    }
}
