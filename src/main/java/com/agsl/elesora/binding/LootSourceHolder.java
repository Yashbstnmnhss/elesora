package com.agsl.elesora.binding;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class LootSourceHolder {
    private static volatile Set<ResourceLocation> entityDrops = Set.of();
    private static volatile Set<ResourceLocation> worldItems = Set.of();

    private LootSourceHolder() {
    }

    public static void set(Set<ResourceLocation> entityDrops, Set<ResourceLocation> worldItems) {
        LootSourceHolder.entityDrops = entityDrops == null ? Set.of() : entityDrops;
        LootSourceHolder.worldItems = worldItems == null ? Set.of() : worldItems;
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
