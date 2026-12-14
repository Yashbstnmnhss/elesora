package com.agsl.elesora.presentation.text;

import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;

public final class SubstanceNames {
    private SubstanceNames() {
    }

    public static String key(ResourceLocation id) {
        return "elesora.substance." + id.getNamespace() + "."
                + id.getPath().replace('/', '.');
    }

    public static boolean has(ResourceLocation id) {
        try {
            return Language.getInstance().has(key(id));
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    public static String get(ResourceLocation id, String fallback) {
        try {
            Language language = Language.getInstance();
            String key = key(id);
            return language.has(key) ? language.getOrDefault(key) : fallback;
        } catch (RuntimeException | LinkageError ignored) {
            return fallback;
        }
    }
}
