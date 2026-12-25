package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.CompositionStore;
import net.minecraft.resources.ResourceLocation;

public final class MaterialIdentity {
    private MaterialIdentity() {
    }

    public static String of(ResourceLocation id) {
        if (id == null) {
            return "";
        }

        var identity = CompositionStore.identityOf(id);

        if (identity.isPresent()) {
            return "composition:" + identity.get().key();
        }

        ResourceLocation canonical = SubstanceGroups.canonical(id);
        if (canonical != null && !canonical.equals(id)) {
            var base = CompositionStore.identityOf(canonical);
            if (base.isPresent()) {
                return "composition:" + base.get().key();
            }
            return "group:" + canonical;
        }

        return "node:" + id;
    }

    public static String ofSpecies(CompositionData species) {
        return "composition:" + species.canonicalKey();
    }
}
