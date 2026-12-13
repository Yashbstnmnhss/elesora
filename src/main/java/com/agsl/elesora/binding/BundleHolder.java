package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class BundleHolder {
    private static volatile Map<ResourceLocation, Bundle> bundles = Map.of();

    private BundleHolder() {
    }

    public static void set(Map<ResourceLocation, Bundle> value) {
        bundles = value == null ? Map.of() : value;
    }

    public static Bundle bundleOf(ResourceLocation id) {
        return bundles.get(id);
    }

    public static Map<ResourceLocation, Bundle> all() {
        return bundles;
    }
}
