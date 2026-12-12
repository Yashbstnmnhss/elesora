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

    public static double yieldOf(ResourceLocation item) {
        return yields.getOrDefault(item, 0.0);
    }

    public static int size() {
        return blocks.size();
    }

    public static void clear() {
        blocks = Map.of();
    }
}
