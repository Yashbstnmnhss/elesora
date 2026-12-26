package com.agsl.elesora.binding.domain;

import com.agsl.elesora.binding.Predicates;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public record DomainSpec(ResourceLocation id, String relation, ResourceLocation base, List<String> members,
        List<String> parts, double resistance, JsonElement when, Set<ResourceLocation> traitDifferences,
        Set<ResourceLocation> requiredTraits, boolean preserveAssembly, boolean quantityFromRecipe) {

    public DomainSpec(ResourceLocation id, String relation, ResourceLocation base, List<String> members,
            List<String> parts, double resistance, JsonElement when) {
        this(id, relation, base, members, parts, resistance, when, Set.of(), Set.of(), false, false);
    }

    public DomainSpec(ResourceLocation id, String relation, ResourceLocation base, List<String> members,
            List<String> parts, double resistance, JsonElement when, Set<ResourceLocation> traitDifferences,
            Set<ResourceLocation> requiredTraits) {
        this(id, relation, base, members, parts, resistance, when, traitDifferences, requiredTraits, false, false);
    }

    public DomainSpec(ResourceLocation id, String relation, ResourceLocation base, List<String> members,
            List<String> parts, double resistance, JsonElement when, Set<ResourceLocation> traitDifferences,
            Set<ResourceLocation> requiredTraits, boolean preserveAssembly) {
        this(id,relation,base,members,parts,resistance,when,traitDifferences,requiredTraits,preserveAssembly,false);
    }

    public DomainSpec {
        members = List.copyOf(members);
        parts = List.copyOf(parts);
        traitDifferences = Set.copyOf(traitDifferences);
        requiredTraits = Set.copyOf(requiredTraits);
        if (quantityFromRecipe && (preserveAssembly || !"exact".equalsIgnoreCase(relation) || base == null || !parts.isEmpty())) {
            throw new IllegalArgumentException("quantity_from_recipe requires exact base without preserved assembly");
        }
        if (preserveAssembly && (!"exact".equalsIgnoreCase(relation) || base == null || !parts.isEmpty())) {
            throw new IllegalArgumentException("preserve_assembly requires exact base without added parts");
        }
    }

    private static Set<ResourceLocation> traitKeys(JsonElement value) {
        if (value == null) {
            return Set.of();
        }
        var keys = new TreeSet<ResourceLocation>();
        for (var key : value.getAsJsonArray()) {
            keys.add(ResourceLocation.parse(key.getAsString()));
        }
        return Set.copyOf(keys);
    }

    public static DataResult<DomainSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            String relation = object.has("relation") ? object.get("relation").getAsString() : "exact";
            ResourceLocation base = object.has("base") ? ResourceLocation.parse(object.get("base").getAsString())
                    : null;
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

            var differences = traitKeys(object.get("trait_differences"));
            var required = traitKeys(object.get("required_traits"));
            return DataResult.success(new DomainSpec(id, relation, base, List.copyOf(members),
                    List.copyOf(parts), resistance, object.get("when"), differences, required,
                    object.has("preserve_assembly") && object.get("preserve_assembly").getAsBoolean(),
                    object.has("quantity_from_recipe") && object.get("quantity_from_recipe").getAsBoolean()));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad domain: " + error.getMessage());
        }
    }

    public boolean allows(ResourceLocation target) {
        return when == null || Predicates.test(when, target);
    }
}
