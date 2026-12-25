package com.agsl.elesora.binding;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.HashSet;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class LootSourceHolder {
    private static volatile Set<ResourceLocation> entityDrops = Set.of();
    private static volatile Set<ResourceLocation> worldItems = Set.of();
    private static volatile Map<ResourceLocation, Set<ResourceLocation>> sourceEntities = Map.of();

    private LootSourceHolder() {
    }

    public static void set(Set<ResourceLocation> entityDrops, Set<ResourceLocation> worldItems) {
        set(entityDrops, worldItems, Map.of());
    }

    public static void set(Set<ResourceLocation> entityDrops, Set<ResourceLocation> worldItems,
                           Map<ResourceLocation, Set<ResourceLocation>> sourceEntities) {
        LootSourceHolder.entityDrops = entityDrops == null ? Set.of() : entityDrops;
        LootSourceHolder.worldItems = worldItems == null ? Set.of() : worldItems;
        Map<ResourceLocation, Set<ResourceLocation>> resolved = new TreeMap<>();
        if (sourceEntities != null) {
            for (Map.Entry<ResourceLocation, Set<ResourceLocation>> entry : sourceEntities.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isEmpty()) {
                    continue;
                }
                resolved.put(entry.getKey(), Collections.unmodifiableNavigableSet(new TreeSet<>(entry.getValue())));
            }
        }
        LootSourceHolder.sourceEntities = Map.copyOf(resolved);
    }

    public static Set<ResourceLocation> sourceEntitiesOf(ResourceLocation item) {
        return item == null ? Set.of() : sourceEntities.getOrDefault(item, Set.of());
    }

    public static boolean isEntityDrop(ResourceLocation id) {
        return entityDrops.contains(id);
    }

    public static boolean isWorldObtainable(ResourceLocation id) {
        return worldItems.contains(id);
    }

    public static Set<ResourceLocation> entityDrops() {
        return entityDrops;
    }

    public static Set<ResourceLocation> worldItems() {
        return worldItems;
    }

    public static int worldItemCount() {
        return worldItems.size();
    }

    public static void expandTags() {
        Set<ResourceLocation> world = new HashSet<>(worldItems);
        Set<ResourceLocation> entity = new HashSet<>(entityDrops);
        for (ResourceLocation tag : LootTagCollector.worldTags()) {
            expand(tag, world, null);
        }
        for (ResourceLocation tag : LootTagCollector.entityTags()) {
            expand(tag, entity, world);
        }
        worldItems = Set.copyOf(world);
        entityDrops = Set.copyOf(entity);
    }

    private static void expand(ResourceLocation tag, Set<ResourceLocation> primary,
                               Set<ResourceLocation> secondary) {
        TagKey<Item> key = TagKey.create(Registries.ITEM, tag);
        BuiltInRegistries.ITEM.getTag(key).ifPresent(set -> {
            for (var holder : set) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(holder.value());
                primary.add(id);
                if (secondary != null) {
                    secondary.add(id);
                }
            }
        });
    }
}
