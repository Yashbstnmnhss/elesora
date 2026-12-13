package com.agsl.elesora.binding.domain;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public final class AssetIndex {
    private static volatile Map<String, String> hashes = Map.of();

    private AssetIndex() {
    }

    public static void set(Map<String, String> value) {
        hashes = value == null ? Map.of() : Map.copyOf(value);
    }

    public static int size() {
        return hashes.size();
    }

    public static String itemTexture(ResourceLocation id) {
        return hashes.get(id.getNamespace() + "/textures/item/" + id.getPath() + ".png");
    }

    public static String sound(ResourceLocation id) {
        for (String path : List.of("sounds/records/", "sounds/music_disc/", "sounds/item/")) {
            String hash = hashes.get(id.getNamespace() + "/" + path + id.getPath() + ".ogg");
            if (hash != null) {
                return hash;
            }
        }
        if (id.getPath().startsWith("music_disc_")) {
            String suffix = id.getPath().substring("music_disc_".length());
            for (String path : List.of("sounds/records/", "sounds/music_disc/")) {
                String hash = hashes.get(id.getNamespace() + "/" + path + suffix + ".ogg");
                if (hash != null) {
                    return hash;
                }
            }
        }
        return null;
    }
}
