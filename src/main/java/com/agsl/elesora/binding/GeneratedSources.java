package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonPrimitive;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class GeneratedSources {
    private GeneratedSources() {
    }

    public static Map<ResourceLocation, BlockProperties> blockProperties() {
        Map<ResourceLocation, BlockProperties> result = new LinkedHashMap<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            Block block = BuiltInRegistries.BLOCK.get(id);
            BlockState state = block.defaultBlockState();
            result.put(id, new BlockProperties(
                    block.defaultDestroyTime(),
                    block.getExplosionResistance(),
                    block.getFriction(),
                    block instanceof FallingBlock,
                    block instanceof SimpleWaterloggedBlock,
                    state.canOcclude() ? 1.0 : 0.0,
                    state.getSoundType().getVolume(),
                    state.getSoundType().getPitch()));
        }
        return Map.copyOf(result);
    }

    public static List<ContributionSpec> contributions(List<GeneratedSpec> generated,
                                                       List<ContributionSpec> json) {
        List<ContributionSpec> result = new ArrayList<>();
        for (GeneratedSpec spec : generated) {
            if ("block/light".equals(spec.source()) && "elesora:light".equals(spec.type())) {
                result.addAll(light(json));
            } else if ("block/acoustic".equals(spec.source()) && "elesora:acoustic".equals(spec.type())) {
                result.addAll(acoustic(json));
            } else if ("block/electrical".equals(spec.source()) && "elesora:electrical".equals(spec.type())) {
                result.addAll(electrical(json));
            }
        }
        return List.copyOf(result);
    }

    private static List<ContributionSpec> light(List<ContributionSpec> json) {
        Set<ResourceLocation> overridden = overridden(json, "elesora:light");
        List<ContributionSpec> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (overridden.contains(id)) {
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            int level = 0;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                level = Math.max(level, state.getLightEmission());
            }
            if (level <= 0) {
                continue;
            }
            result.add(contribution("light", id, Map.of(
                    "level", new JsonPrimitive(level),
                    "falloff", new JsonPrimitive(1.0))));
        }
        return result;
    }

    private static List<ContributionSpec> acoustic(List<ContributionSpec> json) {
        Set<ResourceLocation> overridden = overridden(json, "elesora:acoustic");
        List<ContributionSpec> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (overridden.contains(id)) {
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            double volume = block.defaultBlockState().getSoundType().getVolume();
            if (volume >= 0.8) {
                continue;
            }
            double insulation = round(Math.max(0.0, Math.min(1.0, 1.0 - volume)));
            result.add(contribution("acoustic", id, Map.of(
                    "insulation", new JsonPrimitive(insulation))));
        }
        return result;
    }

    private static List<ContributionSpec> electrical(List<ContributionSpec> json) {
        Set<ResourceLocation> overridden = overridden(json, "elesora:electrical");
        List<ContributionSpec> result = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (overridden.contains(id)) {
                continue;
            }
            Block block = BuiltInRegistries.BLOCK.get(id);
            BlockState state = block.defaultBlockState();
            if (!state.isSignalSource()) {
                continue;
            }
            result.add(contribution("electrical", id, Map.of(
                    "signal", new JsonPrimitive(15),
                    "conductive", new JsonPrimitive(1.0))));
        }
        return result;
    }

    private static ContributionSpec contribution(String type, ResourceLocation id,
                                                 Map<String, com.google.gson.JsonElement> outputs) {
        return new ContributionSpec("elesora:" + type + "_" + id.getPath(), "elesora:" + type,
                "", List.of(id.toString()), Map.of(), "reservoir", false, outputs);
    }

    private static Set<ResourceLocation> overridden(List<ContributionSpec> json, String type) {
        Set<ResourceLocation> result = new HashSet<>();
        for (ContributionSpec contribution : json) {
            if (!type.equals(contribution.type())) {
                continue;
            }
            for (String block : contribution.blocks()) {
                addBlock(result, block);
            }
            if (!contribution.tag().isBlank()) {
                addTag(result, contribution.tag());
            }
        }
        return result;
    }

    private static void addBlock(Set<ResourceLocation> result, String raw) {
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id != null) {
            result.add(id);
        }
    }

    private static void addTag(Set<ResourceLocation> result, String raw) {
        String tag = raw.startsWith("#") ? raw.substring(1) : raw;
        ResourceLocation id = ResourceLocation.tryParse(tag);
        if (id == null) {
            return;
        }
        BuiltInRegistries.ITEM.getTag(net.minecraft.tags.TagKey.create(
                        net.minecraft.core.registries.Registries.ITEM, id))
                .ifPresent(holders -> holders.forEach(holder -> {
                    ResourceLocation key = BuiltInRegistries.ITEM.getKey(holder.value());
                    if (key != null) {
                        result.add(key);
                    }
                }));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
