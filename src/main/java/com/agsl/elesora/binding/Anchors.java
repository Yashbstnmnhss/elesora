package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

public final class Anchors {
    private Anchors() {
    }

    public static boolean anchored(ResourceLocation id) {
        return anchorOf(id) != null;
    }

    public static String originOf(ResourceLocation id) {
        AnchorSpec spec = anchorOf(id);
        return spec == null ? null : spec.origin();
    }

    public static boolean hard(ResourceLocation id) {
        AnchorSpec spec = anchorOf(id);
        return spec != null && spec.hard();
    }

    private static AnchorSpec anchorOf(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        for (AnchorSpec spec : BindingRulesHolder.get().anchors()) {
            if (spec.allows(id) && Predicates.test(spec.require(), id)) {
                return spec;
            }
        }
        return null;
    }
}
