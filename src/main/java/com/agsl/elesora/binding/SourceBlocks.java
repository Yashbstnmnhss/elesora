package com.agsl.elesora.binding;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class SourceBlocks {
    private static final java.util.Map<net.minecraft.resources.ResourceLocation,
            java.util.Map<String, Double>> FIELD_ABUNDANCE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static volatile Map<ResourceLocation, ResourceLocation> blocks = Map.of();
    private static volatile Map<ResourceLocation, Double> yields = Map.of();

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

    private static volatile ResourceLocation currentDimension;

    public static void setDimension(ResourceLocation dimension) {
        currentDimension = dimension;
    }

    static void putYield(ResourceLocation item, double weight) {
        java.util.Map<ResourceLocation, Double> next = new java.util.HashMap<>(yields);
        next.put(item, weight);
        yields = Map.copyOf(next);
    }

    public static double yieldOf(ResourceLocation item) {
        double base = yields.getOrDefault(item, 0.0);
        ResourceLocation dimension = currentDimension;
        if (dimension == null || base <= 0.0) {
            return base;
        }
        java.util.List<String> tags = new java.util.ArrayList<>();
        net.minecraft.world.item.Item value =
                net.minecraft.core.registries.BuiltInRegistries.ITEM.get(item);
        if (value != null) {
            value.builtInRegistryHolder().tags()
                    .map(tag -> tag.location().getPath())
                    .forEach(tags::add);
        }
        return base * FieldSpec.abundanceMultiplier(dimension,
                java.util.List.of(), tags);
    }

    public static double yieldOf(ResourceLocation item, ResourceLocation dimension,
                                 java.util.List<String> roles, java.util.List<String> tags) {
        return yieldOf(item) * FieldSpec.abundanceMultiplier(dimension, roles, tags);
    }

    public static double yieldOf(ResourceLocation item,
                                 net.minecraft.server.level.ServerLevel level) {
        if (level == null) {
            return yieldOf(item);
        }
        java.util.List<String> tags = new java.util.ArrayList<>();
        net.minecraft.world.item.Item value = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(item);
        if (value != null) {
            value.builtInRegistryHolder().tags()
                    .map(tag -> tag.location().getPath())
                    .forEach(tags::add);
        }
        return yieldOf(item, level.dimension().location(), java.util.List.of(), tags);
    }

    public static java.util.Map<String, Double> abundanceOf(ResourceLocation dimension) {
        return FIELD_ABUNDANCE.getOrDefault(dimension, java.util.Map.of());
    }

    public static void applyFields(net.minecraft.server.MinecraftServer server) {
        for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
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
