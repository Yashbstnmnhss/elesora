package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class MaterialIdentity {
    private MaterialIdentity() {
    }

    public static String of(ResourceLocation id) {
        if (id == null) {
            return "";
        }
        List<ElementCount> composition = CompositionStore.get(id);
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

    private static String key(List<ElementCount> counts) {
        List<ElementCount> sorted = new ArrayList<>(counts);
        sorted.sort(Comparator.comparingInt(ElementCount::elementIndex)
                .thenComparingInt(ElementCount::variantId)
                .thenComparingInt(ElementCount::count));
        StringBuilder builder = new StringBuilder();
        for (ElementCount count : sorted) {
            builder.append(count.elementIndex()).append(':')
                    .append(count.variantId()).append(':')
                    .append(count.count()).append(',');
        }
        return builder.toString();
    }
}
