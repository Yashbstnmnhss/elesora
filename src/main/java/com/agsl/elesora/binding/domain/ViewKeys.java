package com.agsl.elesora.binding.domain;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

public final class ViewKeys {
    private ViewKeys() {
    }

    public static String patternOf(ResourceLocation id) {
        String path = id.getPath();
        if (path.contains("banner_pattern") || path.endsWith("_pottery_sherd")) {
            return path;
        }
        return "";
    }

    public static String patternOf(ResourceLocation id, ItemStack stack) {
        BannerPatternLayers layers = stack.get(DataComponents.BANNER_PATTERNS);
        if (layers != null && !layers.layers().isEmpty()) {
            StringBuilder builder = new StringBuilder();
            for (BannerPatternLayers.Layer layer : layers.layers()) {
                String pattern = layer.pattern().unwrapKey()
                        .map(key -> key.location().toString()).orElse("unknown");
                if (builder.length() > 0) {
                    builder.append('+');
                }
                builder.append(pattern).append('#').append(layer.color().getSerializedName());
            }
            return builder.toString();
        }
        String hash = AssetIndex.itemTexture(id);
        if (hash != null) {
            return "asset:" + hash;
        }
        return patternOf(id);
    }

    public static String soundOf(ResourceLocation id) {
        String path = id.getPath();
        if (path.startsWith("music_disc_")) {
            return path;
        }
        return "";
    }

    public static String soundOf(ResourceLocation id, ItemStack stack) {
        JukeboxPlayable playable = stack.get(DataComponents.JUKEBOX_PLAYABLE);
        if (playable != null) {
            return playable.song().key().location().toString();
        }
        String hash = AssetIndex.sound(id);
        if (hash != null) {
            return "asset:" + hash;
        }
        return soundOf(id);
    }
}
