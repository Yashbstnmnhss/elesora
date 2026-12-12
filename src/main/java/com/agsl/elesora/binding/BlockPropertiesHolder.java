package com.agsl.elesora.binding;

import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class BlockPropertiesHolder {
    private static volatile Map<ResourceLocation, BlockProperties> properties = Map.of();

    private BlockPropertiesHolder() {
    }

    public static void set(Map<ResourceLocation, BlockProperties> value) {
        properties = value == null ? Map.of() : Map.copyOf(value);
    }

    public static BlockProperties of(ResourceLocation id) {
        return properties.get(id);
    }

    public static Map<ResourceLocation, BlockProperties> all() {
        return properties;
    }

    public static int size() {
        return properties.size();
    }

    public record Summary(int blocks, int gravity, int waterloggable, int lowFriction) {
    }

    public static Summary summary() {
        int gravity = 0;
        int waterloggable = 0;
        int lowFriction = 0;
        for (BlockProperties value : properties.values()) {
            if (value.gravity()) {
                gravity++;
            }
            if (value.waterloggable()) {
                waterloggable++;
            }
            if (value.friction() < 0.6) {
                lowFriction++;
            }
        }
        return new Summary(properties.size(), gravity, waterloggable, lowFriction);
    }

    public static void clear() {
        properties = Map.of();
    }
}
