package com.agsl.elesora.binding.domain.food;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public record FoodOverrideSpec(ResourceLocation id, Integer nutrition, Double saturation,
                               List<FoodObservable.Effect> effects) {
    public static DataResult<FoodOverrideSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "food override must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "food override requires id");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "food override id is not a resource location");
        }
        return decodeObject(object, id);
    }

    public static DataResult<FoodOverrideSpec> decode(JsonElement element, ResourceLocation pathId) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "food override must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        ResourceLocation id = pathId;
        if (object.has("id")) {
            id = ResourceLocation.tryParse(object.get("id").getAsString());
            if (id == null) {
                return DataResult.error(() -> "food override id is not a resource location");
            }
        }
        if (id == null) {
            return DataResult.error(() -> "food override requires id");
        }
        return decodeObject(object, id);
    }

    private static DataResult<FoodOverrideSpec> decodeObject(JsonObject object, ResourceLocation id) {
        Integer nutrition = null;
        if (object.has("nutrition")) {
            try {
                nutrition = object.get("nutrition").getAsInt();
            } catch (RuntimeException error) {
                return DataResult.error(() -> "food override nutrition must be an integer");
            }
            if (nutrition < 0 || nutrition > 20) {
                return DataResult.error(() -> "food override nutrition must be within 0..20");
            }
        }
        Double saturation = null;
        if (object.has("saturation")) {
            try {
                saturation = object.get("saturation").getAsDouble();
            } catch (RuntimeException error) {
                return DataResult.error(() -> "food override saturation must be a number");
            }
            if (saturation < 0.0) {
                return DataResult.error(() -> "food override saturation must not be negative");
            }
        }
        List<FoodObservable.Effect> effects = null;
        if (object.has("effects")) {
            JsonElement raw = object.get("effects");
            if (!raw.isJsonArray()) {
                return DataResult.error(() -> "food override effects must be an array");
            }
            List<FoodObservable.Effect> parsed = new ArrayList<>();
            for (JsonElement effect : raw.getAsJsonArray()) {
                FoodObservable.Effect value = parseEffect(effect);
                if (value == null) {
                    return DataResult.error(() -> "food override effect is invalid");
                }
                parsed.add(value);
            }
            parsed.sort(Comparator.comparing(FoodObservable.Effect::effect)
                    .thenComparing(FoodObservable.Effect::weight));
            effects = List.copyOf(parsed);
        }
        return DataResult.success(new FoodOverrideSpec(id, nutrition, saturation, effects));
    }

    private static FoodObservable.Effect parseEffect(JsonElement raw) {
        if (raw == null) {
            return null;
        }
        if (raw.isJsonPrimitive()) {
            ResourceLocation effect = ResourceLocation.tryParse(raw.getAsString());
            return effect == null ? null : new FoodObservable.Effect(effect, 1.0f);
        }
        if (!raw.isJsonObject()) {
            return null;
        }
        JsonObject object = raw.getAsJsonObject();
        JsonElement effectElement = object.has("effect") ? object.get("effect")
                : object.has("id") ? object.get("id") : null;
        if (effectElement == null || !effectElement.isJsonPrimitive()) {
            return null;
        }
        ResourceLocation effect = ResourceLocation.tryParse(effectElement.getAsString());
        if (effect == null) {
            return null;
        }
        float probability = 1.0f;
        if (object.has("probability")) {
            try {
                probability = Math.max(0.0f, object.get("probability").getAsFloat());
            } catch (RuntimeException error) {
                return null;
            }
        }
        return new FoodObservable.Effect(effect, probability);
    }

    public FoodObservable apply(FoodObservable base) {
        int nutritionValue = nutrition == null ? base == null ? 0 : base.nutrition() : nutrition;
        double saturationValue = saturation == null ? base == null ? 0.0 : base.saturation() : saturation;
        List<FoodObservable.Effect> effectValues = effects == null
                ? base == null ? List.of() : base.effects()
                : effects;
        ResourceLocation container = base == null ? null : base.returnedContainer();
        return new FoodObservable(Math.max(0, Math.min(20, nutritionValue)),
                Math.max(0.0, saturationValue), List.copyOf(effectValues), container);
    }
}
