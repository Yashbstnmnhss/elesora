package com.agsl.elesora.binding.domain;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

import com.agsl.elesora.binding.Predicates;

public record DomainSpec(ResourceLocation id, String relation, ResourceLocation base, List<String> members,
                         List<String> parts, double resistance, JsonElement when) {
    public static DataResult<DomainSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            String relation = object.has("relation") ? object.get("relation").getAsString() : "exact";
            ResourceLocation base = object.has("base") ? ResourceLocation.parse(object.get("base").getAsString()) : null;
            double resistance = object.has("resistance") ? object.get("resistance").getAsDouble() : 0.0;
            List<String> members = new ArrayList<>();
            JsonArray array = object.getAsJsonArray("members");
            for (JsonElement member : array) {
                members.add(member.getAsString());
            }
            List<String> parts = new ArrayList<>();
            if (object.has("parts")) {
                for (JsonElement part : object.getAsJsonArray("parts")) {
                    parts.add(part.getAsString());
                }
            }
            return DataResult.success(new DomainSpec(id, relation, base, List.copyOf(members),
                    List.copyOf(parts), resistance, object.get("when")));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad domain: " + error.getMessage());
        }
    }

    public boolean allows(ResourceLocation target) {
        return when == null || Predicates.test(when, target);
    }
}
