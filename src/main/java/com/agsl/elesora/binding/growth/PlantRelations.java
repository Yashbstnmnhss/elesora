package com.agsl.elesora.binding.growth;

import com.agsl.elesora.binding.NumberProvider;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.conversion.GrowthFields;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

public final class PlantRelations {
    private static final double EPSILON = 1.0e-9;

    private PlantRelations() {
    }

    public interface CompositionSource {
        List<ElementCount> compositionOf(ConversionSpec.Selector selector);
    }

    public record GrowthResult(boolean supported, boolean conserved, boolean compositionUnchanged,
                               boolean catalystConsumed, List<Integer> missing,
                               Map<Integer, Double> available) {
    }

    public record CompostResult(boolean supported, boolean conserved, boolean mineralPresent,
                                boolean ratioOk, List<Integer> missing) {
    }

    public static GrowthResult evaluateGrowth(ConversionSpec spec, CompositionSource source) {
        GrowthFields growth = spec.growth();
        boolean unchanged = sameCounts(countsOf(spec.from(), source), countsOf(spec.to(), source));
        if (growth.catalyst()) {
            return new GrowthResult(true, true, unchanged, growth.consumed(),
                    List.of(), Map.of());
        }
        Map<Integer, Integer> seedSoil = countsOf(spec.from(), source);
        merge(seedSoil, countsOf(growth.soil(), source));
        Map<Integer, Integer> medium = countsOf(growth.medium(), source);
        double yield = growth.yield() == null ? 1.0
                : NumberProvider.of(growth.yield()).resolve(spec.id(), "growth");
        Map<Integer, Double> available = available(seedSoil, medium, yield);
        Map<Integer, Integer> produced = countsOf(spec.to(), source);
        List<Integer> missing = missing(produced, available);
        return new GrowthResult(missing.isEmpty(), conserved(produced, available), unchanged,
                false, missing, Collections.unmodifiableMap(available));
    }

    public static CompostResult evaluateCompost(ConversionSpec spec, CompositionSource source) {
        GrowthFields growth = spec.growth();
        Map<Integer, Integer> organic = scaled(countsOf(spec.from(), source), growth.layers());
        Map<Integer, Integer> mineral = countsOf(growth.medium(), source);
        Map<Integer, Double> available = available(organic, mineral, 1.0);
        Map<Integer, Integer> produced = countsOf(spec.to(), source);
        List<Integer> missing = missing(produced, available);
        boolean mineralPresent = !growth.medium().isEmpty() && !mineral.isEmpty();
        return new CompostResult(missing.isEmpty(), conserved(produced, available),
                mineralPresent, growth.layers() == 7, missing);
    }

    public static List<ResourceLocation> compostMembers(Collection<ResourceLocation> generated,
                                                        List<ConversionSpec.Selector> overrides,
                                                        Function<ResourceLocation, Collection<ResourceLocation>> tagMembers) {
        TreeSet<ResourceLocation> members = new TreeSet<>();
        for (ResourceLocation id : generated) {
            members.add(id);
        }
        for (ConversionSpec.Selector selector : overrides) {
            if (selector.tag()) {
                for (ResourceLocation id : tagMembers.apply(selector.location())) {
                    members.add(id);
                }
            } else {
                members.add(selector.location());
            }
        }
        return List.copyOf(members);
    }

    private static Map<Integer, Double> available(Map<Integer, Integer> base,
                                                  Map<Integer, Integer> medium, double yield) {
        TreeMap<Integer, Double> result = new TreeMap<>();
        for (var entry : base.entrySet()) {
            result.put(entry.getKey(), entry.getValue().doubleValue());
        }
        for (var entry : medium.entrySet()) {
            result.merge(entry.getKey(), entry.getValue() * yield, Double::sum);
        }
        return result;
    }

    private static List<Integer> missing(Map<Integer, Integer> produced, Map<Integer, Double> available) {
        List<Integer> result = new ArrayList<>();
        for (int element : produced.keySet()) {
            if (!available.containsKey(element)) {
                result.add(element);
            }
        }
        return List.copyOf(result);
    }

    private static boolean conserved(Map<Integer, Integer> produced, Map<Integer, Double> available) {
        for (var entry : produced.entrySet()) {
            if (entry.getValue() > available.getOrDefault(entry.getKey(), 0.0) + EPSILON) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameCounts(Map<Integer, Integer> left, Map<Integer, Integer> right) {
        return left.equals(right);
    }

    private static Map<Integer, Integer> scaled(Map<Integer, Integer> source, int factor) {
        TreeMap<Integer, Integer> result = new TreeMap<>();
        for (var entry : source.entrySet()) {
            result.put(entry.getKey(), entry.getValue() * factor);
        }
        return result;
    }

    private static void merge(Map<Integer, Integer> target, Map<Integer, Integer> addition) {
        for (var entry : addition.entrySet()) {
            target.merge(entry.getKey(), entry.getValue(), Integer::sum);
        }
    }

    private static Map<Integer, Integer> countsOf(List<ConversionSpec.Selector> selectors,
                                                  CompositionSource source) {
        TreeMap<Integer, Integer> result = new TreeMap<>();
        for (ConversionSpec.Selector selector : selectors) {
            merge(result, countsOf(source.compositionOf(selector)));
        }
        return result;
    }

    private static Map<Integer, Integer> countsOf(List<ElementCount> composition) {
        TreeMap<Integer, Integer> result = new TreeMap<>();
        for (ElementCount count : composition) {
            result.merge(count.elementIndex(), count.count(), Integer::sum);
        }
        return result;
    }
}
