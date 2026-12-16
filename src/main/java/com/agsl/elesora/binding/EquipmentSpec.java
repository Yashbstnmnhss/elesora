package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record EquipmentSpec(ResourceLocation id, String kind, int durability, double speed,
                            double attackBonus, int enchantability, Map<String, Integer> defense,
                            double toughness, double knockbackResistance,
                            List<ResourceLocation> trimMaterials) {
    public static final String TIER = "tier";
    public static final String ARMOR = "armor";

    public static DataResult<EquipmentSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "equipment must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "equipment requires id");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "equipment id is not a resource location");
        }
        String kind = object.has("kind") ? object.get("kind").getAsString() : TIER;
        if (!TIER.equals(kind) && !ARMOR.equals(kind)) {
            return DataResult.error(() -> "equipment kind must be tier or armor");
        }
        int durability = object.has("durability") ? object.get("durability").getAsInt() : 0;
        double speed = object.has("speed") ? object.get("speed").getAsDouble() : 0.0;
        double attackBonus = object.has("attack_bonus") ? object.get("attack_bonus").getAsDouble() : 0.0;
        int enchantability = object.has("enchantability") ? object.get("enchantability").getAsInt() : 0;
        double toughness = object.has("toughness") ? object.get("toughness").getAsDouble() : 0.0;
        double knockback = object.has("knockback_resistance")
                ? object.get("knockback_resistance").getAsDouble() : 0.0;
        Map<String, Integer> defense = new LinkedHashMap<>();
        if (object.has("defense") && object.get("defense").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("defense").entrySet()) {
                defense.put(entry.getKey(), entry.getValue().getAsInt());
            }
        }
        List<ResourceLocation> trims = new ArrayList<>();
        if (object.has("trim_materials") && object.get("trim_materials").isJsonArray()) {
            for (JsonElement raw : object.getAsJsonArray("trim_materials")) {
                ResourceLocation trim = ResourceLocation.tryParse(raw.getAsString());
                if (trim != null) {
                    trims.add(trim);
                }
            }
        }
        return DataResult.success(new EquipmentSpec(id, kind, durability, speed, attackBonus,
                enchantability, Map.copyOf(defense), toughness, knockback, List.copyOf(trims)));
    }

    public int totalDefense() {
        int total = 0;
        for (int value : defense.values()) {
            total += value;
        }
        return total;
    }
}
