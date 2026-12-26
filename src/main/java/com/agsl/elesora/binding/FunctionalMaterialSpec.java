package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.*;

public record FunctionalMaterialSpec(ResourceLocation id,List<String> members,Map<String,Double> targets,
                                     Map<String,Double> min,Map<String,Double> max,int elementsMax) {
    private static final Set<String> AXES=Set.of("cohesion","reactivity","affinity","energy","valence");

    public FunctionalMaterialSpec {
        Objects.requireNonNull(id);
        members=List.copyOf(members);
        targets=Map.copyOf(targets);
        min=Map.copyOf(min);
        max=Map.copyOf(max);
        if(members.isEmpty() || targets.isEmpty() || elementsMax<1 || elementsMax>3
                || members.stream().anyMatch(member->ResourceLocation.tryParse(member.startsWith("#")?member.substring(1):member)==null)
                || !validAxes(targets) || !validAxes(min) || !validAxes(max)) throw new IllegalArgumentException("Invalid functional material prototype");
        for(var axis:AXES) {
            double low=min.getOrDefault(axis,0.0),high=max.getOrDefault(axis,1.0);
            if(low>high || targets.containsKey(axis) && (targets.get(axis)<low || targets.get(axis)>high))
                throw new IllegalArgumentException("Incompatible functional material axis "+axis);
        }
    }

    private static boolean validAxes(Map<String,Double> values) {
        return values.entrySet().stream().allMatch(e->AXES.contains(e.getKey()) && Double.isFinite(e.getValue())
                && e.getValue()>=0.0 && e.getValue()<=1.0);
    }

    private static Map<String,Double> axes(JsonElement json) {
        if(json==null) return Map.of();
        var values=new TreeMap<String,Double>();
        json.getAsJsonObject().entrySet().forEach(e->values.put(e.getKey(),e.getValue().getAsDouble()));
        return values;
    }

    public static DataResult<FunctionalMaterialSpec> decode(JsonElement json) {
        try {
            var object=json.getAsJsonObject();
            var members=new ArrayList<String>();
            object.getAsJsonArray("members").forEach(value->members.add(value.getAsString()));
            return DataResult.success(new FunctionalMaterialSpec(ResourceLocation.parse(object.get("id").getAsString()),members,
                    axes(object.get("targets")),axes(object.get("min")),axes(object.get("max")),object.get("elements_max").getAsInt()));
        } catch(RuntimeException error) {
            return DataResult.error(()->"Invalid functional material prototype: "+error.getMessage());
        }
    }

    public boolean matches(ResourceLocation item) {
        if(!BuiltInRegistries.ITEM.containsKey(item)) return false;
        var holder=BuiltInRegistries.ITEM.get(item).builtInRegistryHolder();
        for(var member:members) {
            if(member.startsWith("#")) {
                TagKey<Item> tag=TagKey.create(Registries.ITEM,ResourceLocation.parse(member.substring(1)));
                if(holder.is(tag)) return true;
            } else if(item.equals(ResourceLocation.parse(member))) return true;
        }
        return false;
    }
}
