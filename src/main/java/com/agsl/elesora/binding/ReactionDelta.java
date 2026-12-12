package com.agsl.elesora.binding;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.medium.MediumHolder;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

public final class ReactionDelta {
    private ReactionDelta() {
    }

    public static List<ElementCount> apply(ElementTable table, List<ElementCount> base, ReactionSpec reaction) {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (ElementCount count : base) {
            counts.merge(count.elementIndex(), count.count(), Integer::sum);
        }
        for (Map.Entry<String, Double> entry : reaction.add().entrySet()) {
            int element = RoleHolder.select(table, MediumHolder.roleOf(entry.getKey()));
            if (element < 0) {
                continue;
            }
            int amount = Math.max(1, (int) Math.round(entry.getValue()));
            counts.merge(element, amount, Integer::sum);
        }
        return Conservation.reduceCounts(counts);
    }
}
