package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.medium.RoleHolder;
import com.agsl.elesora.binding.query.CompositionStore;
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
import java.util.function.ToDoubleFunction;

public final class PigmentCompile {
    private static final TagKey<Item> DYES = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:dyes"));

    private PigmentCompile() {}

    static boolean dye(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().is(DYES);
    }

    static List<ElementCount> matrix(ElementTable table) {
        int index = RoleHolder.select(table, "elesora:pigment_matrix");
        if (index < 0) {
            return List.of();
        }
        var candidate = List.of(ElementCount.of(index, 1));
        return CompoundGenerator.validComposition(table, candidate)
                && CompositionSolver.phaseOf(table, candidate) == Phase.SOLID ? candidate : List.of();
    }

    static Set<ResourceLocation> sources() {
        var result = new TreeSet<ResourceLocation>();
        RecipeGraph.edges().forEach((id, edges) -> {
            if (dye(id)) {
                for (var edge : edges) {
                    for (var slot : edge.slots()) {
                        slot.candidates().stream().filter(source -> !dye(source)).forEach(result::add);
                    }
                }
            }
        });
        return Set.copyOf(result);
    }

    static boolean supported(RecipeGraph.Edge edge, List<ElementCount> matrix,
            Function<ResourceLocation, List<ElementCount>> source) {
        return !matrix.isEmpty() && !edge.slots().isEmpty() && edge.slots().stream()
                .allMatch(slot -> !slot.candidates().isEmpty() && slot.candidates().stream()
                        .allMatch(id -> MineralLineage.contains(source.apply(id), matrix)));
    }

    public static String prepare(ElementTable table) {
        var matrix = matrix(table);
        var outputs = RecipeGraph.edges().keySet().stream().filter(PigmentCompile::dye).sorted().toList();
        if (matrix.isEmpty() || outputs.isEmpty()) {
            return "no valid solid pigment matrix or dye recipes";
        }
        var missing = new TreeSet<ResourceLocation>();
        for (var id : outputs) {
            for (var edge : RecipeGraph.edgesOf(id)) {
                if (!supported(edge, matrix, source -> dye(source) ? matrix : CompositionStore.get(source))) {
                    edge.slots().forEach(slot -> slot.candidates().stream().filter(source -> !dye(source)
                            && !MineralLineage.contains(CompositionStore.get(source), matrix)).forEach(missing::add));
                }
            }
        }
        if (!missing.isEmpty() || sources().isEmpty()) {
            return "unresolved pigment sources: " + missing;
        }
        for (var id : outputs) {
            CompositionSolver.force(id, matrix);
            CompositionStore.put(id, matrix);
        }
        return outputs.size() + " dye identities supported by " + sources().size() + " extraction sources";
    }

    static Double massBound(ElementTable table, ResourceLocation id, ToDoubleFunction<ResourceLocation> mass) {
        if (table == null || !dye(id)) {
            return null;
        }
        var matrix = CompositionStore.get(id);
        if (matrix.isEmpty() || !matrix.equals(matrix(table))) {
            return null;
        }
        double bound = Double.POSITIVE_INFINITY;
        double matrixMass = CompositionSolver.molarMass(table, matrix);
        for (var output : RecipeGraph.edges().keySet()) {
            if (!dye(output)) {
                continue;
            }
            if (!CompositionStore.get(output).equals(matrix)) {
                return null;
            }
            for (var edge : RecipeGraph.edgesOf(output)) {
                if (!supported(edge, matrix, CompositionStore::get)) {
                    return null;
                }
                boolean mixing = edge.slots().stream().flatMap(slot -> slot.candidates().stream()).allMatch(PigmentCompile::dye);
                if (mixing) {
                    if (edge.count() > edge.slots().size()) {
                        return null;
                    }
                    continue;
                }
                if (edge.slots().stream().flatMap(slot -> slot.candidates().stream()).anyMatch(PigmentCompile::dye)) {
                    return null;
                }
                double available = 0.0;
                for (var slot : edge.slots()) {
                    double minimum = Double.POSITIVE_INFINITY;
                    for (var source : slot.candidates()) {
                        var counts = CompositionStore.get(source);
                        double sourceMass = CompositionSolver.molarMass(table, counts);
                        double ratio = matrixMass / sourceMass;
                        double input = mass.applyAsDouble(source);
                        if (!Double.isFinite(ratio) || ratio <= 0.0 || ratio > 1.0 || !Double.isFinite(input) || input <= 0.0) {
                            return null;
                        }
                        minimum = Math.min(minimum, input * ratio);
                    }
                    available += minimum;
                }
                bound = Math.min(bound, available / edge.count());
            }
        }
        return Double.isFinite(bound) && bound > 0.0 ? bound : null;
    }
}
