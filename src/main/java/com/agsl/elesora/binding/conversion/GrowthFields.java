package com.agsl.elesora.binding.conversion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import java.util.ArrayList;
import java.util.List;

public record GrowthFields(List<ConversionSpec.Selector> soil,
                           List<ConversionSpec.Selector> medium,
                           List<ConversionSpec.Selector> byproduct,
                           JsonElement yield,
                           boolean catalyst,
                           boolean consumed,
                           int layers) {
    public static final GrowthFields EMPTY = new GrowthFields(List.of(), List.of(), List.of(),
            null, false, false, 0);

    public static DataResult<GrowthFields> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "conversion.growth must be an object");
        }
        JsonObject object = element.getAsJsonObject();
        DataResult<List<ConversionSpec.Selector>> soil = selectors(object, "soil");
        DataResult<List<ConversionSpec.Selector>> medium = selectors(object, "medium");
        DataResult<List<ConversionSpec.Selector>> byproduct = selectors(object, "byproduct");
        if (soil.error().isPresent()) {
            return DataResult.error(() -> soil.error().get().message());
        }
        if (medium.error().isPresent()) {
            return DataResult.error(() -> medium.error().get().message());
        }
        if (byproduct.error().isPresent()) {
            return DataResult.error(() -> byproduct.error().get().message());
        }
        boolean catalyst = object.has("catalyst") && object.get("catalyst").getAsBoolean();
        boolean consumed = object.has("consumed") && object.get("consumed").getAsBoolean();
        int layers = object.has("layers") ? object.get("layers").getAsInt() : 0;
        return DataResult.success(new GrowthFields(soil.result().orElseThrow(),
                medium.result().orElseThrow(), byproduct.result().orElseThrow(),
                object.get("yield"), catalyst, consumed, layers));
    }

    public boolean present() {
        return !EMPTY.equals(this);
    }

    private static DataResult<List<ConversionSpec.Selector>> selectors(JsonObject object, String key) {
        if (!object.has(key)) {
            return DataResult.success(List.of());
        }
        JsonElement element = object.get(key);
        if (!element.isJsonArray()) {
            return DataResult.error(() -> "conversion.growth." + key + " must be an array");
        }
        List<ConversionSpec.Selector> result = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            DataResult<ConversionSpec.Selector> decoded = ConversionSpec.Selector.decode(entry);
            if (decoded.error().isPresent()) {
                return DataResult.error(() -> decoded.error().get().message());
            }
            decoded.result().ifPresent(result::add);
        }
        return DataResult.success(List.copyOf(result));
    }
}
