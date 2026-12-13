package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record VariantSpec(String kind, ResourceLocation base, List<String> members,
                          JsonElement when) {
    public static DataResult<VariantSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "variant must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("kind") || !object.has("base") || !object.has("members")) {
            return DataResult.error(() -> "variant requires kind, base and members");
        }
        String kind = object.get("kind").getAsString();
        if (!"physical".equals(kind) && !"chemical".equals(kind)) {
            return DataResult.error(() -> "variant kind must be physical or chemical");
        }
        ResourceLocation base = ResourceLocation.tryParse(object.get("base").getAsString());
        if (base == null) {
            return DataResult.error(() -> "variant base is not a resource location");
        }
        List<String> members = new ArrayList<>();
        for (JsonElement member : object.getAsJsonArray("members")) {
            members.add(member.getAsString());
        }
        if (members.isEmpty()) {
            return DataResult.error(() -> "variant members is empty");
        }
        return DataResult.success(new VariantSpec(kind, base, List.copyOf(members),
                object.get("when")));
    }

    public boolean physical() {
        return "physical".equals(kind);
    }

    public boolean allows(ResourceLocation target) {
        return when == null || Predicates.test(when, target);
    }
}
