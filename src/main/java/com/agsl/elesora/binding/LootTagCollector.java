package com.agsl.elesora.binding;

import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.resources.ResourceLocation;

public final class LootTagCollector {
    private static final Set<ResourceLocation> worldTags = new LinkedHashSet<>();
    private static final Set<ResourceLocation> entityTags = new LinkedHashSet<>();

    private LootTagCollector() {
    }

    public static void add(ResourceLocation tag, boolean entityTable) {
        if (entityTable) {
            entityTags.add(tag);
        } else {
            worldTags.add(tag);
        }
    }

    public static Set<ResourceLocation> worldTags() {
        return Set.copyOf(worldTags);
    }

    public static Set<ResourceLocation> entityTags() {
        return Set.copyOf(entityTags);
    }

    public static void clear() {
        worldTags.clear();
        entityTags.clear();
    }
}
