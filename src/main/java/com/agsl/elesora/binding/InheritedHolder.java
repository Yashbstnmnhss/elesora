package com.agsl.elesora.binding;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.resources.ResourceLocation;

public final class InheritedHolder {
    private static final Set<ResourceLocation> INHERITED = new HashSet<>();

    private InheritedHolder() {
    }

    public static void add(ResourceLocation id) {
        INHERITED.add(id);
    }

    public static boolean inherited(ResourceLocation id) {
        return INHERITED.contains(id);
    }

    public static int size() {
        return INHERITED.size();
    }

    public static void clear() {
        INHERITED.clear();
    }
}
