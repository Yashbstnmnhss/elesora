package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.medium.MediumHolder;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class ReactionDelta {
    private ReactionDelta() {
    }

    public static List<ElementCount> apply(ElementTable table, List<ElementCount> base, ReactionSpec reaction) {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (ElementCount count : base) {
            counts.merge(count.elementIndex(), count.count(), Integer::sum);
        }
        for (Map.Entry<String, Double> entry : reaction.add().entrySet()) {
            int amount = Math.max(1, (int) Math.round(entry.getValue()));
            String source = MediumHolder.itemOf(entry.getKey());
            net.minecraft.resources.ResourceLocation item = source == null
                    ? null : net.minecraft.resources.ResourceLocation.tryParse(source);
            java.util.List<ElementCount> medium = item == null ? java.util.List.of()
                    : com.agsl.elesora.binding.query.CompositionStore.get(item);
            if (medium == null || medium.isEmpty()) {
                medium = item == null ? java.util.List.of()
                        : com.agsl.elesora.binding.CompositionSolver.forced(item);
            }
            if (medium != null && !medium.isEmpty()) {
                for (ElementCount count : medium) {
                    counts.merge(count.elementIndex(), count.count() * amount, Integer::sum);
                }
                continue;
            }
            int element = RoleHolder.select(table, MediumHolder.roleOf(entry.getKey()));
            if (element < 0) {
                continue;
            }
            counts.merge(element, amount, Integer::sum);
        }
        return Conservation.reduceCounts(counts);
    }
}
