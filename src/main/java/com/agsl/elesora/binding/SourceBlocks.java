package com.agsl.elesora.binding;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class SourceBlocks {
    private static final Map<ResourceLocation, Map<String, Double>> FIELD_ABUNDANCE =
            new ConcurrentHashMap<>();

    private static volatile Map<ResourceLocation, ResourceLocation> blocks = Map.of();
    private static volatile Map<ResourceLocation, Double> yields = Map.of();
    private static volatile ResourceLocation currentDimension;

    private SourceBlocks() {
    }

    public static void build(MinecraftServer server) {
        ServerLevel level = server.getLevel(ServerLevel.OVERWORLD);
        if (level == null) {
            return;
        }
        Map<ResourceLocation, ResourceLocation> mapping = new LinkedHashMap<>();
        Map<ResourceLocation, Double> amounts = new LinkedHashMap<>();
        Map<ResourceLocation, Double> hardness = new LinkedHashMap<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            Block block;
            try {
                block = Block.byItem(item);
            } catch (RuntimeException | LinkageError error) {
                continue;
            }
            if (block == Blocks.AIR) {
                continue;
            }
            Map<ResourceLocation, Double> drops = Composites.drops(server, level, id, block);
            if (drops.size() != 1) {
                continue;
            }
            Map.Entry<ResourceLocation, Double> drop = drops.entrySet().iterator().next();
            if (drop.getKey().equals(id)) {
                continue;
            }
            double value = Math.max(0.0, block.defaultDestroyTime());
            Double current = hardness.get(drop.getKey());
            if (current != null && current <= value) {
                continue;
            }
            hardness.put(drop.getKey(), value);
            mapping.put(drop.getKey(), id);
            amounts.put(drop.getKey(), drop.getValue());
        }
        blocks = Map.copyOf(mapping);
        yields = Map.copyOf(amounts);
    }

    public static ResourceLocation blockOf(ResourceLocation item) {
        return blocks.get(item);
    }

    public static void setDimension(ResourceLocation dimension) {
        currentDimension = dimension;
    }

    static void putYield(ResourceLocation item, double weight) {
        Map<ResourceLocation, Double> next = new HashMap<>(yields);
        next.put(item, weight);
        yields = Map.copyOf(next);
    }

    public static double yieldOf(ResourceLocation item) {
        double base = yields.getOrDefault(item, 0.0);
        ResourceLocation dimension = currentDimension;
        if (dimension == null || base <= 0.0) {
            return base;
        }
        List<String> tags = new ArrayList<>();
        Item value = BuiltInRegistries.ITEM.get(item);
        if (value != null) {
            value.builtInRegistryHolder().tags()
                    .map(tag -> tag.location().getPath())
                    .forEach(tags::add);
        }
        return base * FieldSpec.abundanceMultiplier(dimension,
                List.of(), tags);
    }

    public static double yieldOf(ResourceLocation item, ResourceLocation dimension,
                                 List<String> roles, List<String> tags) {
        return yieldOf(item) * FieldSpec.abundanceMultiplier(dimension, roles, tags);
    }

    public static double yieldOf(ResourceLocation item, ServerLevel level) {
        if (level == null) {
            return yieldOf(item);
        }
        List<String> tags = new ArrayList<>();
        Item value = BuiltInRegistries.ITEM.get(item);
        if (value != null) {
            value.builtInRegistryHolder().tags()
                    .map(tag -> tag.location().getPath())
                    .forEach(tags::add);
        }
        return yieldOf(item, level.dimension().location(), List.of(), tags);
    }

    public static Map<String, Double> abundanceOf(ResourceLocation dimension) {
        return FIELD_ABUNDANCE.getOrDefault(dimension, Map.of());
    }

    public static void applyFields(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            FIELD_ABUNDANCE.put(level.dimension().location(),
                    FieldSpec.Holder.abundanceFor(level.dimension().location()));
        }
    }

    public static int size() {
        return blocks.size();
    }

    public static void clear() {
        blocks = Map.of();
    }
}
