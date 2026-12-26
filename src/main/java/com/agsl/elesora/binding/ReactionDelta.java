package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.medium.MediumHolder;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;

import com.agsl.elesora.substance.compound.ElementVariantKey;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class ReactionDelta {
    private ReactionDelta() {
    }

    public static List<ElementCount> apply(ElementTable table, List<ElementCount> base, ReactionSpec reaction) {
        if (reaction.releaseContent() != null) {
            return ContainerContentSpec.declaredComposition(table, reaction.releaseContent())
                    .flatMap(release -> ContainerContentSpec.subtract(base,
                            ContainerContentSpec.scale(release, reaction.releaseUnits()))).orElse(List.of());
        }
        Map<ElementVariantKey, Integer> counts = new TreeMap<>();
        for (ElementCount count : base) {
            counts.merge(ElementVariantKey.of(count), count.count(), Integer::sum);
        }
        for (Map.Entry<String, Double> entry : reaction.add().entrySet()) {
            int amount = Math.max(1, (int) Math.round(entry.getValue()));
            String source = MediumHolder.itemOf(entry.getKey());
            ResourceLocation item = source == null ? null : ResourceLocation.tryParse(source);
            List<ElementCount> medium = item == null ? List.of()
                    : CompositionStore.get(item);
            if (medium == null || medium.isEmpty()) {
                medium = item == null ? List.of()
                        : CompositionSolver.forced(item);
            }
            if (medium != null && !medium.isEmpty()) {
                for (ElementCount count : medium) {
                    counts.merge(ElementVariantKey.of(count), count.count() * amount, Integer::sum);
                }
                continue;
            }
            int element = RoleHolder.select(table, MediumHolder.roleOf(entry.getKey()));
            if (element < 0) {
                continue;
            }
            counts.merge(new ElementVariantKey(element, 0), amount, Integer::sum);
        }
        return Conservation.reduceVariants(counts);
    }
}
