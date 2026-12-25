package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

public final class MaterialIdentity {
    private MaterialIdentity() {
    }

    public static String of(ResourceLocation id) {
        if (id == null) {
            return "";
        }
        List<ElementCount> composition = CompositionStore.get(id);
        // 找到组成
        if (!composition.isEmpty()) {
            return "composition:" + key(composition);
        }
        ResourceLocation canonical = SubstanceGroups.canonical(id);
        if (canonical != null && !canonical.equals(id)) {
            List<ElementCount> base = CompositionStore.get(canonical);
            if (!base.isEmpty()) {
                return "composition:" + key(base);
            }
            return "group:" + canonical;
        }
        return "node:" + id;
    }

    public static String ofSpecies(CompositionData species) {
        return "composition:" + species.canonicalKey();
    }

    private static String key(List<ElementCount> counts) {
        return new SpeciesIdentity(counts, Optional.empty()).key();
    }
}
