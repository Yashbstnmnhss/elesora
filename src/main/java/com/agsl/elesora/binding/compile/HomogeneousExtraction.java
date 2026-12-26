package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.*;
import java.util.function.Function;

public final class HomogeneousExtraction {
    private static final TagKey<Item> WOODEN_RODS = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:rods/wooden"));

    private HomogeneousExtraction() {}

    static List<ElementCount> common(List<RecipeGraph.Edge> edges, Function<ResourceLocation, List<ElementCount>> source) {
        var sources = new TreeSet<ResourceLocation>();
        for (var edge : edges) {
            if (edge.selfReferential() || !"minecraft:crafting".equals(edge.type()) || edge.slots().isEmpty()) {
                return List.of();
            }
            var first = edge.slots().getFirst();
            if (first.candidates().isEmpty() || !edge.slots().stream().allMatch(first::equals)) {
                return List.of();
            }
            sources.addAll(first.candidates());
        }
        var counts = sources.stream().map(source).toList();
        return counts.stream().anyMatch(value -> value == null || value.isEmpty()) ? List.of()
                : MineralLineage.commonCounts(counts);
    }

    public static List<ElementCount> woodenRod(ElementTable table, ResourceLocation id, List<ElementCount> desired,
            Function<ResourceLocation, List<ElementCount>> source) {
        if (!BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().is(WOODEN_RODS)) {
            return List.of();
        }
        var common = common(RecipeGraph.edgesOf(id), source);
        return MineralLineage.retained(common, desired, value -> CompoundGenerator.validComposition(table, value)
                && CompositionSolver.phaseOf(table, value) == Phase.SOLID,
                value -> -value.stream().mapToInt(ElementCount::count).sum());
    }
}
